package br.tesouraria.siafi.app.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoricoTest {
    @Test
    void comecaNoMenuSemSetas() {
        Historico h = new Historico();
        assertEquals(Historico.Tela.MENU, h.atual());
        assertFalse(h.podeVoltar());
        assertFalse(h.podeAvancar());
    }

    @Test
    void voltaEAvancaComoNoNavegador() {
        Historico h = new Historico();
        h.ir(Historico.Tela.LIQUIDACAO);
        assertEquals(Historico.Tela.MENU, h.voltar());
        assertTrue(h.podeAvancar());
        assertEquals(Historico.Tela.LIQUIDACAO, h.avancar());
        assertFalse(h.podeAvancar());
    }

    @Test
    void abrirOutraTelaDepoisDeVoltarDescartaOQueEstavaAFrente() {
        Historico h = new Historico();
        h.ir(Historico.Tela.LIQUIDACAO);
        h.voltar();
        h.ir(Historico.Tela.IMPOSTOS);
        assertFalse(h.podeAvancar());
        assertEquals(Historico.Tela.MENU, h.voltar());
    }

    @Test
    void abrirATelaAtualNaoRepete() {
        Historico h = new Historico();
        h.ir(Historico.Tela.LANCADAS);
        h.ir(Historico.Tela.LANCADAS);
        assertEquals(Historico.Tela.MENU, h.voltar());
        assertFalse(h.podeVoltar());
    }
}
