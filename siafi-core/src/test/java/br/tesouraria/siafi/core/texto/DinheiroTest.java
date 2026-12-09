package br.tesouraria.siafi.core.texto;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DinheiroTest {
    @Test
    void leValoresNoFormatoBrasileiro() {
        assertEquals(new BigDecimal("3075.40"), Dinheiro.tentar("3.075,40").orElseThrow());
        assertEquals(new BigDecimal("0.00"), Dinheiro.tentar("0,00").orElseThrow());
        assertEquals(new BigDecimal("868.00"), Dinheiro.tentar(" 868,00 ").orElseThrow());
        assertEquals(new BigDecimal("1234567.89"), Dinheiro.tentar("1.234.567,89").orElseThrow());
        assertEquals(new BigDecimal("-5.00"), Dinheiro.tentar("-5,00").orElseThrow());
    }

    @Test
    void recusaOQueNaoEValorBrasileiro() {
        for (String texto : new String[]{"", "  ", "abc", "3075.40", "3.075,4", "1.2,00", "3.075,400", "R$ 3.075,40"}) {
            assertTrue(Dinheiro.tentar(texto).isEmpty(), "deveria recusar: [" + texto + "]");
        }
        assertTrue(Dinheiro.tentar(null).isEmpty());
    }
}
