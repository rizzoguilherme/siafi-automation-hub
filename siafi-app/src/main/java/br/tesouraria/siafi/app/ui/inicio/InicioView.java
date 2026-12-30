package br.tesouraria.siafi.app.ui.inicio;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.impostos.Unidade;

import java.util.List;
import java.util.function.Consumer;

/**
 * O menu inicial: uma automação por linha, mais "Documentos Lançados" (a lista do que a ferramenta já preencheu) e as
 * pendências. Sem ação ligada, Impostos Retidos aparece como "Em breve".
 */
public final class InicioView extends VBox {
    private static final double MARGEM = 48;
    /** Acima disto (janela maximizada) as linhas não crescem: o "Abrir" ficaria longe demais do nome. */
    private static final double LARGURA_MAXIMA = 900;
    private static final double ALTURA_LINHA = 76;
    private static final double PREENCHIMENTO_LINHA = 16;
    private final Button cartaoLiquidacao = automacao("Liquidação Automática",
            "Preenche a NP no SIAFI a partir da NE e das notas fiscais, Optante ou Não Optante.", "Abrir");
    private final Button cartaoLancadas = automacao("Documentos Lançados",
            "Lista do que já foi preenchido. Aqui você informa o número da NP depois de registrar.", "Abrir");
    private final Button cartaoImposto;
    private final VBox linhasAutomacoes = new VBox();
    private final VBox linhasPendencias = new VBox();
    private final VBox pendencias = new VBox();

    private static final String TITULO_IMPOSTO = "Impostos Retidos";
    private static final String DESCRICAO_IMPOSTO = "Confere a planilha do mês e preenche o EFD-Reinf e a DARF.";

    public InicioView(Runnable aoAbrirLiquidacao) {
        this(aoAbrirLiquidacao, () -> { });
    }

    public InicioView(Runnable aoAbrirLiquidacao, Runnable aoAbrirLancadas) {
        this(aoAbrirLiquidacao, aoAbrirLancadas, null);
    }

    /** {@code aoAbrirImposto} nulo deixa os impostos como "Em breve" (desabilitado). */
    public InicioView(Runnable aoAbrirLiquidacao, Runnable aoAbrirLancadas, Runnable aoAbrirImposto) {
        getStyleClass().add("inicio");
        setPadding(new Insets(32, MARGEM, 32, MARGEM));
        setAlignment(Pos.TOP_CENTER);
        cartaoImposto = automacao(TITULO_IMPOSTO, DESCRICAO_IMPOSTO, aoAbrirImposto == null ? "Em breve" : "Abrir");
        cartaoImposto.setDisable(aoAbrirImposto == null);
        if (aoAbrirImposto != null) {
            cartaoImposto.setOnAction(e -> aoAbrirImposto.run());
        }
        cartaoLiquidacao.setOnAction(e -> aoAbrirLiquidacao.run());
        cartaoLancadas.setOnAction(e -> aoAbrirLancadas.run());
        Label nota = new Label("A ferramenta não clica em Verificar Consistência, Salvar Rascunho nem Registrar. "
                + "Esses cliques são seus.");
        nota.setWrapText(true);
        nota.getStyleClass().add("nota-rodape");
        linhasAutomacoes.getChildren().addAll(cartaoLiquidacao, cartaoLancadas, cartaoImposto);
        mostrarPendencias(false);
        VBox bloco = new VBox(28, secao("Automações", linhasAutomacoes), pendencias, nota);
        bloco.setAlignment(Pos.TOP_LEFT);
        bloco.setMinWidth(0);
        // A largura vem só da janela, nunca do conteúdo: senão as linhas "andam" um pixel por quadro.
        var larguraBloco = Bindings.min(widthProperty().subtract(2 * MARGEM), LARGURA_MAXIMA);
        bloco.prefWidthProperty().bind(larguraBloco);
        bloco.maxWidthProperty().bind(larguraBloco);
        getChildren().add(bloco);
        setPrefWidth(900);
    }

    /** Uma linha clicável por pendência, embaixo das automações. Sem pendência, nada aparece. */
    public void pendencias(Pendencias p, Runnable aoAbrirSemNp, Consumer<Unidade> aoAbrirImposto) {
        linhasPendencias.getChildren().clear();
        if (p.documentosSemNp() > 0) {
            linhasPendencias.getChildren().add(linha(p.documentosSemNp() == 1
                    ? "1 documento sem nota de pagamento informada"
                    : p.documentosSemNp() + " documentos sem nota de pagamento informada", aoAbrirSemNp));
        }
        for (Pendencias.Imposto i : p.impostos()) {
            linhasPendencias.getChildren().add(linha(i.texto(), () -> aoAbrirImposto.accept(i.unidade())));
        }
        mostrarPendencias(!p.vazia());
    }

    private void mostrarPendencias(boolean mostra) {
        pendencias.getChildren().clear();
        if (mostra) {
            pendencias.getChildren().add(secao("Pendências", linhasPendencias));
        }
        pendencias.setVisible(mostra);
        pendencias.setManaged(mostra);
    }

    private static Button linha(String texto, Runnable aoClicar) {
        Button b = new Button(texto);
        b.getStyleClass().addAll("linha-inicio", "linha-pendencia");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setOnAction(e -> aoClicar.run());
        return b;
    }

    /** As linhas de pendência que estão na tela. */
    public List<Button> linhasDePendencia() {
        return linhasPendencias.getChildren().stream().map(Button.class::cast).toList();
    }

    public Button cartaoLiquidacao() {
        return cartaoLiquidacao;
    }

    public Button cartaoLancadas() {
        return cartaoLancadas;
    }

    public Button cartaoImposto() {
        return cartaoImposto;
    }

    /** Um título com a lista de linhas embaixo. */
    private static VBox secao(String titulo, VBox linhas) {
        Label nome = new Label(titulo);
        nome.getStyleClass().add("secao-titulo");
        linhas.getStyleClass().add("lista-inicio");
        return new VBox(8, nome, linhas);
    }

    private static Button automacao(String titulo, String descricao, String acao) {
        Label nome = new Label(titulo);
        nome.getStyleClass().add("nome-automacao");
        Label texto = new Label(descricao);
        texto.getStyleClass().add("descricao-automacao");
        VBox textos = new VBox(4, nome, texto);
        textos.setAlignment(Pos.CENTER_LEFT);
        textos.setMinWidth(0);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Label abrir = new Label(acao);
        abrir.getStyleClass().add("acao-automacao");
        abrir.setMinWidth(Region.USE_PREF_SIZE);
        HBox conteudo = new HBox(24, textos, abrir);
        conteudo.setAlignment(Pos.CENTER_LEFT);
        Button b = new Button(titulo, conteudo);
        // O texto do botão (para leitores de tela e testes) é o nome; quem desenha é o conteúdo.
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setMinWidth(0);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setMinHeight(ALTURA_LINHA);
        conteudo.prefWidthProperty().bind(b.widthProperty().subtract(PREENCHIMENTO_LINHA));
        conteudo.maxWidthProperty().bind(b.widthProperty().subtract(PREENCHIMENTO_LINHA));
        b.getStyleClass().add("linha-inicio");
        return b;
    }
}
