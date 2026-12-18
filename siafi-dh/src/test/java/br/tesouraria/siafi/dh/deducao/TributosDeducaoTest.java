package br.tesouraria.siafi.dh.deducao;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TributosDeducaoTest {

    private static BigDecimal v(String s) {
        return new BigDecimal(s);
    }

    @Test
    void doisVirgulaDois_sobre240() {
        TributosDeducao t = TributosDeducao.de("2,2", v("240.00"));

        assertEquals(List.of(
                new TributosDeducao.Tributo("IR", v("1.2"), v("2.88")),
                new TributosDeducao.Tributo("CSLL", v("1"), v("2.40"))),
                t.tributos());
        assertEquals(v("5.28"), t.valorDaReceita());
    }

    @Test
    void noveVirgulaQuarentaECinco_sobre1000() {
        TributosDeducao t = TributosDeducao.de("9,45", v("1000.00"));

        assertEquals(List.of(
                new TributosDeducao.Tributo("IR", v("4.8"), v("48.00")),
                new TributosDeducao.Tributo("CSLL", v("1"), v("10.00")),
                new TributosDeducao.Tributo("COFINS", v("3"), v("30.00")),
                new TributosDeducao.Tributo("PIS/PASEP", v("0.65"), v("6.50"))),
                t.tributos());
        assertEquals(v("94.50"), t.valorDaReceita());
    }

    @Test
    void umVirgulaVinteEQuatro_sobre100() {
        TributosDeducao t = TributosDeducao.de("1,24", v("100.00"));

        assertEquals(List.of(
                new TributosDeducao.Tributo("IR", v("0.24"), v("0.24")),
                new TributosDeducao.Tributo("CSLL", v("1"), v("1.00"))),
                t.tributos());
        assertEquals(v("1.24"), t.valorDaReceita());
    }

    @Test
    void arredondaMeioCentavoParaCima() {
        TributosDeducao t = TributosDeducao.de("2,2", v("0.50"));

        assertEquals(v("0.01"), t.tributos().get(0).valor());
        assertEquals(v("0.01"), t.tributos().get(1).valor());
    }

    @Test
    void percentuaisAceitosSaoAListaFechada() {
        assertEquals(List.of("2,2", "1,24", "5,85", "7,05", "9,45"), TributosDeducao.percentuaisAceitos());
    }

    @Test
    void percentualForaDaListaLanca() {
        assertThrows(IllegalArgumentException.class, () -> TributosDeducao.de("3,0", v("100.00")));
    }

    @Test
    void descricaoMostraOsTributosDeCadaPercentualDisponivel() {
        assertEquals("2,2%  (IR 1,2 + CSLL 1)", TributosDeducao.descricao("2,2"));
        assertEquals("1,24%  (IR 0,24 + CSLL 1)", TributosDeducao.descricao("1,24"));
        assertEquals("9,45%  (IR 4,8 + CSLL 1 + COFINS 3 + PIS/PASEP 0,65)", TributosDeducao.descricao("9,45"));
        assertEquals(5, TributosDeducao.percentuaisAceitos().size());
        TributosDeducao.percentuaisAceitos().forEach(p -> org.junit.jupiter.api.Assertions.assertTrue(
                TributosDeducao.descricao(p).startsWith(p + "%"), p));
    }

    @Test
    void canonicoAceitaAsFormasDigitadasEIgnoraOQueNaoEDaLista() {
        assertEquals(java.util.Optional.of("2,2"), TributosDeducao.canonico("2.2"));
        assertEquals(java.util.Optional.of("9,45"), TributosDeducao.canonico(" 9,450% "));
        assertEquals(java.util.Optional.empty(), TributosDeducao.canonico("3,0"));
        assertEquals(java.util.Optional.empty(), TributosDeducao.canonico(""));
        assertEquals(java.util.Optional.empty(), TributosDeducao.canonico(null));
    }

    @Test
    void cincoVirgulaOitentaECinco_sobre44315_56_calculaReceitaPeloPercentualTotal() {
        TributosDeducao t = TributosDeducao.de("5,85", v("44315.56"));

        assertEquals(v("2592.46"), t.valorDaReceita());
    }
}
