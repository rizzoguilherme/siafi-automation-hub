package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TipoDespesaRuleTest {
    @Test
    void elementoSaiDosDoisUltimosDigitosEmQualquerFormato() {
        assertEquals(Optional.of("30"), TipoDespesaRule.elementoDaNatureza("3.3.90.30"));
        assertEquals(Optional.of("52"), TipoDespesaRule.elementoDaNatureza("449052"));
        assertEquals(Optional.of("30"), TipoDespesaRule.elementoDaNatureza("33.90.30"));
        assertEquals(Optional.of("39"), TipoDespesaRule.elementoDaNatureza(" 3.3.90.39 - OUTROS SERVICOS "));
    }

    @Test
    void naturezaIlegivelDevolveVazioSemAdivinhar() {
        assertEquals(Optional.empty(), TipoDespesaRule.elementoDaNatureza(null));
        assertEquals(Optional.empty(), TipoDespesaRule.elementoDaNatureza(""));
        assertEquals(Optional.empty(), TipoDespesaRule.elementoDaNatureza("3390"));
        assertEquals(Optional.empty(), TipoDespesaRule.elementoDaNatureza("3390301"));
    }

    @Test
    void tabelaDeTipos() {
        assertEquals(Optional.of(TipoDespesa.CONSUMO), TipoDespesaRule.porElemento("30"));
        assertEquals(Optional.of(TipoDespesa.PERMANENTE), TipoDespesaRule.porElemento("52"));
        for (String servico : new String[]{"35", "39", "40"}) {
            assertEquals(Optional.of(TipoDespesa.SERVICO), TipoDespesaRule.porElemento(servico), servico);
        }
    }

    @Test
    void elementosRecusadosNaV1NaoTemTipo() {
        for (String recusado : new String[]{"33", "36", "37", "38", "99"}) {
            assertEquals(Optional.empty(), TipoDespesaRule.porElemento(recusado), recusado);
        }
        assertEquals(Optional.empty(), TipoDespesaRule.daNatureza("3.3.90.36"));
    }

    @Test
    void situacaoEContasDeCadaTipo() {
        assertEquals("DSP101", TipoDespesa.CONSUMO.situacao());
        assertEquals("1.1.5.6.1.01.00", TipoDespesa.CONSUMO.contaA());
        assertEquals("Conta de Estoque", TipoDespesa.CONSUMO.rotuloContaA());
        assertEquals("DSP201", TipoDespesa.PERMANENTE.situacao());
        assertEquals("1.2.3.1.1.08.01", TipoDespesa.PERMANENTE.contaA());
        assertEquals("DSP001", TipoDespesa.SERVICO.situacao());
        assertEquals("3.3.2.3.1.99.00", TipoDespesa.SERVICO.contaA());
        assertEquals("Conta de Variação Patrimonial Diminutiva", TipoDespesa.SERVICO.rotuloContaA());
        assertEquals("2.1.3.1.1.04.00", TipoDespesa.CONTA_A_PAGAR);
    }
}
