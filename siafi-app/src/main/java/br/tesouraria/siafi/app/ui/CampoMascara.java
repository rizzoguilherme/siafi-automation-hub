package br.tesouraria.siafi.app.ui;

import br.tesouraria.siafi.core.texto.Mascaras;
import javafx.scene.control.TextField;

import java.util.function.UnaryOperator;

/**
 * Pontua sozinho o que foi digitado só com números, como o {@link CampoCnpj}: ao sair do campo (ou ao dar Enter) 15122026
 * vira 15/12/2026 e 307540 vira 3.075,40. Quem lê o campo também aceita o texto sem pontuação.
 */
public final class CampoMascara {
    private CampoMascara() {}

    /** Data: as barras entram enquanto digita; ao sair, 26 vira 2026. */
    public static void data(TextField campo) {
        aoVivo(campo, Mascaras::dataAoDigitar);
        aplicar(campo, Mascaras::data);
    }

    /** Valor: vírgula e pontos entram enquanto digita (os dois últimos números são os centavos). */
    public static void valor(TextField campo) {
        aoVivo(campo, (antes, agora) -> Mascaras.valorAoDigitar(agora));
        aplicar(campo, Mascaras::valor);
    }

    public static void aoVivo(TextField campo, java.util.function.BinaryOperator<String> mascara) {
        campo.textProperty().addListener((o, antes, agora) -> {
            if (!campo.isFocused() && !campo.isEditable()) {
                return;
            }
            String novo = mascara.apply(antes, agora);
            if (!novo.equals(agora)) {
                campo.setText(novo);
            }
            campo.positionCaret(campo.getText().length());
        });
    }

    public static void aplicar(TextField campo, UnaryOperator<String> mascara) {
        campo.focusedProperty().addListener((o, antes, agora) -> {
            if (!agora) {
                formatar(campo, mascara);
            }
        });
        campo.setOnAction(e -> formatar(campo, mascara));
    }

    public static void formatar(TextField campo, UnaryOperator<String> mascara) {
        String novo = mascara.apply(campo.getText());
        if (!novo.equals(campo.getText())) {
            campo.setText(novo);
        }
    }
}
