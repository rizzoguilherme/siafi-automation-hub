package br.tesouraria.siafi.app.terminal;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreenchimentoManualTest {
    @Test
    void leOsArgumentosNoFormatoDoTerminal() {
        EntradaDh e = PreenchimentoManual.lerArgumentos(new String[] {"333", "-", "11222333000181", "ACME", "17", "-",
                "07/10/2026", "5070:01/10/2026:3075.40", "5071:02/10/2026:10.00"});
        assertEquals("333", e.ne());
        assertTrue(e.porCnpj());
        assertEquals(null, e.vencimento());
        assertEquals(LocalDate.of(2026, 10, 7), e.ateste());
        assertEquals(2, e.nfs().size());
        assertEquals(new BigDecimal("3075.40"), e.nfs().get(0).valor());
    }

    @Test
    void vencimentoInformadoEDhDeOrigemInformada() {
        EntradaDh e = PreenchimentoManual.lerArgumentos(new String[] {"333", "2026NP000555", "11222333000181", "ACME",
                "17", "14/10/2026", "07/10/2026", "5070:01/10/2026:100.00"});
        assertEquals(LocalDate.of(2026, 10, 14), e.vencimento());
        assertEquals("2026NP000555", e.dhOrigem());
    }

    @Test
    void argumentoForaDoFormatoViraMensagem() {
        assertThrows(IllegalArgumentException.class, () -> PreenchimentoManual.lerArgumentos(new String[] {"333", "-",
                "11222333000181", "ACME", "17", "-", "2026-10-07", "5070:01/10/2026:100.00"}));
        assertThrows(IllegalArgumentException.class, () -> PreenchimentoManual.lerArgumentos(new String[] {"333", "-",
                "11222333000181", "ACME", "17", "-", "07/10/2026", "5070-01/10/2026-100.00"}));
    }
}
