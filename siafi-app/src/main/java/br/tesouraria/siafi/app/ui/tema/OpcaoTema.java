package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.control.Button;

/** O botão "Modo escuro" / "Modo claro" da tela Configurações: troca o tema da janela na hora e lembra a escolha. */
public final class OpcaoTema {
    private OpcaoTema() {}

    public static Button botao(Preferencias preferencia) {
        Button botao = new Button();
        botao.getStyleClass().add("botao-secundario");
        Dicas.em(botao, "Troca as cores da janela. A escolha fica guardada neste computador.");
        // O rótulo segue a classe da raiz, venha a troca deste botão ou da preferência lida ao abrir a janela.
        javafx.collections.ListChangeListener<String> aoMudar = m -> rotular(botao);
        botao.sceneProperty().addListener((o, antes, cena) -> {
            if (antes != null && antes.getRoot() != null) {
                antes.getRoot().getStyleClass().removeListener(aoMudar);
            }
            if (cena != null && cena.getRoot() != null) {
                cena.getRoot().getStyleClass().addListener(aoMudar);
            }
            rotular(botao);
        });
        botao.setOnAction(e -> {
            boolean escuro = !Tema.escuro(botao.getScene());
            Tema.definirEscuro(botao.getScene(), escuro);
            preferencia.gravar(escuro);
        });
        rotular(botao);
        return botao;
    }

    private static void rotular(Button botao) {
        botao.setText(Tema.escuro(botao.getScene()) ? "Modo claro" : "Modo escuro");
    }
}
