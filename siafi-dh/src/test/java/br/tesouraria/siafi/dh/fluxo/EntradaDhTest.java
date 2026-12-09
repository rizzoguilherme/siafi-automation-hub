package br.tesouraria.siafi.dh.fluxo;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.NotaFiscal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntradaDhTest {
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("100.00")));

    private static EntradaDh entrada(String ne, String origem, String cnpj, String apelido, String subelemento) {
        return new EntradaDh(ne, origem, cnpj, apelido, subelemento, LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS);
    }

    @Test
    void entradasCorretasPassam() {
        assertTrue(entrada("333", "2026NP000555", "11222333000181", "ACME", "17").validar().isEmpty());
        assertTrue(entrada("333", "555", "11222333000181", "ACME", "01").validar().isEmpty());
        assertTrue(entrada("2026NE000333", "-", "11222333000181", "ACME", "17").validar().isEmpty());
    }

    @Test
    void subelementoVazioEhAceitoESignificaLerDaNe() {
        assertTrue(entrada("333", "-", "11222333000181", "ACME", "").validar().isEmpty());
        assertTrue(entrada("333", "-", "11222333000181", "ACME", "  ").subelementoVazio());
        assertTrue(entrada("333", "-", "11222333000181", "ACME", null).validar().isEmpty());
    }

    @Test
    void entradasInvalidasSaoRecusadasComMensagem() {
        assertTrue(entrada("abc", "-", "11222333000181", "ACME", "17").validar().isPresent());
        assertTrue(entrada("333", "NP555", "11222333000181", "ACME", "17").validar().isPresent());
        assertTrue(entrada("333", "-", "112", "ACME", "17").validar().isPresent());
        assertTrue(entrada("333", "-", "11222333000181", "acme", "17").validar().isPresent());
        assertTrue(entrada("333", "-", "11222333000181", "ACME", "x7").validar().isPresent());
    }

    @Test
    void origemVaziaOuTracoSignificaPorCnpj() {
        assertTrue(entrada("333", "", "11222333000181", "ACME", "17").porCnpj());
        assertTrue(entrada("333", null, "11222333000181", "ACME", "17").porCnpj());
        assertTrue(entrada("333", "-", "11222333000181", "ACME", "17").porCnpj());
        assertFalse(entrada("333", "555", "11222333000181", "ACME", "17").porCnpj());
    }

    @Test
    void deTextosAceitaCnpjComPontuacaoEApelidoEmMinusculas() {
        EntradaDh e = EntradaDh.deTextos("333", "", "11.222.333/0001-81", " acme ", "17", "", "07/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "3.075,40"}));
        assertEquals("11222333000181", e.cnpj());
        assertEquals("ACME", e.apelido());
        assertEquals(null, e.vencimento());
        assertEquals(LocalDate.of(2026, 10, 7), e.ateste());
        assertEquals(new BigDecimal("3075.40"), e.nfs().get(0).valor());
        assertEquals(Optional.empty(), e.validar());
    }

    @Test
    void deTextosRecusaValorComPontoDecimalEmVezDeInterpretarComoMilhar() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EntradaDh.deTextos(
                "333", "", "11222333000181", "ACME", "17", "", "07/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "267.30"})));
        assertTrue(e.getMessage().contains("267.30"), e.getMessage());
        assertTrue(e.getMessage().contains("3.075,40"), e.getMessage());
    }

    @Test
    void deTextosRecusaDataForaDoFormatoEFaltaDeNf() {
        assertThrows(IllegalArgumentException.class, () -> EntradaDh.deTextos("333", "", "11222333000181", "ACME",
                "17", "", "2026-10-07", List.<String[]>of(new String[] {"5070", "01/10/2026", "100,00"})));
        assertTrue(EntradaDh.deTextos("333", "", "11222333000181", "ACME", "17", "", "07/10/2026",
                List.<String[]>of()).validar().isPresent());
        assertThrows(IllegalArgumentException.class, () -> EntradaDh.deTextos("333", "", "11222333000181", "ACME",
                "17", "", "07/10/2026", List.<String[]>of(new String[] {"", "", "5,00"})));
    }

    @Test
    void deTextosIgnoraLinhasDeNfTotalmenteVazias() {
        EntradaDh e = EntradaDh.deTextos("333", "", "11222333000181", "ACME", "17", "", "07/10/2026",
                List.of(new String[] {"5070", "01/10/2026", "100,00"}, new String[] {"", "", ""}));
        assertEquals(1, e.nfs().size());
    }

    @Test
    void nfRepetidaEApelidoLongoDemaisSaoRecusadosNaValidacao() {
        EntradaDh repetida = new EntradaDh("333", "-", "11222333000181", "ACME", "17", null, LocalDate.of(2026, 10, 7),
                List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), BigDecimal.TEN),
                        new NotaFiscal("5070", LocalDate.of(2026, 10, 2), BigDecimal.TEN)));
        assertTrue(repetida.validar().isPresent());
        assertTrue(entrada("333", "-", "11222333000181", "ABCDEFGHIJKLMNOPQRSTUVWXYZ", "17").validar().isPresent());
    }

    @Test
    void exigirValidaDevolveAEntradaOuLancaComAMensagemParaOUsuario() {
        EntradaDh boa = entrada("333", "-", "11222333000181", "ACME", "17");
        assertSame(boa, boa.exigirValida());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> entrada("abc", "-", "11222333000181", "ACME", "17").exigirValida());
        assertTrue(e.getMessage().contains("abc"), e.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> entrada("333", "-", "11222333000181", "ACME", "17a").exigirValida());
    }

    @Test
    void ugDaNotaVaziaOuDeSeisNumerosValeEOutroFormatoNao() {
        java.util.List<NotaFiscal> nfs = java.util.List.of(new NotaFiscal("5070", java.time.LocalDate.of(2026, 10, 1),
                new java.math.BigDecimal("100.00")));
        EntradaDh base = new EntradaDh("333", "-", "11222333000181", "ACME", "17", java.time.LocalDate.of(2026, 10, 14),
                java.time.LocalDate.of(2026, 10, 7), nfs);
        assertEquals("", base.ugDaNota()); // o construtor antigo: sem troca de UG
        assertTrue(base.validar().isEmpty());
        for (String ug : new String[] {"", "  ", "167777"}) {
            assertTrue(new EntradaDh(base.ne(), base.dhOrigem(), base.cnpj(), base.apelido(), base.subelemento(),
                    base.vencimento(), base.ateste(), base.nfs(), ug).validar().isEmpty(), ug);
        }
        for (String ug : new String[] {"1673", "16730A", "1673045"}) {
            assertTrue(new EntradaDh(base.ne(), base.dhOrigem(), base.cnpj(), base.apelido(), base.subelemento(),
                    base.vencimento(), base.ateste(), base.nfs(), ug).validar().orElse("").contains("UG da nota"), ug);
        }
    }

    @Test
    void deTextosLeAUgDaNota() {
        EntradaDh e = EntradaDh.deTextos("333", "-", "11.222.333/0001-81", "acme", "17", "", "07/10/2026",
                java.util.List.<String[]>of(new String[] {"5070", "01/10/2026", "100,00"}), " 167777 ");
        assertEquals("167777", e.ugDaNota());
        assertEquals("", EntradaDh.deTextos("333", "-", "11222333000181", "acme", "17", "", "07/10/2026",
                java.util.List.<String[]>of(new String[] {"5070", "01/10/2026", "100,00"})).ugDaNota());
    }

    private static final List<String[]> UMA_NF = List.<String[]>of(new String[] {"5070", "01/10/2026", "240,00"});

    private static EntradaDh deTextosNaoOptante(String percentual, String codigo, String natureza) {
        return EntradaDh.deTextos("333", "-", "11222333000181", "ACME", "30", "", "07/10/2026", UMA_NF, "",
                percentual, codigo, natureza);
    }

    @Test
    void deTextosComTresCamposVazios_eOptante() {
        EntradaDh e = deTextosNaoOptante("", "", "");
        assertEquals(null, e.deducao());
        assertEquals(Optional.empty(), e.validar());
        // A forma de 9 argumentos continua sendo Optante.
        assertEquals(null, EntradaDh.deTextos("333", "-", "11222333000181", "ACME", "30", "", "07/10/2026", UMA_NF, "")
                .deducao());
    }

    @Test
    void deTextosComTresCamposPreenchidosViramDadosDeducao() {
        EntradaDh e = deTextosNaoOptante(" 2.2 ", " 6147 ", "17001");
        assertEquals(new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", "17001"), e.deducao());
        assertEquals(Optional.empty(), e.validar());
    }

    @Test
    void deTextosLevaVencimentoEPagamentoDaDeducao() {
        var d = EntradaDh.deTextos("333", "-", "11222333000181", "ACME", "30", "", "07/10/2026", UMA_NF, "",
                "2,2", "6147", "17001", "20/11/2026", "").deducao();
        assertEquals(java.time.LocalDate.of(2026, 11, 20), d.vencimento());
        assertEquals(null, d.pagamento());
        assertThrows(IllegalArgumentException.class, () -> EntradaDh.deTextos("333", "-", "11222333000181", "ACME",
                "30", "", "07/10/2026", UMA_NF, "", "2,2", "6147", "17001", "20-11", ""));
    }

    @Test
    void deTextosComPercentualSemCodigoOuNaturezaUsaOsDaOrigem() {
        assertEquals(new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "", "17001"),
                deTextosNaoOptante("2,2", "", "17001").deducao());
        assertEquals(new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", ""),
                deTextosNaoOptante("2,2", "6147", " ").deducao());
        assertEquals(new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "", ""),
                deTextosNaoOptante("2,2", "", "").deducao());
    }

    @Test
    void deTextosComCodigoOuNaturezaSemPercentualLanca() {
        IllegalArgumentException semPercentual = assertThrows(IllegalArgumentException.class,
                () -> deTextosNaoOptante("", "6147", "17001"));
        assertTrue(semPercentual.getMessage().startsWith("Preencha o Percentual"), semPercentual.getMessage());
    }

    @Test
    void deTextosComCodigoDe3DigitosOuPercentualInvalidoLanca() {
        assertThrows(IllegalArgumentException.class, () -> deTextosNaoOptante("2,2", "614", "17001"));
        assertThrows(IllegalArgumentException.class, () -> deTextosNaoOptante("2,2", "6147", "1700"));
        assertThrows(IllegalArgumentException.class, () -> deTextosNaoOptante("3,0", "6147", "17001"));
    }

    @Test
    void entradaComDeducaoRepassaOGrupoAoPedido() {
        EntradaDh semDeducao = entrada("333", "-", "11222333000181", "ACME", "30");
        assertEquals(null, semDeducao.deducao());
        br.tesouraria.siafi.dh.deducao.DadosDeducao dados = new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", "17001");
        EntradaDh comDeducao = new EntradaDh("333", "-", "11222333000181", "ACME", "30", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS, "", dados);
        assertEquals(dados, comDeducao.deducao());
        assertEquals(Optional.empty(), comDeducao.validar());
    }
}
