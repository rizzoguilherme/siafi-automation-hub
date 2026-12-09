package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AvisoPanelTest {
    private record Montagem(StackPane raiz, AvisoPanel painel) {}

    private static Montagem montar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(() -> {
            StackPane raiz = new StackPane(new Button("atras"));
            raiz.setPrefSize(600, 400);
            new Scene(raiz);
            return new Montagem(raiz, AvisoPanel.sobre(raiz));
        });
    }

    @Test
    void escRespondeIndicePadrao() throws Exception {
        Montagem m = montar();
        AtomicInteger resposta = new AtomicInteger(-1);
        FxTeste.naThread(() -> {
            m.painel().perguntar("Titulo", "Corpo", List.of("Usar", "Cancelar"), 1, resposta::set);
            Event.fireEvent(m.painel(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            return null;
        });
        assertEquals(1, resposta.get());
        assertFalse(FxTeste.naThread(m.painel()::aberto));
    }

    @Test
    void botaoRespondeOSeuIndice() throws Exception {
        Montagem m = montar();
        AtomicInteger resposta = new AtomicInteger(-1);
        FxTeste.naThread(() -> {
            m.painel().perguntar("Titulo", "Corpo", List.of("Usar", "Tentar a próxima NP", "Cancelar"), 2, resposta::set);
            m.painel().botoes().get(1).fire();
            return null;
        });
        assertEquals(1, resposta.get());
    }

    @Test
    void fundoEscurecidoBloqueiaOCliqueNoQueEstaAtras() throws Exception {
        Montagem m = montar();
        FxTeste.naThread(() -> {
            m.painel().perguntar("Titulo", "Corpo", List.of("OK"), 0, i -> {});
            return null;
        });
        assertTrue(FxTeste.naThread(() -> m.painel().isVisible() && !m.painel().isMouseTransparent()
                && m.painel().isPickOnBounds()));
        assertEquals(FxTeste.naThread(() -> m.raiz().getChildren().size()) - 1,
                FxTeste.naThread(() -> m.raiz().getChildren().indexOf(m.painel())), "o painel fica por cima");
    }

    @Test
    void fecharComPadraoRespondeAtualEFila() throws Exception {
        Montagem m = montar();
        List<Integer> respostas = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTeste.naThread(() -> {
            m.painel().perguntar("A", "a", List.of("Sim", "Não"), 1, respostas::add);
            m.painel().perguntar("B", "b", List.of("Sim", "Não"), 1, respostas::add);
            m.painel().fecharComPadrao();
            return null;
        });
        assertEquals(List.of(1, 1), respostas);
        assertFalse(FxTeste.naThread(m.painel()::aberto));
    }

    @Test
    void capturaDoPainelDeOrigem() throws Exception {
        Montagem m = montar();
        br.tesouraria.siafi.app.ui.tema.Movimento.definirLigado(false);
        FxTeste.naThread(() -> {
            m.painel().perguntar("Origem do Copiar de",
                    "Origem encontrada: 2026NP000555\nNP de outro credor: o favorecido virá dele.",
                    List.of("Usar", "Tentar a próxima NP", "Cancelar"), 2, i -> {});
            return null;
        });
        Path png = Path.of("target", "visual", "aviso-origem.png");
        try {
            FxTeste.capturar(m.raiz(), png);
        } finally {
            br.tesouraria.siafi.app.ui.tema.Movimento.definirLigado(true);
        }
        assertTrue(Files.size(png) > 0);
    }

    @Test
    void respostaQueLancaNaoDeixaOPainelMorto() throws Exception {
        Montagem m = montar();
        List<Integer> segunda = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTeste.naThread(() -> {
            m.painel().perguntar("A", "a", List.of("OK", "Cancelar"), 1, i -> { throw new IllegalStateException("estado velho"); });
            m.painel().perguntar("B", "b", List.of("OK", "Cancelar"), 1, segunda::add);
            try {
                m.painel().botoes().get(0).fire();
            } catch (IllegalStateException esperado) {
                // o erro da resposta aparece, mas o painel segue vivo
            }
            return null;
        });
        assertTrue(FxTeste.naThread(m.painel()::aberto), "a segunda pergunta deve ter aparecido");
        FxTeste.naThread(() -> { m.painel().botoes().get(1).fire(); return null; });
        assertEquals(List.of(1), segunda);
        assertFalse(FxTeste.naThread(m.painel()::aberto));
    }

    @Test
    void perguntaLongaMantemOsBotoesNaTela() throws Exception {
        assumeTrue(FxTeste.disponivel());
        br.tesouraria.siafi.app.ui.tema.Movimento.definirLigado(false);
        try {
            StringBuilder corpo = new StringBuilder("Origem encontrada: 2026NP000555");
            for (int i = 0; i < 200; i++) corpo.append("\nNP 2026NP").append(100000 + i).append(" recusada: não é Optante");
            Montagem m = FxTeste.naThread(() -> {
                StackPane raiz = new StackPane();
                javafx.stage.Stage palco = new javafx.stage.Stage();
                palco.setScene(new Scene(raiz, 960, 640));
                palco.show();
                return new Montagem(raiz, AvisoPanel.sobre(raiz));
            });
            FxTeste.naThread(() -> {
                m.painel().perguntar("Origem do Copiar de", corpo.toString(),
                        List.of("Usar", "Tentar a próxima NP", "Cancelar"), 2, i -> {});
                return null;
            });
            FxTeste.naThread(() -> { m.raiz().applyCss(); m.raiz().layout(); return null; });
            double fundoDosBotoes = FxTeste.naThread(() -> m.painel().botoes().get(0)
                    .localToScene(m.painel().botoes().get(0).getBoundsInLocal()).getMaxY());
            assertTrue(fundoDosBotoes <= 640, "os botões devem caber na janela: " + fundoDosBotoes);
        } finally {
            br.tesouraria.siafi.app.ui.tema.Movimento.definirLigado(true);
        }
    }
}
