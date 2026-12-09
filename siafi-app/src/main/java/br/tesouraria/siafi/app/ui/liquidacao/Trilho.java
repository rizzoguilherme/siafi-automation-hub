package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Mola;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.app.ui.tema.Tokens;
import br.tesouraria.siafi.dh.ui.Etapa;

import java.util.EnumMap;
import java.util.Map;

/**
 * O trilho das quatro etapas: uma linha contínua que se enche com o gradiente petróleo até a etapa atual, e a bolha
 * dourada da etapa ativa que se expande ao avançar. É o único elemento ousado da interface. Quando a ferramenta
 * para, o preenchimento muda de cor numa transição só.
 */
public final class Trilho extends StackPane {
    private static final String[] NOMES = {"Conectar", "Pedido", "Conferir", "Preencher"};
    private static final double BOLHA = 32;
    private static final double TOPO = 4;

    private final Map<Etapa, VBox> passos = new EnumMap<>(Etapa.class);
    private final Map<Etapa, Label> bolhas = new EnumMap<>(Etapa.class);
    private final Region vazio = new Region();
    private final Region preenchido = new Region();
    private final DoubleProperty fracao = new SimpleDoubleProperty(0);
    private Etapa atual = Etapa.CONECTAR;
    private boolean parou;

    public Trilho() {
        getStyleClass().add("trilho");
        vazio.getStyleClass().add("trilho-vazio");
        preenchido.getStyleClass().add("trilho-preenchido");
        vazio.setManaged(false);
        preenchido.setManaged(false);
        HBox linha = new HBox();
        for (Etapa e : Etapa.values()) {
            Label bolha = new Label(String.valueOf(e.ordinal() + 1));
            bolha.getStyleClass().add("bolha");
            bolha.setMinSize(BOLHA, BOLHA);
            bolha.setMaxSize(BOLHA, BOLHA);
            bolha.setAlignment(Pos.CENTER);
            Label nome = new Label(NOMES[e.ordinal()]);
            nome.getStyleClass().add("nome-passo");
            VBox passo = new VBox(6, bolha, nome);
            passo.setAlignment(Pos.TOP_CENTER);
            passo.getStyleClass().add("passo");
            HBox.setHgrow(passo, Priority.ALWAYS);
            passo.setMaxWidth(Double.MAX_VALUE);
            passos.put(e, passo);
            bolhas.put(e, bolha);
            linha.getChildren().add(passo);
        }
        getChildren().addAll(vazio, preenchido, linha);
        setPrefWidth(900);
        setMinHeight(TOPO + BOLHA + 30);
        fracao.addListener((o, antes, agora) -> requestLayout());
        definirClasses();
    }

    public void definir(Etapa etapa, boolean parou) {
        boolean mudouDeEtapa = etapa != atual;
        this.atual = etapa;
        this.parou = parou;
        definirClasses();
        double alvo = etapa.ordinal() / 3.0;
        if (Movimento.ligado() && mudouDeEtapa) {
            Timeline t = new Timeline(new KeyFrame(Tokens.LONGA, new KeyValue(fracao, alvo, Mola.interpolador())));
            Movimento.aoTerminar(t, () -> fracao.set(alvo));
            ScaleTransition expande = new ScaleTransition(Tokens.MEDIA, bolhas.get(etapa));
            expande.setFromX(0.8);
            expande.setFromY(0.8);
            expande.setToX(1);
            expande.setToY(1);
            expande.setInterpolator(Mola.interpolador());
            expande.play();
        } else {
            fracao.set(alvo);
        }
    }

    public Etapa etapaAtual() {
        return atual;
    }

    public boolean parou() {
        return parou;
    }

    public Node passo(Etapa etapa) {
        return passos.get(etapa);
    }

    public Node preenchimentoNo() {
        return preenchido;
    }

    /** Quanto da linha está preenchido, de 0 (Conectar) a 1 (Preencher); a animação passa por valores no meio. */
    public double preenchimento() {
        return fracao.get();
    }

    private void definirClasses() {
        for (Etapa e : Etapa.values()) {
            VBox passo = passos.get(e);
            passo.getStyleClass().removeAll("ativo", "feito");
            if (e == atual) {
                passo.getStyleClass().add("ativo");
            } else if (e.ordinal() < atual.ordinal()) {
                passo.getStyleClass().add("feito");
            }
        }
        preenchido.getStyleClass().remove("estado-parou");
        getStyleClass().remove("parou");
        if (parou) {
            preenchido.getStyleClass().add("estado-parou");
            getStyleClass().add("parou");
        }
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        double largura = getWidth();
        double inicio = largura / 8;
        double fim = largura * 7 / 8;
        double y = TOPO + BOLHA / 2 - 3;
        vazio.resizeRelocate(inicio, y, fim - inicio, 6);
        preenchido.resizeRelocate(inicio, y, (fim - inicio) * fracao.get(), 6);
        // A linha fica atrás das bolhas.
        vazio.toBack();
        preenchido.toBack();
        vazio.toBack();
    }
}
