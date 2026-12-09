package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.control.CheckBox;

/** A caixa "Reduzir animações" do cabeçalho: ligada, tudo o que se move passa a acontecer na hora. */
public final class OpcaoMovimento {
    private OpcaoMovimento() {}

    public static CheckBox caixa() {
        CheckBox caixa = new CheckBox("Reduzir animações");
        caixa.setSelected(!Movimento.ligado());
        caixa.selectedProperty().addListener((o, antes, agora) -> Movimento.definirLigado(!agora));
        return caixa;
    }
}
