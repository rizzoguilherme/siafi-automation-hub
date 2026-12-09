package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Movimento;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * A pergunta que aparece por cima da janela, com o fundo escurecido (substitui os diálogos do sistema). Uma pergunta
 * por vez, as outras esperam na fila. Esc, ou fechar a janela, responde o botão padrão (sempre o que não faz nada).
 * Só na thread da interface.
 */
public final class AvisoPanel extends StackPane {
    private record Pergunta(String titulo, String corpo, List<String> botoes, int padrao, Consumer<Integer> resposta) {}

    private final Deque<Pergunta> fila = new ArrayDeque<>();
    private final VBox cartao = new VBox(16);
    private final Label titulo = new Label();
    private final Label corpo = new Label();
    private final HBox linhaDeBotoes = new HBox(12);
    private final List<Button> botoes = new ArrayList<>();
    private final ReadOnlyBooleanWrapper aberto = new ReadOnlyBooleanWrapper(false);
    private Pergunta atual;

    private AvisoPanel() {
        getStyleClass().add("painel-aviso");
        setVisible(false);
        setPickOnBounds(true);
        cartao.getStyleClass().add("cartao");
        cartao.setMaxWidth(560);
        cartao.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        titulo.getStyleClass().add("titulo-aviso");
        titulo.setWrapText(true);
        corpo.setWrapText(true);
        linhaDeBotoes.setAlignment(Pos.CENTER_RIGHT);
        // O corpo pode ter dezenas de linhas (uma por NP recusada na busca): rola, e os botões ficam sempre à vista.
        ScrollPane rolagemCorpo = new ScrollPane(corpo);
        rolagemCorpo.setFitToWidth(true);
        rolagemCorpo.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rolagemCorpo.getStyleClass().add("rolagem");
        rolagemCorpo.prefHeightProperty().bind(Bindings.min(corpo.heightProperty().add(4), 300));
        rolagemCorpo.setMinHeight(40);
        cartao.getChildren().addAll(titulo, rolagemCorpo, linhaDeBotoes);
        cartao.setPadding(new Insets(24));
        getChildren().add(cartao);
        setAlignment(Pos.CENTER);
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE && atual != null) {
                responder(atual.padrao());
                e.consume();
            }
        });
    }

    /** Cria o painel por cima de {@code raiz} (último filho, escondido até a primeira pergunta). */
    public static AvisoPanel sobre(StackPane raiz) {
        AvisoPanel painel = new AvisoPanel();
        raiz.getChildren().add(painel);
        return painel;
    }

    public boolean aberto() {
        return atual != null;
    }

    /** Verdadeira enquanto há pergunta na tela: a janela deixa o conteúdo de trás inerte (mouse e teclado). */
    public ReadOnlyBooleanProperty abertoProperty() {
        return aberto.getReadOnlyProperty();
    }

    public List<Button> botoes() {
        return List.copyOf(botoes);
    }

    public void perguntar(String titulo, String corpo, List<String> botoes, int indicePadrao,
                          Consumer<Integer> resposta) {
        fila.add(new Pergunta(titulo, corpo, List.copyOf(botoes), indicePadrao, resposta));
        if (atual == null) {
            mostrarProxima();
        }
    }

    /** Responde a pergunta aberta e todas as da fila com o botão padrão de cada uma. */
    public void fecharComPadrao() {
        while (atual != null) {
            responder(atual.padrao());
        }
    }

    private void mostrarProxima() {
        atual = fila.poll();
        aberto.set(atual != null);
        if (atual == null) {
            setVisible(false);
            return;
        }
        titulo.setText(atual.titulo());
        corpo.setText(atual.corpo());
        botoes.clear();
        linhaDeBotoes.getChildren().clear();
        for (int i = 0; i < atual.botoes().size(); i++) {
            int indice = i;
            Button b = new Button(atual.botoes().get(i));
            b.getStyleClass().add(i == 0 ? "botao-principal" : "botao-secundario");
            b.setOnAction(e -> responder(indice));
            botoes.add(b);
            linhaDeBotoes.getChildren().add(b);
        }
        setVisible(true);
        toFront();
        Movimento.deslizarEAparecer(cartao, () -> {});
        requestFocus();
    }

    private void responder(int indice) {
        Pergunta respondida = atual;
        atual = null;
        try {
            respondida.resposta().accept(indice);
        } finally {
            // Mesmo que a resposta falhe, o painel não pode ficar morto por cima da janela.
            mostrarProxima();
        }
    }
}
