package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.impostos.ui.EstadoPasso;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Passo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Os passos de um cartão, um por linha: ícone do estado, título e a frase de detalhe. O passo em curso e o que é do
 * usuário ficam em destaque; os feitos do começo recolhem numa linha (um clique abre), sempre com o último à vista.
 * Só desenha: quem muda os passos é o fluxo, no {@code EstadoImpostos}. Sem animação.
 */
public final class PassosPanel extends VBox {
    private final Fase fase;
    private final Supplier<List<Passo>> passos;
    private final List<Label> linhas = new ArrayList<>();
    private boolean feitosAbertos;

    public PassosPanel(Fase fase, Supplier<List<Passo>> passos) {
        super(4);
        this.fase = Objects.requireNonNull(fase);
        this.passos = Objects.requireNonNull(passos);
        getStyleClass().add("painel-passos");
        atualizar();
    }

    public Fase fase() { return fase; }

    /** As linhas desenhadas agora, em ordem (inclui a linha "n passos feitos" quando recolhidos). */
    public List<Label> linhas() { return List.copyOf(linhas); }

    /** Abre ou fecha os passos feitos recolhidos (o clique na linha "n passos feitos"). */
    public void alternarFeitos() { feitosAbertos = !feitosAbertos; }

    /** Redesenha com os passos atuais. Só na thread da interface. */
    public void atualizar() {
        List<Passo> lista = passos.get();
        linhas.clear();
        int feitos = 0;
        while (feitos < lista.size() && lista.get(feitos).estado() == EstadoPasso.OK) feitos++;
        int recolher = feitos - 1; // o último OK fica sempre à vista
        int inicio = 0;
        if (recolher >= 1) {
            Label resumo = new Label("✓ " + recolher + (recolher == 1 ? " passo feito" : " passos feitos")
                    + (feitosAbertos ? " (clique para esconder)" : " (clique para ver)"));
            resumo.getStyleClass().addAll("passo-linha", "passo-ok", "passo-feitos");
            resumo.setOnMouseClicked(e -> {
                alternarFeitos();
                atualizar();
            });
            linhas.add(resumo);
            if (!feitosAbertos) inicio = recolher;
        }
        for (int i = inicio; i < lista.size(); i++) linhas.add(linha(lista.get(i)));
        getChildren().setAll(linhas);
        boolean tem = !lista.isEmpty();
        setVisible(tem);
        setManaged(tem);
    }

    private static Label linha(Passo p) {
        String detalhe = p.detalhe().isBlank() ? "" : " — " + p.detalhe();
        Label l = new Label(icone(p.estado()) + "  " + p.titulo() + detalhe);
        l.setWrapText(true);
        l.getStyleClass().add("passo-linha");
        switch (p.estado()) {
            case OK -> l.getStyleClass().add("passo-ok");
            case EM_CURSO -> l.getStyleClass().add("passo-curso");
            case ESPERANDO_VOCE -> l.getStyleClass().add("passo-voce");
            case ERRO -> l.getStyleClass().add("passo-erro");
            case PENDENTE -> l.getStyleClass().add("passo-pendente");
        }
        return l;
    }

    static String icone(EstadoPasso e) {
        return switch (e) {
            case PENDENTE -> "○";
            case EM_CURSO -> "◔";
            case OK -> "✓";
            case ESPERANDO_VOCE -> "✋";
            case ERRO -> "✗";
        };
    }
}
