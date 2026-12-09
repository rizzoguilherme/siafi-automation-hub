package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.NfJaLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O mesmo comportamento da versão em memória ({@code InMemoryDhLancadaRepositoryTest}), agora no disco. */
class SqliteDhLancadaRepositoryTest {
    @TempDir Path dir;
    private static final String CNPJ = "11222333000181";
    private static final String OUTRO_CNPJ = "99888777000166";
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-10-13T15:00:00Z"), ZoneOffset.UTC);

    private static NotaFiscal nf(String numero, String emissao, String valor) {
        return new NotaFiscal(numero, LocalDate.parse(emissao), new BigDecimal(valor));
    }

    private static PedidoDh pedido(int numeroNe, String cnpj, NotaFiscal... nfs) {
        return new PedidoDh(new NumeroNE(2026, numeroNe), "2026NP000100", cnpj, "ACME", "DESCRICAO", "17",
                List.of(nfs), LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 12));
    }

    private SqliteDhLancadaRepository abrir(SqliteDatabase b) {
        return new SqliteDhLancadaRepository(b, RELOGIO);
    }

    @Test
    void registrarPreenchidaGuardaADhComTotalEDataESobreviveAReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        long id;
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            id = abrir(b).registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00"),
                    nf("5071", "2026-10-02", "11.02")));
        }
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            DhLancada dh = abrir(b).listar().get(0);
            assertEquals(id, dh.id());
            assertEquals("2026NE000333", dh.ne());
            assertEquals(CNPJ, dh.cnpj());
            assertEquals("17", dh.subelemento());
            assertEquals("2026NP000100", dh.origem());
            assertEquals(new BigDecimal("111.02"), dh.valorTotal());
            assertEquals(Situacao.PREENCHIDA, dh.situacao());
            assertNull(dh.np());
            assertEquals(LocalDate.of(2026, 10, 13), dh.criadaEm().toLocalDate());
            assertEquals(2, abrir(b).nfsJaLancadas(CNPJ, List.of(nf("5070", "2026-10-01", "1.00"),
                    nf("5071", "2026-10-02", "1.00"))).size());
        }
    }

    @Test
    void listaDaMaisNovaParaAMaisAntiga() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long a = dhs.registrarPreenchida(pedido(1, CNPJ, nf("1", "2026-10-01", "1.00")));
            long c = dhs.registrarPreenchida(pedido(2, CNPJ, nf("2", "2026-10-01", "1.00")));
            assertEquals(List.of(c, a), dhs.listar().stream().map(DhLancada::id).toList());
        }
    }

    @Test
    void nfJaLancadaPedeCnpjNumeroEEmissaoIguais() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));

            List<NfJaLancada> igual = dhs.nfsJaLancadas(CNPJ, List.of(nf("5070", "2026-10-01", "999.00")));
            assertEquals(1, igual.size());
            assertEquals("5070", igual.get(0).numero());
            assertEquals(LocalDate.of(2026, 10, 1), igual.get(0).emissao());
            assertEquals(LocalDate.of(2026, 10, 13), igual.get(0).dhCriadaEm());
            assertEquals(Situacao.PREENCHIDA, igual.get(0).situacao());

            assertTrue(dhs.nfsJaLancadas(CNPJ, List.of(nf("5070", "2025-10-01", "100.00"))).isEmpty(), "outra emissão");
            assertTrue(dhs.nfsJaLancadas(CNPJ, List.of(nf("5071", "2026-10-01", "100.00"))).isEmpty(), "outro número");
            assertTrue(dhs.nfsJaLancadas(OUTRO_CNPJ, List.of(nf("5070", "2026-10-01", "100.00"))).isEmpty(), "outro CNPJ");
            assertTrue(dhs.nfsJaLancadas(CNPJ, List.of()).isEmpty(), "nada consultado");
        }
    }

    @Test
    void dhNaoRegistradaNaoGeraAvisoDeNfDuplicada() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            dhs.marcarNaoRegistrada(id);
            assertTrue(dhs.nfsJaLancadas(CNPJ, List.of(nf("5070", "2026-10-01", "100.00"))).isEmpty());
        }
    }

    @Test
    void informarNpRegistraADhEMostraNpNoAviso() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            dhs.informarNp(id, " 2026NP000555 ");

            assertEquals(Situacao.REGISTRADA, dhs.listar().get(0).situacao());
            assertEquals("2026NP000555", dhs.listar().get(0).np());
            NfJaLancada aviso = dhs.nfsJaLancadas(CNPJ, List.of(nf("5070", "2026-10-01", "100.00"))).get(0);
            assertEquals(Situacao.REGISTRADA, aviso.situacao());
            assertEquals("2026NP000555", aviso.np());
        }
    }

    @Test
    void npForaDoFormatoEhRecusadaESemMudarNada() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            assertThrows(IllegalArgumentException.class, () -> dhs.informarNp(id, "555"));
            assertThrows(IllegalArgumentException.class, () -> dhs.informarNp(id, "2026NP55"));
            assertThrows(IllegalArgumentException.class, () -> dhs.informarNp(id, " "));
            assertThrows(IllegalArgumentException.class, () -> dhs.informarNp(id, null));
            assertEquals(Situacao.PREENCHIDA, dhs.listar().get(0).situacao());
        }
    }

    @Test
    void marcarNaoRegistradaTiraANpMasMantemADhNaListaESobreviveAReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            dhs.informarNp(id, "2026NP000555");
            dhs.marcarNaoRegistrada(id);
            dhs.marcarNaoRegistrada(id); // de novo: não muda nada e não falha
        }
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            DhLancada dh = abrir(b).listar().get(0);
            assertEquals(Situacao.NAO_REGISTRADA, dh.situacao());
            assertNull(dh.np(), "a NP é retirada");
            assertEquals(1, abrir(b).listar().size());
        }
    }

    @Test
    void depoisDeNaoRegistradaDaParaInformarANpDeNovoECorrigirONumero() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            dhs.marcarNaoRegistrada(id);
            dhs.informarNp(id, "2026NP000556");
            assertEquals(Situacao.REGISTRADA, dhs.listar().get(0).situacao());
            dhs.informarNp(id, "2026NP000557");
            assertEquals("2026NP000557", dhs.listar().get(0).np());
        }
    }

    @Test
    void apagarTiraADhEAsNfsEFicaApagadoDepoisDeReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            long outra = dhs.registrarPreenchida(pedido(334, CNPJ, nf("5071", "2026-10-01", "100.00")));
            dhs.informarNp(id, "2026NP000555");
            dhs.apagar(id);
            assertEquals(List.of(outra), dhs.listar().stream().map(DhLancada::id).toList());
            assertThrows(IllegalArgumentException.class, () -> dhs.apagar(id), "já foi apagada");
        }
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            SqliteDhLancadaRepository dhs = abrir(b);
            assertEquals(1, dhs.listar().size());
            assertTrue(dhs.nfsJaLancadas(CNPJ, List.of(nf("5070", "2026-10-01", "1.00"))).isEmpty());
            assertEquals(1, dhs.nfsJaLancadas(CNPJ, List.of(nf("5071", "2026-10-01", "1.00"))).size());
            try (Statement st = b.conexao().createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM nf_lancada")) {
                rs.next();
                assertEquals(1, rs.getInt(1), "nenhuma NF solta da DH apagada");
            }
        }
    }

    @Test
    void favorecidoDaNeFicaGuardadoEBlankVirarNaoVerificado() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            dhs.registrarPreenchida(pedido(333, CNPJ, nf("1", "2026-10-01", "1.00")), CNPJ);
            dhs.registrarPreenchida(pedido(334, CNPJ, nf("2", "2026-10-01", "1.00")), OUTRO_CNPJ);
            dhs.registrarPreenchida(pedido(335, CNPJ, nf("3", "2026-10-01", "1.00")), "  ");
            dhs.registrarPreenchida(pedido(336, CNPJ, nf("4", "2026-10-01", "1.00")));
            var lista = dhs.listar(); // da mais nova
            assertNull(lista.get(0).favorecidoNe());
            assertNull(lista.get(1).favorecidoNe());
            assertEquals(java.util.Optional.of(false), lista.get(2).favorecidoConfere());
            assertEquals(java.util.Optional.of(true), lista.get(3).favorecidoConfere());
        }
    }

    @Test
    void linhaAntigaComSituacaoDescartadaEhLidaComoNaoRegistrada() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            try (Statement st = b.conexao().createStatement()) {
                st.executeUpdate("INSERT INTO dh_lancada(ne, cnpj, situacao, criada_em) VALUES ('2026NE000333', '"
                        + CNPJ + "', 'descartada', '2026-10-10T10:00:00')");
            }
            assertEquals(Situacao.NAO_REGISTRADA, abrir(b).listar().get(0).situacao());
        }
    }

    @Test
    void dhInexistenteEhRecusada() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            assertThrows(IllegalArgumentException.class, () -> dhs.informarNp(42, "2026NP000555"));
            assertThrows(IllegalArgumentException.class, () -> dhs.marcarNaoRegistrada(42));
            assertThrows(IllegalArgumentException.class, () -> dhs.apagar(42));
        }
    }

    @Test
    void origemSugeridaPrefereAMesmaNeDepoisOMesmoCnpjEIgnoraNaoRegistradas() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            assertEquals(Optional.empty(), dhs.origemSugerida("2026NE000333", CNPJ));

            long preenchida = dhs.registrarPreenchida(pedido(333, CNPJ, nf("1", "2026-10-01", "1.00")));
            assertEquals(Optional.empty(), dhs.origemSugerida("2026NE000333", CNPJ), "preenchida não conta");

            dhs.informarNp(preenchida, "2026NP000500");
            long outraNe = dhs.registrarPreenchida(pedido(400, CNPJ, nf("2", "2026-10-01", "1.00")));
            dhs.informarNp(outraNe, "2026NP000600");

            assertEquals(Optional.of("2026NP000500"), dhs.origemSugerida("2026NE000333", CNPJ), "mesma NE");
            assertEquals(Optional.of("2026NP000600"), dhs.origemSugerida("2026NE000777", CNPJ), "mesmo CNPJ, a mais nova");
            assertEquals(Optional.empty(), dhs.origemSugerida("2026NE000777", OUTRO_CNPJ), "outro CNPJ");

            dhs.marcarNaoRegistrada(dhs.registrarPreenchida(pedido(333, CNPJ, nf("3", "2026-10-01", "1.00"))));
            assertEquals(Optional.of("2026NP000500"), dhs.origemSugerida("2026NE000333", CNPJ), "descartada não conta");
        }
    }

    @Test
    void guardaOTipoDeDespesaEOferecePeloBotaoUsar() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long id = dhs.registrarPreenchida(pedido(333, CNPJ, nf("1", "2026-10-01", "1.00")), null, "",
                    br.tesouraria.siafi.dh.regras.TipoDespesa.PERMANENTE);
            dhs.registrarPreenchida(pedido(334, CNPJ, nf("2", "2026-10-01", "1.00")));
            assertEquals(br.tesouraria.siafi.dh.regras.TipoDespesa.PERMANENTE, dhs.listar().get(1).tipo());
            assertEquals(null, dhs.listar().get(0).tipo(), "sem tipo informado fica nulo");
            dhs.informarNp(id, "2026NP000500");
            var oferecidas = dhs.origensSugeridas("", "2026NE000999", CNPJ, Optional.empty(), 3);
            assertEquals(1, oferecidas.size());
            assertEquals("2026NP000500", oferecidas.get(0).np());
            assertEquals(br.tesouraria.siafi.dh.regras.TipoDespesa.PERMANENTE, oferecidas.get(0).tipo());
        }
    }

    @Test
    void falhaNoMeioDaGravacaoNaoDeixaDhSolta() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            try (Statement st = b.conexao().createStatement()) {
                st.executeUpdate("DROP TABLE nf_lancada"); // a segunda parte da gravação vai falhar
            }
            assertThrows(BancoIndisponivelException.class,
                    () -> dhs.registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00"))));
            try (Statement st = b.conexao().createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM dh_lancada")) {
                rs.next();
                assertEquals(0, rs.getInt(1), "a DH não pode ficar sem as NFs");
            }
            assertTrue(b.conexao().getAutoCommit(), "a conexão volta ao normal");
        }
    }

    @Test
    void naoGuardaDadoBancarioNemNadaAlemDoPrevisto() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            abrir(b).registrarPreenchida(pedido(333, CNPJ, nf("5070", "2026-10-01", "100.00")));
            try (Statement st = b.conexao().createStatement();
                 ResultSet rs = st.executeQuery("SELECT name FROM pragma_table_info('dh_lancada')")) {
                java.util.Set<String> colunas = new java.util.TreeSet<>();
                while (rs.next()) {
                    colunas.add(rs.getString(1));
                }
                assertEquals(java.util.Set.of("id", "ne", "cnpj", "subelemento", "origem", "valor_total", "np",
                        "situacao", "criada_em", "favorecido_ne", "ug", "classificacao", "tipo"), colunas);
            }
        }
    }

    @Test
    void origemSugeridaComUgConhecidaIgnoraDhDeOutraUgEGuardaAUgDaDh() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long daPrimeira = dhs.registrarPreenchida(pedido(91, CNPJ, nf("1", "2026-10-01", "1.00")), null, "160001");
            dhs.informarNp(daPrimeira, "2026NP000500");
            long daSegunda = dhs.registrarPreenchida(pedido(91, CNPJ, nf("2", "2026-10-01", "1.00")), null, "160002");
            dhs.informarNp(daSegunda, "2026NP000700");
            long antiga = dhs.registrarPreenchida(pedido(92, CNPJ, nf("3", "2026-10-01", "1.00")));
            dhs.informarNp(antiga, "2026NP000300");

            assertEquals(Optional.of("2026NP000500"), dhs.origemSugerida("160001", "2026NE000091", CNPJ));
            assertEquals(Optional.of("2026NP000700"), dhs.origemSugerida("160002", "2026NE000091", CNPJ));
            assertEquals(Optional.of("2026NP000300"), dhs.origemSugerida("160003", "2026NE000092", CNPJ),
                    "DH sem UG (antiga) vale para qualquer UG");
            assertEquals(Optional.of("2026NP000700"), dhs.origemSugerida("", "2026NE000091", CNPJ),
                    "sem UG conhecida não filtra: a DH mais nova da mesma NE");
            assertEquals("160002", dhs.listar().stream().filter(d -> d.id() == daSegunda).findFirst().orElseThrow().ug());
            assertEquals("", dhs.listar().stream().filter(d -> d.id() == antiga).findFirst().orElseThrow().ug());
        }
    }

    /** Pedido de Não Optante (com dedução), para classificar a DH lançada. */
    private static PedidoDh naoOptante(int numeroNe, String cnpj, NotaFiscal... nfs) {
        return new PedidoDh(new NumeroNE(2026, numeroNe), "2026NP000100", cnpj, "ACME", "DESCRICAO", "17",
                List.of(nfs), LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 12),
                new DadosDeducao("2,2", "6147", "17001"));
    }

    @Test
    void registrarGuardaAClassificacaoDoPedidoOptanteOuNaoOptante() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            dhs.registrarPreenchida(pedido(1, CNPJ, nf("1", "2026-10-01", "1.00")));
            dhs.registrarPreenchida(naoOptante(2, CNPJ, nf("2", "2026-10-01", "1.00")));
            List<DhLancada> lista = dhs.listar();
            assertEquals(ClassificacaoNp.NAO_OPTANTE, lista.get(0).classificacao());
            assertEquals(ClassificacaoNp.OPTANTE, lista.get(1).classificacao());
            try (Statement st = b.conexao().createStatement();
                 ResultSet rs = st.executeQuery("SELECT classificacao FROM dh_lancada ORDER BY id")) {
                assertTrue(rs.next());
                assertEquals("OPTANTE", rs.getString(1));
                assertTrue(rs.next());
                assertEquals("NAO_OPTANTE", rs.getString(1));
            }
        }
    }

    @Test
    void origemSugeridaComFiltroNaoOptanteIgnoraOptanteELinhasAntigas() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteDhLancadaRepository dhs = abrir(b);
            long optante = dhs.registrarPreenchida(pedido(333, CNPJ, nf("1", "2026-10-01", "1.00")));
            dhs.informarNp(optante, "2026NP000500");
            long naoOptante = dhs.registrarPreenchida(naoOptante(333, CNPJ, nf("2", "2026-10-01", "1.00")));
            dhs.informarNp(naoOptante, "2026NP000600");
            Optional<ClassificacaoNp> exigeNaoOptante = Optional.of(ClassificacaoNp.NAO_OPTANTE);

            assertEquals(Optional.of("2026NP000600"),
                    dhs.origemSugerida("", "2026NE000333", CNPJ, exigeNaoOptante), "a Não Optante da mesma NE");
            assertEquals(Optional.of("2026NP000600"),
                    dhs.origemSugerida("", "2026NE000333", CNPJ, Optional.empty()), "sem filtro: a mais nova, como hoje");

            long soOptante = dhs.registrarPreenchida(pedido(444, CNPJ, nf("3", "2026-10-01", "1.00")));
            dhs.informarNp(soOptante, "2026NP000700");
            assertEquals(Optional.of("2026NP000600"),
                    dhs.origemSugerida("", "2026NE000444", CNPJ, exigeNaoOptante), "mesmo CNPJ, só Não Optante");
            assertEquals(Optional.of("2026NP000700"),
                    dhs.origemSugerida("", "2026NE000444", CNPJ, Optional.empty()));
            assertEquals(Optional.empty(), dhs.origemSugerida("", "2026NE000999", OUTRO_CNPJ, exigeNaoOptante));

            // Linha antiga (classificação vazia): sem filtro continua valendo; com o filtro Não Optante não entra.
            try (Statement st = b.conexao().createStatement()) {
                st.executeUpdate("UPDATE dh_lancada SET classificacao = '' WHERE id = " + naoOptante);
            }
            assertEquals(Optional.empty(), dhs.origemSugerida("", "2026NE000333", CNPJ, exigeNaoOptante),
                    "a Optante e a linha sem classificação ficam fora do filtro");
            assertEquals(Optional.of("2026NP000600"), dhs.origemSugerida("", "2026NE000333", CNPJ, Optional.empty()),
                    "sem filtro, igual a antes");
        }
    }
}
