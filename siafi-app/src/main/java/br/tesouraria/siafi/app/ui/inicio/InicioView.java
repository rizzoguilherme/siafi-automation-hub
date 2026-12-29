package br.tesouraria.siafi.app.ui.inicio;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.beans.binding.Bindings;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import br.tesouraria.siafi.impostos.Unidade;

import java.util.List;
import java.util.function.Consumer;

/**
 * O menu inicial: uma automação por cartão, mais o cartão "DHs lançadas" (a lista do que a ferramenta já preencheu).
 * Impostos Retidos abre a tela dos 4 cartões; sem ação ligada, aparece como "em breve".
 */
public final class InicioView extends VBox {
    private static final double MARGEM = 48;
    private static final double ESPACO_CARTOES = 24;
    /** Acima disto (janela maximizada) o bloco não cresce: fica centralizado, com os cartões num tamanho legível. */
    private static final double LARGURA_MAXIMA = 1100;
    private static final double ALTURA_CARTAO = 200;
    /** Ícones de 24 x 24 desenhados em traço, no estilo do monograma. */
    private static final String ICONE_LIQUIDACAO = "M6 2h9l5 5v15H6z M15 2v5h5 M9 14l2.5 2.5L16 12";
    private static final String ICONE_LANCADAS = "M9 6h11 M9 12h11 M9 18h11 M4 6h1 M4 12h1 M4 18h1";
    private static final String ICONE_IMPOSTO =
            "M5 2h14v20l-2.5-1.5L14 22l-2-1.5L10 22l-2.5-1.5L5 22z M9 15l6-6 M9 9h.5 M14.5 15h.5";
    private final Button cartaoLiquidacao = cartao("Liquidação Automática",
            "Preenche a nota de pagamento Optante até o Pré-Doc.", ICONE_LIQUIDACAO, "Abrir", Estilo.ATIVO);
    private final Button cartaoLancadas = cartao("Documentos Lançados",
            "Informa a nota de pagamento de cada documento preenchido.", ICONE_LANCADAS, "Abrir", Estilo.NEUTRO);
    private final Button cartaoImposto;
    private final VBox pendencias = new VBox(8);

    private static final String TITULO_IMPOSTO = "Impostos Retidos";
    private static final String DESCRICAO_IMPOSTO = "Confere, declara no Reinf e paga a DARF.";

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
        setPadding(new Insets(40, MARGEM, 40, MARGEM));
        setAlignment(Pos.CENTER);
        cartaoImposto = aoAbrirImposto == null
                ? cartao(TITULO_IMPOSTO, DESCRICAO_IMPOSTO, ICONE_IMPOSTO, "Em breve", Estilo.INATIVO)
                : cartao(TITULO_IMPOSTO, DESCRICAO_IMPOSTO, ICONE_IMPOSTO, "Abrir", Estilo.ATIVO);
        Label pergunta = new Label("O que você quer fazer?");
        pergunta.getStyleClass().add("pergunta-inicio");
        Label nota = new Label("Verificar Consistência, Salvar Rascunho e Registrar são sempre seus: "
                + "a ferramenta para antes.");
        nota.setWrapText(true);
        nota.getStyleClass().add("nota-inicio");
        cartaoImposto.setDisable(aoAbrirImposto == null);
        if (aoAbrirImposto != null) {
            cartaoImposto.setOnAction(e -> aoAbrirImposto.run());
        }
        cartaoLiquidacao.setOnAction(e -> aoAbrirLiquidacao.run());
        cartaoLancadas.setOnAction(e -> aoAbrirLancadas.run());
        HBox cartoes = new HBox(ESPACO_CARTOES, cartaoLiquidacao, cartaoLancadas, cartaoImposto);
        // A largura dos cartões vem só da janela (nunca do conteúdo): senão o conteúdo, amarrado à largura do botão,
        // realimenta a largura preferida do botão e os cartões "andam" um pixel por quadro.
        var larguraBloco = Bindings.min(widthProperty().subtract(2 * MARGEM), LARGURA_MAXIMA);
        var larguraCartao = larguraBloco.subtract(2 * ESPACO_CARTOES).divide(3);
        for (Button c : new Button[] {cartaoLiquidacao, cartaoLancadas, cartaoImposto}) {
            c.prefWidthProperty().bind(larguraCartao);
            // Mínimo fixo: amarrado à largura atual, ele travaria a janela no maior tamanho já visto.
            c.setMinWidth(0);
            c.maxWidthProperty().bind(larguraCartao);
        }
        mostrarPendencias(false);
        VBox bloco = new VBox(28, pergunta, cartoes, pendencias, nota);
        bloco.setAlignment(Pos.TOP_LEFT);
        bloco.setMinWidth(0);
        bloco.prefWidthProperty().bind(larguraBloco);
        bloco.maxWidthProperty().bind(larguraBloco);
        getChildren().add(bloco);
        setPrefWidth(900);
    }

    /** Uma linha clicável por pendência, embaixo dos cartões. Sem pendência, nada aparece. */
    public void pendencias(Pendencias p, Runnable aoAbrirSemNp, Consumer<Unidade> aoAbrirImposto) {
        pendencias.getChildren().clear();
        if (!p.vazia()) {
            Label titulo = new Label("Pendências");
            titulo.getStyleClass().add("secao-titulo");
            pendencias.getChildren().add(titulo);
        }
        if (p.documentosSemNp() > 0) {
            pendencias.getChildren().add(linha(p.documentosSemNp() == 1
                    ? "1 documento sem nota de pagamento informada"
                    : p.documentosSemNp() + " documentos sem nota de pagamento informada", aoAbrirSemNp));
        }
        for (Pendencias.Imposto i : p.impostos()) {
            pendencias.getChildren().add(linha(i.texto(), () -> aoAbrirImposto.accept(i.unidade())));
        }
        mostrarPendencias(!p.vazia());
    }

    private void mostrarPendencias(boolean mostra) {
        pendencias.setVisible(mostra);
        pendencias.setManaged(mostra);
    }

    private static Button linha(String texto, Runnable aoClicar) {
        Button b = new Button(texto);
        b.getStyleClass().add("linha-pendencia");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setOnAction(e -> aoClicar.run());
        return b;
    }

    /** As linhas de pendência que estão na tela. */
    public List<Button> linhasDePendencia() {
        return pendencias.getChildren().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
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

    private static Button cartao(String titulo, String descricao, String desenho, String selo, Estilo estilo) {
        SVGPath icone = new SVGPath();
        icone.setContent(desenho);
        icone.getStyleClass().add("icone-cartao");
        icone.setScaleX(1.5);
        icone.setScaleY(1.5);
        // Caixa de altura fixa: ícones de alturas diferentes não desalinham o título entre os cartões.
        javafx.scene.layout.StackPane caixaIcone = new javafx.scene.layout.StackPane(new javafx.scene.Group(icone));
        caixaIcone.setAlignment(Pos.CENTER_LEFT);
        caixaIcone.setMinHeight(38);
        caixaIcone.setPrefHeight(38);
        caixaIcone.setMaxHeight(38);
        Label nome = new Label(titulo);
        nome.getStyleClass().add("titulo-cartao");
        nome.setWrapText(true);
        Label texto = new Label(descricao);
        texto.setWrapText(true);
        texto.getStyleClass().add("descricao-cartao");
        // Sem isto, o espaço flexível embaixo fica com a altura e a descrição é cortada em uma linha com "...".
        texto.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        Label etiqueta = new Label(selo);
        etiqueta.getStyleClass().add(estilo == Estilo.ATIVO ? "selo-abrir" : "selo-em-breve");
        javafx.scene.layout.Region espaco = new javafx.scene.layout.Region();
        VBox.setVgrow(espaco, javafx.scene.layout.Priority.ALWAYS);
        VBox conteudo = new VBox(10, caixaIcone, nome, texto, espaco, etiqueta);
        conteudo.setAlignment(Pos.TOP_LEFT);
        Button b = new Button(titulo, conteudo);
        // O texto do botão (para leitores de tela e testes) é o nome; quem desenha é o conteúdo.
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.setAlignment(Pos.TOP_LEFT);
        // Altura fixa: com texto que quebra linha, o JavaFX mede o cartão com largura 0 e o deixa altíssimo.
        b.setMinHeight(ALTURA_CARTAO);
        b.setPrefHeight(ALTURA_CARTAO);
        b.setMaxHeight(ALTURA_CARTAO);
        conteudo.setPrefHeight(ALTURA_CARTAO - 48);
        // O conteúdo ocupa a largura do cartão menos o preenchimento, para a descrição quebrar a linha.
        conteudo.prefWidthProperty().bind(b.widthProperty().subtract(48));
        conteudo.maxWidthProperty().bind(b.widthProperty().subtract(48));
        b.getStyleClass().addAll("cartao-menu", switch (estilo) {
            case ATIVO -> "cartao-menu-ativo";
            case NEUTRO -> "cartao-menu-neutro";
            case INATIVO -> "cartao-menu-inativo";
        });
        return b;
    }
}
