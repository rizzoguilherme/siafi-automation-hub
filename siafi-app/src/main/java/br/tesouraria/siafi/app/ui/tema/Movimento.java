package br.tesouraria.siafi.app.ui.tema;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;

import java.util.Map;
import java.util.Properties;

/**
 * Animações da interface. Só acompanham uma mudança que já aconteceu: nada depende de uma animação terminar, e com
 * o movimento desligado tudo acontece na hora (SIAFI_SEM_ANIMACAO=1, -Dsiafi.semAnimacao=true ou a opção da janela).
 */
public final class Movimento {
    private static volatile boolean ligado = !leDesligado(System.getenv(), System.getProperties());

    private Movimento() {}

    static boolean leDesligado(Map<String, String> ambiente, Properties propriedades) {
        String variavel = ambiente.get("SIAFI_SEM_ANIMACAO");
        String propriedade = propriedades.getProperty("siafi.semAnimacao");
        return "1".equals(variavel) || "true".equalsIgnoreCase(variavel) || "true".equalsIgnoreCase(propriedade);
    }

    public static boolean ligado() {
        return ligado;
    }

    public static void definirLigado(boolean sim) {
        ligado = sim;
    }

    /** Toca a animação e chama {@code depois} quando ela acaba; desligado, só chama {@code depois}, na hora. */
    public static void aoTerminar(Animation animacao, Runnable depois) {
        if (!ligado) {
            depois.run();
            return;
        }
        animacao.setOnFinished(e -> depois.run());
        animacao.play();
    }

    /** O conteúdo novo desliza 24 px de baixo e aparece. */
    public static void deslizarEAparecer(Node no, Runnable depois) {
        if (!ligado) {
            no.setOpacity(1);
            no.setTranslateY(0);
            depois.run();
            return;
        }
        no.setOpacity(0);
        no.setTranslateY(24);
        TranslateTransition desliza = new TranslateTransition(Tokens.LONGA, no);
        desliza.setToY(0);
        desliza.setInterpolator(Mola.interpolador());
        FadeTransition aparece = new FadeTransition(Tokens.LONGA, no);
        aparece.setToValue(1);
        aoTerminar(new ParallelTransition(desliza, aparece), depois);
    }

    /** Um "pop" curto quando uma tela do incdh conclui. */
    public static void pop(Node no) {
        if (!ligado) {
            return;
        }
        no.setScaleX(0.85);
        no.setScaleY(0.85);
        ScaleTransition escala = new ScaleTransition(Tokens.MEDIA, no);
        escala.setToX(1);
        escala.setToY(1);
        escala.setInterpolator(Mola.interpolador());
        escala.play();
    }
}
