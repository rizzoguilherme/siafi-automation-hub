package br.tesouraria.siafi.core.texto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MascarasTest {
    @Test
    void dataSoComNumeros() {
        assertEquals("15/12/2026", Mascaras.data("15122026"));
        assertEquals("15/12/2026", Mascaras.data("151226"));
        assertEquals("15/12/2026", Mascaras.data("15/12/2026"));
        assertEquals("abc", Mascaras.data("abc"));
        assertEquals("", Mascaras.data(null));
    }

    @Test
    void valorSoComNumerosOsDoisUltimosSaoCentavos() {
        assertEquals("3.075,40", Mascaras.valor("307540"));
        assertEquals("0,05", Mascaras.valor("5"));
        assertEquals("1,00", Mascaras.valor("100"));
        assertEquals("1.234.567,89", Mascaras.valor("123456789"));
        assertEquals("3.075,40", Mascaras.valor("3.075,40"));
        assertEquals("12,5", Mascaras.valor("12,5"));
        assertEquals("", Mascaras.valor(""));
    }

    @Test
    void aoDigitarAsBarrasEOsPontosEntramSozinhos() {
        assertEquals("15/", Mascaras.dataAoDigitar("1", "15"));
        assertEquals("15", Mascaras.dataAoDigitar("15/", "15"));
        assertEquals("15/12/", Mascaras.dataAoDigitar("15/1", "15/12"));
        assertEquals("15/12/26", Mascaras.dataAoDigitar("15/12/2", "15/12/26"));
        assertEquals("15/12/2026", Mascaras.dataAoDigitar("", "15122026"));
        assertEquals("15/12/2026", Mascaras.data("15/12/26"));
        assertEquals("0,05", Mascaras.valorAoDigitar("0,0" + "5"));
        assertEquals("3.075,40", Mascaras.valorAoDigitar("3.075,4" + "0"));
        assertEquals("", Mascaras.valorAoDigitar(","));
    }
}
