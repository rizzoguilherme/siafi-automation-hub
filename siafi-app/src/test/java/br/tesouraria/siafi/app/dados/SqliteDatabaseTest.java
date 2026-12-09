package br.tesouraria.siafi.app.dados;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteDatabaseTest {
    @TempDir Path dir;

    private static List<String> tabelas(SqliteDatabase banco) throws Exception {
        List<String> nomes = new ArrayList<>();
        try (Statement st = banco.conexao().createStatement();
             ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name")) {
            while (rs.next()) nomes.add(rs.getString(1));
        }
        return nomes;
    }

    @Test
    void criaOArquivoAsPastasEOEsquemaDaVersao1() throws Exception {
        Path arquivo = dir.resolve("pasta").resolve("nova").resolve("dados.db");
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            assertTrue(Files.exists(arquivo));
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
            assertEquals(List.of("credor", "dh_lancada", "ne", "nf_lancada", "np_catalogo", "subelemento"), tabelas(banco));
        }
    }

    @Test
    void reabrirNaoRecriaNemApagaOQueJaEstava() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo);
             Statement st = banco.conexao().createStatement()) {
            st.executeUpdate("INSERT INTO credor(cnpj, apelido, atualizado_em) VALUES ('11222333000181','ACME','2026-10-10')");
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo);
             Statement st = banco.conexao().createStatement();
             ResultSet rs = st.executeQuery("SELECT apelido FROM credor")) {
            assertTrue(rs.next());
            assertEquals("ACME", rs.getString(1));
        }
    }

    @Test
    void bancoDeUmaVersaoMaisNovaNaoEAberto() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo);
             Statement st = c.createStatement()) {
            st.execute("PRAGMA user_version = 99");
        }
        BancoIndisponivelException erro = assertThrows(BancoIndisponivelException.class, () -> SqliteDatabase.abrir(arquivo));
        assertTrue(erro.getMessage().contains("mais nova"), erro.getMessage());
    }

    @Test
    void arquivoQueNaoEUmBancoViraBancoIndisponivelSemApagarOArquivo() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        Files.writeString(arquivo, "isto não é um banco sqlite, é só lixo de texto suficiente para falhar ao abrir");
        assertThrows(BancoIndisponivelException.class, () -> SqliteDatabase.abrir(arquivo));
        assertTrue(Files.exists(arquivo), "um arquivo ilegível nunca pode ser apagado pela ferramenta");
    }

    @Test
    void caminhoPadraoFicaEmLocalAppDataOuNaPastaDoUsuario() {
        assertEquals(Path.of("C:\\Users\\x\\AppData\\Local", "siafi-automation-hub", "dados.db"),
                SqliteDatabase.caminhoPadrao(java.util.Map.of("LOCALAPPDATA", "C:\\Users\\x\\AppData\\Local"), "/home/u"));
        assertEquals(Path.of("/home/u", "siafi-automation-hub", "dados.db"), SqliteDatabase.caminhoPadrao(java.util.Map.of(), "/home/u"));
    }

    @Test
    void bancoNovoNasceNaVersao3ComAsColunasNovas() throws Exception {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
            assertEquals(java.util.Set.of("id", "ne", "cnpj", "subelemento", "origem", "valor_total", "np", "situacao",
                    "criada_em", "favorecido_ne", "ug", "classificacao", "tipo"), colunas(banco, "dh_lancada"));
            assertTrue(colunas(banco, "ne").contains("cnpj_favorecido"), colunas(banco, "ne").toString());
        }
    }

    @Test
    void bancoDaVersao1MigraSemPerderDadosEPassaDescartadaParaNaoRegistrada() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (java.sql.Connection c = java.sql.DriverManager.getConnection("jdbc:sqlite:" + arquivo.toAbsolutePath());
             Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE credor (cnpj TEXT PRIMARY KEY, nome TEXT, apelido TEXT, atualizado_em TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE ne (numero TEXT PRIMARY KEY, cnpj TEXT, descricao TEXT, valor_original TEXT, lido_em TEXT)");
            st.executeUpdate("CREATE TABLE subelemento (ne TEXT NOT NULL, subelemento TEXT NOT NULL, valor_a_liquidar TEXT, lido_em TEXT, PRIMARY KEY (ne, subelemento))");
            st.executeUpdate("CREATE TABLE dh_lancada (id INTEGER PRIMARY KEY AUTOINCREMENT, ne TEXT NOT NULL, cnpj TEXT NOT NULL, subelemento TEXT, origem TEXT, valor_total TEXT, np TEXT, situacao TEXT NOT NULL, criada_em TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE nf_lancada (cnpj TEXT NOT NULL, numero_nf TEXT NOT NULL, dh_id INTEGER NOT NULL REFERENCES dh_lancada(id), emissao TEXT, valor TEXT, PRIMARY KEY (cnpj, numero_nf, dh_id))");
            st.executeUpdate("INSERT INTO credor VALUES ('11222333000181', 'ACME LTDA', 'ACME', '2026-10-01')");
            st.executeUpdate("INSERT INTO ne VALUES ('2026NE000333', '11222333000181', 'DESCRICAO', NULL, '2026-10-10')");
            st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em) VALUES ('2026NE000333', '11222333000181', '17', '2026NP000100', '100.00', NULL, 'descartada', '2026-10-10T10:00:00')");
            st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em) VALUES ('2026NE000334', '11222333000181', '17', '2026NP000100', '50.00', '2026NP000555', 'registrada', '2026-10-11T10:00:00')");
            st.executeUpdate("INSERT INTO nf_lancada VALUES ('11222333000181', '5070', 1, '2026-10-01', '100.00')");
            st.execute("PRAGMA user_version = 1");
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
            try (Statement st = banco.conexao().createStatement()) {
                var rs = st.executeQuery("SELECT id, situacao, np, favorecido_ne FROM dh_lancada ORDER BY id");
                assertTrue(rs.next());
                assertEquals("não registrada", rs.getString("situacao"), "descartada virou não registrada");
                assertEquals(null, rs.getString("favorecido_ne"), "DH antiga: favorecido não verificado");
                assertTrue(rs.next());
                assertEquals("registrada", rs.getString("situacao"));
                assertEquals("2026NP000555", rs.getString("np"), "o que já estava registrado não muda");
                rs = st.executeQuery("SELECT cnpj, cnpj_favorecido FROM ne WHERE numero = '2026NE000333'");
                assertTrue(rs.next());
                assertEquals("11222333000181", rs.getString("cnpj"), "o CNPJ digitado antes continua guardado");
                assertEquals(null, rs.getString("cnpj_favorecido"), "NE antiga: favorecido ainda não lido");
                rs = st.executeQuery("SELECT COUNT(*) FROM nf_lancada");
                rs.next();
                assertEquals(1, rs.getInt(1));
                rs = st.executeQuery("SELECT apelido FROM credor");
                rs.next();
                assertEquals("ACME", rs.getString(1));
            }
        }
        // Abrir de novo não migra outra vez nem muda nada.
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
        }
    }

    private static java.util.Set<String> colunas(SqliteDatabase banco, String tabela) throws Exception {
        java.util.Set<String> nomes = new java.util.TreeSet<>();
        try (Statement st = banco.conexao().createStatement();
             var rs = st.executeQuery("SELECT name FROM pragma_table_info('" + tabela + "')")) {
            while (rs.next()) {
                nomes.add(rs.getString(1));
            }
        }
        return nomes;
    }

    @Test
    void bancoDaVersao2MigraParaAUgNaChaveDaNeSemPerderDados() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo.toAbsolutePath());
             Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE credor (cnpj TEXT PRIMARY KEY, nome TEXT, apelido TEXT, atualizado_em TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE ne (numero TEXT PRIMARY KEY, cnpj TEXT, descricao TEXT, valor_original TEXT, lido_em TEXT, cnpj_favorecido TEXT)");
            st.executeUpdate("CREATE TABLE subelemento (ne TEXT NOT NULL, subelemento TEXT NOT NULL, valor_a_liquidar TEXT, lido_em TEXT, PRIMARY KEY (ne, subelemento))");
            st.executeUpdate("CREATE TABLE dh_lancada (id INTEGER PRIMARY KEY AUTOINCREMENT, ne TEXT NOT NULL, cnpj TEXT NOT NULL, subelemento TEXT, origem TEXT, valor_total TEXT, np TEXT, situacao TEXT NOT NULL, criada_em TEXT NOT NULL, favorecido_ne TEXT)");
            st.executeUpdate("CREATE TABLE nf_lancada (cnpj TEXT NOT NULL, numero_nf TEXT NOT NULL, dh_id INTEGER NOT NULL REFERENCES dh_lancada(id), emissao TEXT, valor TEXT, PRIMARY KEY (cnpj, numero_nf, dh_id))");
            st.executeUpdate("INSERT INTO ne VALUES ('2026NE000091', '11222333000181', 'DESCRICAO', NULL, '2026-10-10', '99988877000166')");
            st.executeUpdate("INSERT INTO subelemento VALUES ('2026NE000091', '17', '123.45', '2026-10-10')");
            st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em, favorecido_ne) VALUES ('2026NE000091', '11222333000181', '17', '2026NP000100', '100.00', NULL, 'preenchida', '2026-10-10T10:00:00', NULL)");
            st.executeUpdate("INSERT INTO nf_lancada VALUES ('11222333000181', '5070', 1, '2026-10-01', '100.00')");
            st.execute("PRAGMA user_version = 2");
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo);
             Statement st = banco.conexao().createStatement()) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
            var rs = st.executeQuery("SELECT ug, descricao, cnpj_favorecido FROM ne WHERE numero = '2026NE000091'");
            assertTrue(rs.next());
            assertEquals("", rs.getString("ug"), "NE antiga: UG desconhecida");
            assertEquals("DESCRICAO", rs.getString("descricao"));
            assertEquals("99988877000166", rs.getString("cnpj_favorecido"));
            rs = st.executeQuery("SELECT ug, valor_a_liquidar FROM subelemento WHERE ne = '2026NE000091'");
            assertTrue(rs.next());
            assertEquals("", rs.getString("ug"));
            assertEquals("123.45", rs.getString("valor_a_liquidar"));
            rs = st.executeQuery("SELECT ug, np FROM dh_lancada");
            assertTrue(rs.next());
            assertEquals("", rs.getString("ug"));
            rs = st.executeQuery("SELECT COUNT(*) FROM nf_lancada");
            rs.next();
            assertEquals(1, rs.getInt(1));
            // A chave agora é UG + número: a mesma NE em outra UG é outra linha; a mesma UG de novo é conflito.
            st.executeUpdate("INSERT INTO ne(ug, numero) VALUES ('160001', '2026NE000091')");
            assertThrows(java.sql.SQLException.class, () -> st.executeUpdate("INSERT INTO ne(ug, numero) VALUES ('160001', '2026NE000091')"));
        }
    }

    @Test
    void bancoDaVersao4MigraParaAClassificacaoSemPerderDados() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo.toAbsolutePath());
             Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE credor (cnpj TEXT PRIMARY KEY, nome TEXT, apelido TEXT, atualizado_em TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE ne (ug TEXT NOT NULL DEFAULT '', numero TEXT NOT NULL, cnpj TEXT, descricao TEXT, valor_original TEXT, lido_em TEXT, cnpj_favorecido TEXT, PRIMARY KEY (ug, numero))");
            st.executeUpdate("CREATE TABLE subelemento (ug TEXT NOT NULL DEFAULT '', ne TEXT NOT NULL, subelemento TEXT NOT NULL, valor_a_liquidar TEXT, lido_em TEXT, PRIMARY KEY (ug, ne, subelemento))");
            st.executeUpdate("CREATE TABLE dh_lancada (id INTEGER PRIMARY KEY AUTOINCREMENT, ne TEXT NOT NULL, cnpj TEXT NOT NULL, subelemento TEXT, origem TEXT, valor_total TEXT, np TEXT, situacao TEXT NOT NULL, criada_em TEXT NOT NULL, favorecido_ne TEXT, ug TEXT NOT NULL DEFAULT '')");
            st.executeUpdate("CREATE TABLE nf_lancada (cnpj TEXT NOT NULL, numero_nf TEXT NOT NULL, dh_id INTEGER NOT NULL REFERENCES dh_lancada(id), emissao TEXT, valor TEXT, PRIMARY KEY (cnpj, numero_nf, dh_id))");
            st.executeUpdate("CREATE TABLE np_catalogo (ug TEXT NOT NULL, np TEXT NOT NULL, credor TEXT, estado TEXT, valor_liquido TEXT, deducoes TEXT, encargos TEXT, classificacao TEXT NOT NULL, tem_aba_deducao INTEGER NOT NULL, observacao TEXT, situacao TEXT, itens INTEGER NOT NULL, ne TEXT, subelemento TEXT, lida_em TEXT NOT NULL, PRIMARY KEY (ug, np))");
            st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em, favorecido_ne, ug) VALUES ('2026NE000333', '11222333000181', '17', '2026NP000100', '100.00', '2026NP000500', 'registrada', '2026-10-10T10:00:00', NULL, '160001')");
            st.executeUpdate("INSERT INTO nf_lancada VALUES ('11222333000181', '5070', 1, '2026-10-01', '100.00')");
            st.execute("PRAGMA user_version = 4");
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo);
             Statement st = banco.conexao().createStatement()) {
            assertEquals(SqliteDatabase.VERSAO_ATUAL, banco.versao());
            assertEquals(7, banco.versao());
            var rs = st.executeQuery("SELECT np, situacao, ug, classificacao FROM dh_lancada");
            assertTrue(rs.next());
            assertEquals("2026NP000500", rs.getString("np"), "a DH antiga continua registrada");
            assertEquals("registrada", rs.getString("situacao"));
            assertEquals("160001", rs.getString("ug"));
            assertEquals("", rs.getString("classificacao"), "linha antiga fica sem classificação");
            assertFalse(rs.next());
            rs = st.executeQuery("SELECT COUNT(*) FROM nf_lancada");
            rs.next();
            assertEquals(1, rs.getInt(1), "as NFs antigas continuam");
        }
    }

    @Test
    void bancoDaVersao6GanhaAsColunasDoCodigoDarfSemPerderAsNps() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo); Statement st = banco.conexao().createStatement()) {
            st.executeUpdate("INSERT INTO np_catalogo(ug, np, credor, estado, valor_liquido, deducoes, encargos, classificacao, "
                    + "tem_aba_deducao, observacao, situacao, itens, ne, subelemento, lida_em) VALUES ('160001', '2026NP000100', "
                    + "'11222333000181', 'REALIZADO', '1,00', '0,02', '0,00', 'NAO_OPTANTE', 1, '', 'DSP101', 1, '2026NE000001', '07', "
                    + "'2026-10-10T10:00:00')");
            st.execute("PRAGMA user_version = 6");
        }
        // Simula um banco v6: sem as duas colunas novas.
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + arquivo.toAbsolutePath()); Statement st = c.createStatement()) {
            st.executeUpdate("ALTER TABLE np_catalogo DROP COLUMN codigo_darf");
            st.executeUpdate("ALTER TABLE np_catalogo DROP COLUMN natureza_rendimento");
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo); Statement st = banco.conexao().createStatement()) {
            assertEquals(7, banco.versao());
            var rs = st.executeQuery("SELECT np, codigo_darf, natureza_rendimento FROM np_catalogo");
            assertTrue(rs.next());
            assertEquals("2026NP000100", rs.getString("np"));
            assertEquals("", rs.getString("codigo_darf"));
            assertEquals("", rs.getString("natureza_rendimento"));
            assertFalse(rs.next());
        }
    }
}
