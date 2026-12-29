package br.tesouraria.siafi.app.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * As telas por onde o usuário passou, como no navegador: as setas do cabeçalho voltam e avançam nele. Abrir uma tela
 * nova depois de voltar descarta o que estava à frente. Só guarda nomes de tela; o que cada tela tem fica nela.
 */
final class Historico {
    enum Tela { MENU, LIQUIDACAO, LANCADAS, IMPOSTOS, CONFIGURACOES }

    private final List<Tela> telas = new ArrayList<>(List.of(Tela.MENU));
    private int atual;

    Tela atual() {
        return telas.get(atual);
    }

    void ir(Tela tela) {
        if (tela == atual()) {
            return;
        }
        telas.subList(atual + 1, telas.size()).clear();
        telas.add(tela);
        atual++;
    }

    boolean podeVoltar() {
        return atual > 0;
    }

    boolean podeAvancar() {
        return atual < telas.size() - 1;
    }

    Tela voltar() {
        if (podeVoltar()) {
            atual--;
        }
        return atual();
    }

    Tela avancar() {
        if (podeAvancar()) {
            atual++;
        }
        return atual();
    }
}
