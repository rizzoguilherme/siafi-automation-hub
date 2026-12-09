package br.tesouraria.siafi.app.dados;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DadosTransferServiceTest {
    private static final String CNPJ = "11222333000181";
    @TempDir Path dir;

    /** Roda na thread de armazenamento e espera, como a tela faz. */
    private static <T> T naThread(Armazenamento a, Supplier<T> tarefa) throws Exception {
        CompletableFuture<T> f = new CompletableFuture<>();
        a.executor().execute(() -> {
            try {
                f.complete(tarefa.get());
            } catch (Throwable e) {
                f.completeExceptionally(e);
            }
        });
        try {
            return f.get(10, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            throw e.getCause() instanceof RuntimeException r ? r : e;
        }
    }

    private Armazenamento abrir(String nome, String apelido) throws Exception {
        List<String> avisos = new CopyOnWriteArrayList<>();
        Armazenamento a = Armazenamento.abrir(dir.resolve(nome), avisos::add);
        if (apelido != null) {
            naThread(a, () -> {
                a.salvarApelido(CNPJ, apelido);
                return null;
            });
        }
        return a;
    }

    private static void executar(Path banco, String... comandos) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + banco.toAbsolutePath());
             Statement st = c.createStatement()) {
            for (String comando : comandos) {
                st.execute(comando);
            }
        }
    }

    @Test
    void exportaEImportaIdaEVolta() throws Exception {
        Armazenamento origem = abrir("a.db", "ACME");
        Path arquivo = dir.resolve("saida").resolve("copia.db");
        naThread(origem, () -> {
            origem.exportar(arquivo);
            return null;
        });
        origem.close();
        assertTrue(Files.size(arquivo) > 0);

        Armazenamento destino = abrir("b.db", "OUTRO");
        Comparacao c = naThread(destino, () -> destino.compararImportacao(arquivo));
        assertEquals(1, c.atual().credores());
        assertEquals(1, c.novo().credores());

        Path backup = naThread(destino, () -> destino.importar(arquivo));
        assertEquals(Optional.of("ACME"), naThread(destino, () -> destino.apelido(CNPJ)));
        assertTrue(backup.getFileName().toString().startsWith("b.db.bak-"));
        assertTrue(Files.exists(backup));
        destino.close();
    }

    @Test
    void exportarSubstituiArquivoQueJaExiste() throws Exception {
        Armazenamento a = abrir("a.db", "ACME");
        Path arquivo = dir.resolve("copia.db");
        Files.writeString(arquivo, "lixo");
        naThread(a, () -> {
            a.exportar(arquivo);
            return null;
        });
        a.close();
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, b.versao());
        }
    }

    @Test
    void recusaArquivoQueNaoEBancoENaoMudaNada() throws Exception {
        Armazenamento a = abrir("a.db", "ACME");
        Path lixo = dir.resolve("lixo.db");
        Files.writeString(lixo, "isto não é um banco de dados sqlite, mesmo.".repeat(50));
        assertThrows(BancoIndisponivelException.class, () -> naThread(a, () -> a.importar(lixo)));
        assertEquals(Optional.of("ACME"), naThread(a, () -> a.apelido(CNPJ)));
        a.close();
    }

    @Test
    void recusaBancoSqliteDeOutroAssunto() throws Exception {
        Armazenamento a = abrir("a.db", "ACME");
        Path outro = dir.resolve("outro.db");
        executar(outro, "CREATE TABLE coisa (x TEXT)", "PRAGMA user_version = 1");
        assertThrows(BancoIndisponivelException.class, () -> naThread(a, () -> a.importar(outro)));
        assertEquals(Optional.of("ACME"), naThread(a, () -> a.apelido(CNPJ)));
        a.close();
    }

    @Test
    void recusaVersaoMaisNovaSemMexerNoArquivo() throws Exception {
        Armazenamento a = abrir("a.db", "ACME");
        Path novo = dir.resolve("novo.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(novo)) {
            // cria o esquema atual
        }
        executar(novo, "PRAGMA user_version = " + (SqliteDatabase.VERSAO_ATUAL + 1));
        byte[] antes = Files.readAllBytes(novo);
        BancoIndisponivelException e = assertThrows(BancoIndisponivelException.class, () -> naThread(a, () -> a.importar(novo)));
        assertTrue(e.getMessage().contains("mais nova"));
        assertEquals(List.of(), listarTemporarios());
        assertTrue(java.util.Arrays.equals(antes, Files.readAllBytes(novo)));
        assertEquals(Optional.of("ACME"), naThread(a, () -> a.apelido(CNPJ)));
        a.close();
    }

    @Test
    void importaBancoDeVersaoAnteriorMigrandoACopia() throws Exception {
        Path antigo = dir.resolve("antigo.db");
        executar(antigo,
                "CREATE TABLE credor (cnpj TEXT PRIMARY KEY, nome TEXT, apelido TEXT, atualizado_em TEXT NOT NULL)",
                "CREATE TABLE ne (numero TEXT PRIMARY KEY, cnpj TEXT, descricao TEXT, valor_original TEXT, lido_em TEXT)",
                "CREATE TABLE subelemento (ne TEXT NOT NULL, subelemento TEXT NOT NULL, valor_a_liquidar TEXT, lido_em TEXT, PRIMARY KEY (ne, subelemento))",
                "CREATE TABLE dh_lancada (id INTEGER PRIMARY KEY AUTOINCREMENT, ne TEXT NOT NULL, cnpj TEXT NOT NULL, subelemento TEXT, origem TEXT, valor_total TEXT, np TEXT, situacao TEXT NOT NULL, criada_em TEXT NOT NULL)",
                "CREATE TABLE nf_lancada (cnpj TEXT NOT NULL, numero_nf TEXT NOT NULL, dh_id INTEGER NOT NULL, emissao TEXT, valor TEXT, PRIMARY KEY (cnpj, numero_nf, dh_id))",
                "INSERT INTO credor(cnpj, apelido, atualizado_em) VALUES ('" + CNPJ + "','ANTIGO','2026-10-01')",
                "PRAGMA user_version = 1");
        byte[] antes = Files.readAllBytes(antigo);
        Armazenamento a = abrir("a.db", null);
        naThread(a, () -> a.importar(antigo));
        assertEquals(Optional.of("ANTIGO"), naThread(a, () -> a.apelido(CNPJ)));
        assertTrue(java.util.Arrays.equals(antes, Files.readAllBytes(antigo)), "o arquivo escolhido não é alterado");
        a.close();
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("a.db"))) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, b.versao());
        }
    }

    @Test
    void importaBancoDaVersao4SemPerderADhENaoInventaAClassificacao() throws Exception {
        Path v4 = dir.resolve("v4.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(v4); Statement st = b.conexao().createStatement()) {
            st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em, "
                    + "favorecido_ne, ug) VALUES ('2026NE000333', '" + CNPJ + "', '17', '2026NP000100', '100.00', "
                    + "'2026NP000500', 'registrada', '2026-10-10T10:00:00', NULL, '160001')");
            st.executeUpdate("ALTER TABLE dh_lancada DROP COLUMN classificacao");
            st.executeUpdate("ALTER TABLE dh_lancada DROP COLUMN tipo");
            st.executeUpdate("ALTER TABLE np_catalogo DROP COLUMN codigo_darf");
            st.executeUpdate("ALTER TABLE np_catalogo DROP COLUMN natureza_rendimento");
            st.execute("PRAGMA user_version = 4");
        }
        Armazenamento a = abrir("a.db", null);
        naThread(a, () -> a.importar(v4));
        var dhs = naThread(a, () -> a.listar());
        assertEquals(1, dhs.size());
        assertEquals("2026NP000500", dhs.get(0).np());
        assertEquals("160001", dhs.get(0).ug());
        assertEquals(null, dhs.get(0).classificacao(), "DH de banco antigo fica sem classificação");
        a.close();
    }

    @Test
    void exportarEImportarLevamAClassificacao() throws Exception {
        Path arquivo = dir.resolve("export.db");
        Armazenamento origem = abrir("origem.db", null);
        naThread(origem, () -> origem.registrarPreenchida(new br.tesouraria.siafi.dh.PedidoDh(
                new br.tesouraria.siafi.core.texto.NumeroNE(2026, 333), "2026NP000100", CNPJ, "ACME", "DESC", "17",
                List.of(new br.tesouraria.siafi.dh.NotaFiscal("5070", java.time.LocalDate.of(2026, 10, 1),
                        new java.math.BigDecimal("100.00"))),
                java.time.LocalDate.of(2026, 10, 20), java.time.LocalDate.of(2026, 10, 12),
                new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", "17001")), null, ""));
        naThread(origem, () -> { origem.exportar(arquivo); return null; });
        origem.close();
        Armazenamento destino = abrir("destino.db", null);
        naThread(destino, () -> destino.importar(arquivo));
        var dhs = naThread(destino, () -> destino.listar());
        assertEquals(1, dhs.size());
        assertEquals(br.tesouraria.siafi.dh.catalogo.ClassificacaoNp.NAO_OPTANTE, dhs.get(0).classificacao());
        destino.close();
    }

    @Test
    void arquivoInexistenteEmensagemClara() throws Exception {
        Armazenamento a = abrir("a.db", null);
        BancoIndisponivelException e = assertThrows(BancoIndisponivelException.class,
                () -> naThread(a, () -> a.compararImportacao(dir.resolve("nao-existe.db"))));
        assertTrue(e.getMessage().contains("Não achei"));
        a.close();
    }

    private List<String> listarTemporarios() throws Exception {
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".tmp")).toList();
        }
    }
}
