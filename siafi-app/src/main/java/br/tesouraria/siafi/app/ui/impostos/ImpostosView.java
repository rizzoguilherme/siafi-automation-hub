package br.tesouraria.siafi.app.ui.impostos;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;

import java.io.File;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

/**
 * A tela Impostos: a unidade e, embaixo, os 4 cartões em ordem. Só desenha e delega ao
 * {@link ImpostosController}; o cartão seguinte só habilita quando o anterior fecha. As perguntas no meio dos fluxos
 * aparecem na caixa "Agora é com você" do próprio cartão; o {@link AvisoPanel} desta tela fica para a pergunta
 * "executar fora de ordem?", a confirmação do "Retornar ao SIAFI" e os avisos da tela.
 */
public final class ImpostosView extends StackPane {
    private static final String COMO_COMECAR =
            "Abra o Chrome na barra do topo, faça login com o token e use os cartões em ordem.";


    // Os 4 cartões de cada unidade ficam todos criados; só os da unidade escolhida aparecem (nada se perde ao trocar).
    private final Map<Unidade, List<CartaoImpostos>> cartoes = new EnumMap<>(Unidade.class);
    private final Map<Unidade, PagamentosPanel> pagamentos = new EnumMap<>(Unidade.class);
    private final Map<Unidade, VBox> grupos = new EnumMap<>(Unidade.class);
    // A etapa mostrada aberta por último: quando ela muda, só a nova fica aberta (até lá vale o que o usuário abriu)
    private final Map<Unidade, Fase> etapas = new EnumMap<>(Unidade.class);
    private final UnidadePanel painelUnidade;
    private final AvisoPanel painel;
    private final Executor naTela;
    private final UnidadesImpostos unidadesImpostos;

    public ImpostosView(UnidadesImpostos unidades, DialogoFx dialogo) {
        this(unidades, dialogo, Platform::runLater,
                ImpostosView::escolherArquivo);
    }

    ImpostosView(UnidadesImpostos unidades, DialogoFx dialogo, Executor naTela, java.util.function.Function<String, Path> seletor) {
        this(unidades, dialogo, naTela, seletor, System::currentTimeMillis);
    }

    ImpostosView(UnidadesImpostos unidades, DialogoFx dialogo, Executor naTela, java.util.function.Function<String, Path> seletor,
                 LongSupplier agoraMs) {
        this.naTela = naTela;
        getStyleClass().add("corpo-tela");

        Label aviso = new Label(Navegador.AVISO_ABA_UNICA);
        aviso.setWrapText(true);
        aviso.getStyleClass().add("aviso-aba");
        Label mensagem = new Label(COMO_COMECAR);
        mensagem.setWrapText(true);
        VBox conexao = new VBox(12, aviso, mensagem);
        conexao.getStyleClass().addAll("cartao", "primeira-secao");

        painelUnidade = new UnidadePanel(unidades, dialogo, u -> mostrarSelecionada());
        VBox lista = new VBox(16, conexao, painelUnidade);
        lista.setPadding(new Insets(24));
        Confirmador confirmador = confirmador();
        for (Unidade u : Unidade.values()) {
            ImpostosController controlador = unidades.controlador(u);
            List<CartaoImpostos> daUnidade = new java.util.ArrayList<>();
            PagamentosPanel pagamentosDaUnidade = new PagamentosPanel(controlador, confirmador);
            pagamentos.put(u, pagamentosDaUnidade);
            VBox grupo = new VBox(16, pagamentosDaUnidade);
            for (Fase f : Fase.values()) {
                CartaoImpostos c = new CartaoImpostos(f, controlador, () -> seletor.apply("xlsx"),
                        () -> seletor.apply("pdf"), agoraMs, confirmador, dialogo, naTela);
                daUnidade.add(c);
                grupo.getChildren().add(c);
            }
            cartoes.put(u, daUnidade);
            grupos.put(u, grupo);
            lista.getChildren().add(grupo);
        }
        unidadesImpostos = unidades;
        abrirEtapaAtual();
        mostrarSelecionada();
        ScrollPane rolagem = new ScrollPane(lista);
        rolagem.setFitToWidth(true);
        rolagem.getStyleClass().add("rolagem");
        getChildren().add(rolagem);
        painel = AvisoPanel.sobre(this);
        // as perguntas dos fluxos aparecem na caixa do cartão; o painel fica para "fora de ordem" e os avisos da tela
        dialogo.aoPedir(() -> naTela.execute(this::atualizar));
        unidades.aoMudar(() -> naTela.execute(this::atualizar));
        // relógio de espera ("aguardando o SIAFI há N s"): redesenha uma vez por segundo enquanto a tela está na janela
        Timeline relogio = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), e -> atualizar()));
        relogio.setCycleCount(Timeline.INDEFINITE);
        sceneProperty().addListener((o, antiga, nova) -> {
            if (nova != null) relogio.play(); else relogio.stop();
        });
    }

    private Confirmador confirmador() {
        return new Confirmador() {
            @Override public void perguntar(String titulo, String corpo, String rotuloConfirmar, Runnable aoConfirmar,
                                            Runnable aoResolver) {
                confirmar(titulo, corpo, rotuloConfirmar, aoConfirmar, aoResolver);
            }
            @Override public void avisar(String titulo, String corpo) {
                ImpostosView.this.avisar(titulo, corpo);
            }
        };
    }

    private void confirmar(String titulo, String corpo, String rotuloConfirmar, Runnable aoConfirmar,
                           Runnable aoResolver) {
        painel.perguntar(titulo, corpo, List.of(rotuloConfirmar, "Cancelar"), 1, escolha -> {
            try {
                if (escolha == 0) aoConfirmar.run();
            } finally {
                aoResolver.run();
            }
        });
    }

    private void avisar(String titulo, String corpo) {
        painel.perguntar(titulo, corpo, List.of("OK"), 0, escolha -> { });
    }

    /** O painel da pergunta "executar fora de ordem?" e dos avisos da tela. */
    public AvisoPanel painelAviso() { return painel; }

    /** Os cartões da unidade selecionada. */
    public List<CartaoImpostos> cartoes() { return cartoes(painelUnidade.selecionada()); }

    public List<CartaoImpostos> cartoes(Unidade u) { return List.copyOf(cartoes.get(u)); }

    public CartaoImpostos cartao(Fase f) { return cartoes.get(painelUnidade.selecionada()).get(f.ordinal()); }

    public UnidadePanel painelUnidade() { return painelUnidade; }

    /** O pagamento em curso no mês da unidade selecionada. */
    public PagamentosPanel pagamentos() { return pagamentos.get(painelUnidade.selecionada()); }

    /** Liga o "Alterar em Configurações" do quadro da unidade. */
    public void aoAbrirConfiguracoes(Runnable abrir) { painelUnidade.aoAlterar(abrir); }

    /** O dia de vencimento guardado em Configurações: vale nos cartões 1 que ainda não começaram. */
    public void diaPadrao(int dia) {
        cartoes.values().forEach(l -> l.get(Fase.PLANILHA.ordinal()).diaPadrao(dia));
    }

    /** Mostra os cartões desta unidade, como se o usuário clicasse no botão dela. */
    public void selecionar(Unidade u) { painelUnidade.selecionar(u); }

    private void mostrarSelecionada() {
        grupos.forEach((u, g) -> {
            boolean ativa = u == painelUnidade.selecionada();
            g.setVisible(ativa);
            g.setManaged(ativa);
        });
    }


    public void atualizar() {
        painelUnidade.atualizar();
        pagamentos.values().forEach(PagamentosPanel::atualizar);
        abrirEtapaAtual();
        cartoes.values().forEach(l -> l.forEach(CartaoImpostos::atualizar));
    }

    private void abrirEtapaAtual() {
        cartoes.forEach((u, daUnidade) -> {
            Fase atual = unidadesImpostos.controlador(u).estado().etapaAtual();
            if (atual != etapas.put(u, atual)) {
                daUnidade.forEach(c -> c.aberto(c.fase() == atual));
            }
        });
    }

    private static Path escolherArquivo(String extensao) {
        FileChooser seletor = new FileChooser();
        seletor.getExtensionFilters().add("pdf".equals(extensao)
                ? new FileChooser.ExtensionFilter("Guia em PDF (*.pdf)", "*.pdf")
                : new FileChooser.ExtensionFilter("Planilha do Excel (*.xlsx)", "*.xlsx"));
        File arquivo = seletor.showOpenDialog(null);
        return arquivo == null ? null : arquivo.toPath();
    }
}
