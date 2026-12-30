package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.control.CheckBox;

/** A caixa "Reduzir animações" da tela Configurações: ligada, tudo o que se move passa a acontecer na hora. */
public final class OpcaoMovimento {
    private OpcaoMovimento() {}

    /** A mesma caixa, que também lembra a escolha neste computador. */
    public static CheckBox caixa(Preferencias preferencias) {
        CheckBox caixa = caixa();
        caixa.selectedProperty().addListener((o, antes, agora) -> preferencias.gravarReduzirAnimacoes(agora));
        return caixa;
    }

    public static CheckBox caixa() {
        CheckBox caixa = new CheckBox("Reduzir animações");
        caixa.setSelected(!Movimento.ligado());
        caixa.selectedProperty().addListener((o, antes, agora) -> Movimento.definirLigado(!agora));
        return caixa;
    }
}
