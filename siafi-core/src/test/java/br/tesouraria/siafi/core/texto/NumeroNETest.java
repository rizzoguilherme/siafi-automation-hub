package br.tesouraria.siafi.core.texto;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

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

    @Test
    void noComecoDoAnoAvisaQueANeSemAnoValeParaOAnoNovo() {
        LocalDate janeiro = LocalDate.of(2027, 1, 4);
        String esperado = "Vai valer a 2027NE000333. Se a nota é do ano passado, digite 2026NE000333.";
        assertEquals(esperado, NumeroNE.avisoDeInicioDeAno("333", janeiro).orElseThrow());
        assertEquals(esperado, NumeroNE.avisoDeInicioDeAno("ne 333", LocalDate.of(2027, 3, 31)).orElseThrow());
    }

    @Test
    void naoAvisaComAnoDigitadoTextoInvalidoOuForaDoComecoDoAno() {
        LocalDate janeiro = LocalDate.of(2027, 1, 4);
        for (String texto : new String[]{"2026NE000333", "2027ne333", "2026 NE 333", "", "abc", "0"}) {
            assertTrue(NumeroNE.avisoDeInicioDeAno(texto, janeiro).isEmpty(), "não deveria avisar: [" + texto + "]");
        }
        assertTrue(NumeroNE.avisoDeInicioDeAno(null, janeiro).isEmpty());
        assertTrue(NumeroNE.avisoDeInicioDeAno("333", LocalDate.of(2027, 4, 1)).isEmpty());
        assertTrue(NumeroNE.avisoDeInicioDeAno("333", LocalDate.of(2026, 12, 29)).isEmpty());
    }
}
