package br.tesouraria.siafi.app.ui.liquidacao;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;
import br.tesouraria.siafi.core.navegacao.Navegador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ConectarStepTest {
    private static ConectarStep nova() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(ConectarStep::new);
    }

    @Test
    void mensagemInicialExataEAvisoDeAbaUnica() throws Exception {
        ConectarStep etapa = nova();
        String textos = FxTeste.naThread(() -> FxTeste.textos(etapa));
        assertTrue(textos.contains(Navegador.AVISO_ABA_UNICA), textos);
        assertEquals("Clique em \"Abrir Chrome\", faça login com o token e depois em \"Conectar\".",
                FxTeste.naThread(() -> etapa.rotuloMensagem().getText()));
    }

    @Test
    void habilitarFalsoDesabilitaOsDoisBotoes() throws Exception {
        ConectarStep etapa = nova();
        FxTeste.naThread(() -> { etapa.habilitar(false); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.abrirChrome().isDisable() && etapa.conectar().isDisable()));
        FxTeste.naThread(() -> { etapa.habilitar(true); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.abrirChrome().isDisable() || etapa.conectar().isDisable()));
    }

    @Test
    void mensagemOkEmVerdeErroEmVinho() throws Exception {
        ConectarStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mensagem("Conectado.", Tom.OK); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.rotuloMensagem().getStyleClass().contains("estado-ok")));
        FxTeste.naThread(() -> { etapa.mensagem("PAROU: x", Tom.ERRO); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.rotuloMensagem().getStyleClass().contains("estado-parou")));
        assertFalse(FxTeste.naThread(() -> etapa.rotuloMensagem().getStyleClass().contains("estado-ok")));
        FxTeste.naThread(() -> { etapa.mensagem("Aguarde...", Tom.NEUTRO); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.rotuloMensagem().getStyleClass().contains("estado-parou")));
    }
}
