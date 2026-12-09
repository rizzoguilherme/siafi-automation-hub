package br.tesouraria.siafi.dh.deducao;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObservacaoDeducaoTest {

    private static String nf(String numero, String valor) {
        return numero;
    }

    @Test
    void umaNf() {
        TributosDeducao tributos = TributosDeducao.de("2,2", new BigDecimal("240.00"));
        assertEquals("DARF NF 4730: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40",
                ObservacaoDeducao.montar(List.of(nf("4730", "240.00")), tributos));
    }

    @Test
    void variasNfsSeparadasPorEspaco() {
        TributosDeducao tributos = TributosDeducao.de("2,2", new BigDecimal("240.00"));
        String texto = ObservacaoDeducao.montar(
                List.of(nf("4730", "100.00"), nf("4731", "140.00")), tributos);
        assertTrue(texto.startsWith("DARF NF 4730 4731: "), texto);
    }

    @Test
    void quatroTributos() {
        TributosDeducao tributos = TributosDeducao.de("9,45", new BigDecimal("1000.00"));
        assertEquals("DARF NF 4730: IR (4,8/100) R$ 48,00 - CSLL (1/100) R$ 10,00"
                        + " - COFINS (3/100) R$ 30,00 - PIS/PASEP (0,65/100) R$ 6,50",
                ObservacaoDeducao.montar(List.of(nf("4730", "1000.00")), tributos));
    }

    @Test
    void valorComMilharUsaSeparadorBrasileiro() {
        TributosDeducao tributos = TributosDeducao.de("2,2", new BigDecimal("10000.00"));
        assertEquals("DARF NF 4730: IR (1,2/100) R$ 120,00 - CSLL (1/100) R$ 100,00",
                ObservacaoDeducao.montar(List.of(nf("4730", "10000.00")), tributos));
    }

    @Test
    void acimaDoLimiteRecusa() {
        assertEquals(234, ObservacaoDeducao.LIMITE);
        List<String> nfs = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            nfs.add(nf(String.valueOf(10000 + i), "1.00"));
        }
        TributosDeducao tributos = TributosDeducao.de("2,2", new BigDecimal("1.00"));
        assertThrows(IllegalArgumentException.class, () -> ObservacaoDeducao.montar(nfs, tributos));
    }

    @Test
    void semNfRecusa() {
        TributosDeducao tributos = TributosDeducao.de("2,2", new BigDecimal("1.00"));
        assertThrows(IllegalArgumentException.class, () -> ObservacaoDeducao.montar(List.of(), tributos));
    }
}
