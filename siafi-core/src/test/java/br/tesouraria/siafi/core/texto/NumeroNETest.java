package br.tesouraria.siafi.core.texto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NumeroNETest {
    @Test
    void aceitaOsTresFormatosENormaliza() {
        assertEquals(new NumeroNE(2026, 333), NumeroNE.interpretar("333", 2026).orElseThrow());
        assertEquals(new NumeroNE(2026, 333), NumeroNE.interpretar("NE333", 2026).orElseThrow());
        assertEquals(new NumeroNE(2026, 333), NumeroNE.interpretar("ne 333", 2026).orElseThrow());
        assertEquals(new NumeroNE(2026, 333), NumeroNE.interpretar("2026NE000333", 2030).orElseThrow());
        assertEquals(new NumeroNE(2025, 12), NumeroNE.interpretar("2025NE000012", 2026).orElseThrow());
    }

    @Test
    void formataComSeisDigitos() {
        assertEquals("2026NE000333", new NumeroNE(2026, 333).formatado());
        assertEquals("2026NE000777", new NumeroNE(2026, 777).formatado());
    }

    @Test
    void recusaOQueNaoEUmaNE() {
        for (String texto : new String[]{"", "  ", "abc", "NE", "0", "NE000000", "2026NE0000333", "2026-333", "2026333333"}) {
            assertTrue(NumeroNE.interpretar(texto, 2026).isEmpty(), "deveria recusar: [" + texto + "]");
        }
        assertTrue(NumeroNE.interpretar(null, 2026).isEmpty());
    }
}
