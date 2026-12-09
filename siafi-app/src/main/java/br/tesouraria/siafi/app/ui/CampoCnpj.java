package br.tesouraria.siafi.app.ui;

import javafx.scene.control.TextField;

/**
 * Põe pontos, barra e traço no CPF ou CNPJ quando o campo tem 11 ou 14 números: ao sair do campo e quando ele é preenchido sem o
 * usuário estar nele (CNPJ lembrado da NE, dados da unidade). Quem lê o campo continua tirando a pontuação.
 */
public final class CampoCnpj {
    private CampoCnpj() {}

    public static void formatarSozinho(TextField campo) {
        campo.focusedProperty().addListener((o, antes, agora) -> {
            if (!agora) {
                formatarCampo(campo);
            }
        });
        campo.textProperty().addListener((o, antes, agora) -> {
            if (!campo.isFocused()) {
                formatarCampo(campo);
            }
        });
    }

    /** 11 números viram 000.000.000-00 (CPF), 14 viram 00.000.000/0000-00 (CNPJ); qualquer outra coisa fica como está. */
    public static String formatar(String texto) {
        if (texto == null) {
            return "";
        }
        String d = texto.replaceAll("\\D", "");
        if (d.length() == 11) {
            return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9);
        }
        if (d.length() != 14) {
            return texto;
        }
        return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12)
                + "-" + d.substring(12);
    }

    private static void formatarCampo(TextField campo) {
        String formatado = formatar(campo.getText());
        if (!formatado.equals(campo.getText())) {
            campo.setText(formatado);
        }
    }
}
