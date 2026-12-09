package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ApelidoTest {
    @Test
    void sugereSemAcentoSemSufixoEComTraco() {
        assertEquals("ACAO-COMERCIO", Apelido.sugerir("Ação Comércio LTDA"));
        assertEquals("FOO", Apelido.sugerir("Foo S/A"));
        assertEquals("BAZ", Apelido.sugerir("Baz S.A."));
        assertEquals("BAR", Apelido.sugerir("Bar EPP ME"));
        assertEquals("COMERCIO-ACME", Apelido.sugerir("Comércio  Acme Ltda - ME"));
        assertEquals("DINO-TRANSP", Apelido.sugerir("Dino Transp"));
    }

    private static NotaFiscal nf(String numero) {
        return new NotaFiscal(numero, LocalDate.of(2026, 10, 1), new BigDecimal("1.00"));
    }

    @Test
    void tamanhoMaximoDescontaNfEPontos() {
        assertEquals(9, Apelido.tamanhoMaximo(17, List.of(nf("5070"))));
        assertEquals(7, Apelido.tamanhoMaximo(17, List.of(nf("118877"))));
        assertEquals(7, Apelido.tamanhoMaximo(17, List.of(nf("5070"), nf("118877"))));
        assertEquals(0, Apelido.tamanhoMaximo(5, List.of(nf("5070"))));
    }

    @Test
    void sugereCabendoNoTamanhoMaximo() {
        assertEquals("DINO", Apelido.sugerir("Dino Transp", 9));
        assertEquals("DINO-TRANSP", Apelido.sugerir("Dino Transp", 11));
        String gaz = Apelido.sugerir("P.S.T. Gaz Comercio e Transportes Ltda", 7);
        assertTrue(gaz.length() <= 7 && gaz.matches("[A-Z0-9]+(-[A-Z0-9]+)*"), gaz);
        assertEquals("ABCDE", Apelido.sugerir("Abcdefgh Ltda", 5));
        assertEquals("AB", Apelido.sugerir("Ab-cdef", 3));
        assertEquals("", Apelido.sugerir("Dino Transp", 0));
    }

    @Test
    void nuncaTemEspaco() {
        assertFalse(Apelido.sugerir("  Uma  Empresa   Qualquer ME ").contains(" "));
    }
}
