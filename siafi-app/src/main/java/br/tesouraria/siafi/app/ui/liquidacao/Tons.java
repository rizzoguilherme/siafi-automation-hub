package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.control.Label;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;

/** Aplica o tom de uma mensagem (neutro, sucesso, parada) às classes de estilo do rótulo. */
final class Tons {
    private Tons() {}

    static void aplicar(Label rotulo, Tom tom) {
        rotulo.getStyleClass().removeAll("estado-ok", "estado-parou");
        if (tom == Tom.OK) {
            rotulo.getStyleClass().add("estado-ok");
        } else if (tom == Tom.ERRO) {
            rotulo.getStyleClass().add("estado-parou");
        }
    }
}
