package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.dh.preenchimento.AjustesPrincipal.Ajuste;
import br.tesouraria.siafi.dh.preenchimento.AjustesPrincipal.Esperado;
import br.tesouraria.siafi.dh.preenchimento.AjustesPrincipal.Lido;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AjustesPrincipalTest {
    private static final Esperado CONSUMO = new Esperado(TipoDespesa.CONSUMO, "2026NE000097", "07");

    @Test
    void tudoDeAcordoNaoTemAjuste() {
        Lido lido = new Lido("DSP101", "2026NE000097", "07", "SIM", "1.1.5.6.1.01.00", "2.1.3.1.1.04.00");
        assertEquals(List.of(), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void situacaoDeServicoEmNeDeConsumoDivergeNaSituacaoENaContaA() {
        Lido lido = new Lido("DSP001", "2026NE000097", "07", "SIM", "3.3.2.3.1.99.00", "2.1.3.1.1.04.00");
        assertEquals(List.of(Ajuste.SITUACAO, Ajuste.CONTA_A), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void empenhoESubelementoDaOrigemDivergemDoPedido() {
        Lido lido = new Lido("DSP101", "2026NE000268", "16", "SIM", "1.1.5.6.1.01.00", "2.1.3.1.1.04.00");
        assertEquals(List.of(Ajuste.EMPENHO, Ajuste.SUBELEMENTO), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void zerosAEsquerdaDoSubelementoNaoDivergem() {
        Lido lido = new Lido("DSP101", "2026NE000097", "7", "SIM", "1.1.5.6.1.01.00", "2.1.3.1.1.04.00");
        assertEquals(List.of(), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void contaAPagarDiferenteDiverge() {
        Lido lido = new Lido("DSP101", "2026NE000097", "07", "SIM", "1.1.5.6.1.01.00", "2.1.3.1.1.99.00");
        assertEquals(List.of(Ajuste.CONTA_B), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void liquidadoVazioOuNaoDiverge() {
        Lido vazio = new Lido("DSP101", "2026NE000097", "07", "", "1.1.5.6.1.01.00", "2.1.3.1.1.04.00");
        Lido nao = new Lido("DSP101", "2026NE000097", "07", "NÃO", "1.1.5.6.1.01.00", "2.1.3.1.1.04.00");
        assertEquals(List.of(Ajuste.LIQUIDADO), AjustesPrincipal.divergencias(vazio, CONSUMO));
        assertEquals(List.of(Ajuste.LIQUIDADO), AjustesPrincipal.divergencias(nao, CONSUMO));
        assertEquals("SIM", AjustesPrincipal.esperadoDe(Ajuste.LIQUIDADO, CONSUMO));
    }

    @Test
    void contasComPlaceholderDaMascaraDivergem() {
        Lido lido = new Lido("DSP101", "2026NE000097", "07", "SIM", "1.1.5._.1.__.__", "2.1.3._._.__.00");
        assertEquals(List.of(Ajuste.CONTA_A, Ajuste.CONTA_B), AjustesPrincipal.divergencias(lido, CONSUMO));
    }

    @Test
    void esperadoELidoPorAjuste() {
        Lido lido = new Lido("DSP001", "X", "Y", "SIM", "A", "B");
        assertEquals("DSP101", AjustesPrincipal.esperadoDe(Ajuste.SITUACAO, CONSUMO));
        assertEquals("1.1.5.6.1.01.00", AjustesPrincipal.esperadoDe(Ajuste.CONTA_A, CONSUMO));
        assertEquals("2.1.3.1.1.04.00", AjustesPrincipal.esperadoDe(Ajuste.CONTA_B, CONSUMO));
        assertEquals("DSP001", AjustesPrincipal.lidoDe(Ajuste.SITUACAO, lido));
        assertEquals("B", AjustesPrincipal.lidoDe(Ajuste.CONTA_B, lido));
        assertEquals("Situação", AjustesPrincipal.nome(Ajuste.SITUACAO, TipoDespesa.CONSUMO));
    }
}
