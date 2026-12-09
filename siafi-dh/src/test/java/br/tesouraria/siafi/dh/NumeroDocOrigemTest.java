package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NumeroDocOrigemTest {
    @Test
    void montaNfNumeroApelido() {
        assertEquals("NF.5070.ACME", NumeroDocOrigem.montar("5070", "ACME", 20));
    }

    @Test
    void maiorQueOLimiteLancaENuncaTrunca() {
        assertThrows(IllegalArgumentException.class, () -> NumeroDocOrigem.montar("5070", "ACME", 11));
    }

    @Test
    void igualAoLimiteEAceito() {
        assertEquals("NF.5070.ACME", NumeroDocOrigem.montar("5070", "ACME", 12));
    }
}
