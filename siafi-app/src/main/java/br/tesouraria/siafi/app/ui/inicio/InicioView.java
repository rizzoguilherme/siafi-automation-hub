package br.tesouraria.siafi.app.ui.inicio;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import br.tesouraria.siafi.impostos.Unidade;

import java.util.List;
import java.util.function.Consumer;

/**
 * O menu inicial: uma automação por cartão, mais o cartão "Documentos Lançados" (a lista do que a ferramenta já
 * preencheu) e as pendências embaixo. Sem ação ligada, Impostos Retidos aparece como "Em breve".
 */
public final class InicioView extends VBox {
    private static final double MARGEM = 48;
    private static final double ESPACO_CARTOES = 20;
    /** Acima disto (janela maximizada) o bloco não cresce: fica centralizado, com os cartões num tamanho legível. */
    private static final double LARGURA_MAXIMA = 1040;
    private static final double ALTURA_CARTAO = 224;
    private static final double PREENCHIMENTO_CARTAO = 42;
    /** Ícones de 24 x 24 desenhados em traço, no estilo do monograma. */
    private static final String ICONE_LIQUIDACAO = "M6 2h9l5 5v15H6z M15 2v5h5 M9 14l2.5 2.5L16 12";
    private static final String ICONE_LANCADAS = "M9 6h11 M9 12h11 M9 18h11 M4 6h1 M4 12h1 M4 18h1";
    private static final String ICONE_IMPOSTO =
            "M5 2h14v20l-2.5-1.5L14 22l-2-1.5L10 22l-2.5-1.5L5 22z M9 15l6-6 M9 9h.5 M14.5 15h.5";

    private static final String TITULO_IMPOSTO = "Impostos Retidos";
    private static final String DESCRICAO_IMPOSTO = "Confere a planilha do mês e preenche o EFD-Reinf e a DARF.";

    private final Button cartaoLiquidacao;
    private final Button cartaoLancadas;
    private final Button cartaoImposto;
    private final VBox linhasPendencias = new VBox();
    private final VBox pendencias = new VBox();

    private enum Estilo { ATIVO, NEUTRO, INATIVO }

    public InicioView(Runnable aoAbrirLiquidacao) {
        this(aoAbrirLiquidacao, () -> { });
    }

    public InicioView(Runnable aoAbrirLiquidacao, Runnable aoAbrirLancadas) {
        this(aoAbrirLiquidacao, aoAbrirLancadas, null);
    }

    /** {@code aoAbrirImposto} nulo deixa o cartão de impostos como "Em breve" (desabilitado). */
    public InicioView(Runnable aoAbrirLiquidacao, Runnable aoAbrirLancadas, Runnable aoAbrirImposto) {
        getStyleClass().add("inicio");
        setPadding(new Insets(36, MARGEM, 32, MARGEM));
        setAlignment(Pos.TOP_CENTER);
        // A largura dos cartões vem só da janela (nunca do conteúdo): senão o conteúdo realimenta a largura do botão
        // e os cartões "andam" um pixel por quadro.
        DoubleBinding larguraBloco = Bindings.min(widthProperty().subtract(2 * MARGEM), LARGURA_MAXIMA);
        DoubleBinding larguraCartao = larguraBloco.subtract(2 * ESPACO_CARTOES).divide(3);
        DoubleBinding larguraConteudo = larguraCartao.subtract(PREENCHIMENTO_CARTAO);

        cartaoLiquidacao = cartao("Liquidação Automática",
                "Preenche a NP no SIAFI a partir da NE e das notas fiscais, Optante ou Não Optante.",
                ICONE_LIQUIDACAO, "Abrir", Estilo.ATIVO, larguraConteudo);
        cartaoLancadas = cartao("Documentos Lançados",
                "Lista o que já foi preenchido. Aqui você informa o número da NP depois de registrar.",
                ICONE_LANCADAS, "Abrir", Estilo.NEUTRO, larguraConteudo);
        cartaoImposto = aoAbrirImposto == null
                ? cartao(TITULO_IMPOSTO, DESCRICAO_IMPOSTO, ICONE_IMPOSTO, "Em breve", Estilo.INATIVO, larguraConteudo)
                : cartao(TITULO_IMPOSTO, DESCRICAO_IMPOSTO, ICONE_IMPOSTO, "Abrir", Estilo.ATIVO, larguraConteudo);
        cartaoImposto.setDisable(aoAbrirImposto == null);
        if (aoAbrirImposto != null) {
            cartaoImposto.setOnAction(e -> aoAbrirImposto.run());
        }
        cartaoLiquidacao.setOnAction(e -> aoAbrirLiquidacao.run());
        cartaoLancadas.setOnAction(e -> aoAbrirLancadas.run());

        for (Button c : new Button[] {cartaoLiquidacao, cartaoLancadas, cartaoImposto}) {
            c.prefWidthProperty().bind(larguraCartao);
            // Mínimo fixo: amarrado à largura atual, ele travaria a janela no maior tamanho já visto.
            c.setMinWidth(0);
            c.maxWidthProperty().bind(larguraCartao);
        }

        Label titulo = new Label("Automações");
        titulo.getStyleClass().add("titulo-tela");
        HBox cartoes = new HBox(ESPACO_CARTOES, cartaoLiquidacao, cartaoLancadas, cartaoImposto);
        VBox secaoCartoes = new VBox(16, titulo, cartoes);

        Label nota = new Label("A ferramenta não clica em Verificar Consistência, Salvar Rascunho nem Registrar. "
                + "Esses cliques são seus.");
        nota.setWrapText(true);
        nota.getStyleClass().add("nota-rodape");

        mostrarPendencias(false);
        VBox bloco = new VBox(28, secaoCartoes, pendencias, nota);
        bloco.setAlignment(Pos.TOP_LEFT);
        bloco.setMinWidth(0);
        bloco.prefWidthProperty().bind(larguraBloco);
        bloco.maxWidthProperty().bind(larguraBloco);
        getChildren().add(bloco);
        setPrefWidth(900);
    }

    /** Uma linha clicável por pendência, embaixo dos cartões. Sem pendência, nada aparece. */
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

    private static Button cartao(String titulo, String descricao, String desenho, String acao, Estilo estilo,
            DoubleBinding larguraConteudo) {
        SVGPath icone = new SVGPath();
        icone.setContent(desenho);
        icone.getStyleClass().add("icone-cartao");
        icone.setScaleX(1.4);
        icone.setScaleY(1.4);
        // Caixa de altura fixa: ícones de alturas diferentes não desalinham o título entre os cartões.
        StackPane caixaIcone = new StackPane(new Group(icone));
        caixaIcone.setAlignment(Pos.CENTER_LEFT);
        caixaIcone.setMinHeight(34);
        caixaIcone.setPrefHeight(34);
        caixaIcone.setMaxHeight(34);

        Label nome = new Label(titulo);
        nome.getStyleClass().add("titulo-cartao");
        nome.setWrapText(true);
        // Sem isto, ao quebrar linha em janelas mais estreitas o título encolhe para uma linha com "...".
        nome.setMinHeight(Region.USE_PREF_SIZE);

        Label texto = new Label(descricao);
        texto.setWrapText(true);
        texto.getStyleClass().add("descricao-cartao");
        texto.setMinHeight(Region.USE_PREF_SIZE);

        Label etiqueta = new Label(acao);
        etiqueta.getStyleClass().add(switch (estilo) {
            case ATIVO -> "selo-abrir";
            case NEUTRO -> "selo-neutro";
            case INATIVO -> "selo-em-breve";
        });

        Region espaco = new Region();
        VBox.setVgrow(espaco, Priority.ALWAYS);

        VBox conteudo = new VBox(10, caixaIcone, nome, texto, espaco, etiqueta);
        conteudo.setAlignment(Pos.TOP_LEFT);
        conteudo.setPrefHeight(ALTURA_CARTAO - PREENCHIMENTO_CARTAO);
        conteudo.prefWidthProperty().bind(larguraConteudo);
        conteudo.maxWidthProperty().bind(larguraConteudo);

        Button b = new Button(titulo, conteudo);
        // O texto do botão (para leitores de tela e testes) é o nome; quem desenha é o conteúdo.
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setAlignment(Pos.TOP_LEFT);
        // Altura fixa: os três cartões ficam sempre do mesmo tamanho.
        b.setMinHeight(ALTURA_CARTAO);
        b.setPrefHeight(ALTURA_CARTAO);
        b.setMaxHeight(ALTURA_CARTAO);
        b.getStyleClass().addAll("cartao-menu", switch (estilo) {
            case ATIVO -> "cartao-menu-ativo";
            case NEUTRO -> "cartao-menu-neutro";
            case INATIVO -> "cartao-menu-inativo";
        });
        return b;
    }
}
