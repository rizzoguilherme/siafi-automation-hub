package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/** Dicas que aparecem ao parar o mouse sobre um campo ou botão: uma ou duas frases, sem repetir o rótulo. */
public final class Dicas {
    private static final Duration ESPERA = Duration.millis(450);
    private static final Duration DURACAO = Duration.seconds(20);

    private Dicas() {}

    public static Tooltip em(Control controle, String texto) {
        Tooltip dica = new Tooltip(texto);
        dica.setWrapText(true);
        dica.setMaxWidth(380);
        dica.setShowDelay(ESPERA);
        dica.setShowDuration(DURACAO);
        controle.setTooltip(dica);
        return dica;
    }
}
