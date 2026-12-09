package br.tesouraria.siafi.impostos.darf;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Espelha scripts/tests/darf_impostos/test_observacao.py. */
class ObservacaoDarfTest {
    private static Guia guia(String recibo, String pa, LocalDate vencimento) {
        return new Guia("07162628603613291", recibo, pa, vencimento, LocalDate.of(2026, 10, 13), 1701039,
                List.of(new CodigoDarf("6147", 1701039)), List.of("x", "x", "x", "x"), "11222333000181");
    }

    private static Guia guia() {
        return guia("50000538022685", "09/2026", LocalDate.of(2026, 10, 20));
    }

    @Test
    void observacaoDoExemplo() {
        assertEquals("RECOLHIMENTO DARF NUMERADO, DOC N 07162628603613291, DECLARAÇÃO N 50000538022685, "
                + "PERÍODO DE APURAÇÃO 09/2026, VENC 20/10/2026 NO VALOR DE R$ 17.010,39",
                ObservacaoDarf.montar(guia()));
    }

    @Test
    void observacaoAcimaDe468Para() {
        GuiaException e = assertThrows(GuiaException.class,
                () -> ObservacaoDarf.montar(guia("9".repeat(450), "09/2026", LocalDate.of(2026, 10, 20))));
        assertTrue(e.getMessage().contains("468"), e.getMessage());
    }

    @Test
    void periodoPredoc30_09_2026() {
        assertEquals(LocalDate.of(2026, 9, 30), ObservacaoDarf.periodoPredoc(guia()));
    }

    @Test
    void periodoPredocEmJaneiroViraDezembroDoAnoAnterior() {
        Guia g = guia("50000538022685", "12/2026", LocalDate.of(2027, 1, 20));
        assertEquals(LocalDate.of(2026, 12, 31), ObservacaoDarf.periodoPredoc(g));
    }

    @Test
    void periodoQueNaoCoincideComOPaPara() {
        GuiaException e = assertThrows(GuiaException.class,
                () -> ObservacaoDarf.periodoPredoc(guia("50000538022685", "08/2026", LocalDate.of(2026, 10, 20))));
        assertTrue(e.getMessage().contains("período"), e.getMessage());
    }
}
