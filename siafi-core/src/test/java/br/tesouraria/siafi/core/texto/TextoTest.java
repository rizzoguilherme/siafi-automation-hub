package br.tesouraria.siafi.core.texto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextoTest {
    @Test
    void tiraAcentoPoeMaiusculaEColapsaEspacos() {
        assertEquals("NAO OPTANTE", Texto.normalizar("  não optante \n"));
        assertEquals("AQUISICAO // OPTANTE", Texto.normalizar("aquisição //\r\n   optante"));
    }

    @Test
    void nuloVirouVazio() {
        assertEquals("", Texto.normalizar(null));
        assertEquals("", Texto.normalizar("   "));
    }
}
