package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.app.ui.tema.Dicas;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.ui.JanelaController;
import br.tesouraria.siafi.dh.ui.Etapa;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A Liquidação Automática: o trilho de etapas, o conteúdo da etapa atual, o rodapé com a ação do momento e o painel
 * de perguntas por cima. Só desenha o que o {@link JanelaController} diz; quem decide e fala com o SIAFI é o
 * {@link LiquidacaoController}.
 */
public final class LiquidacaoPane extends StackPane implements LiquidacaoView {
    private final JanelaController estado;
    private final Trilho trilho = new Trilho();
    private final ConectarStep conectar = new ConectarStep();
    private final PedidoStep pedido = new PedidoStep();
    private final ConferirStep conferir = new ConferirStep();
    private final PreencherStep preencher = new PreencherStep();
    private final Map<Etapa, Node> etapas = new EnumMap<>(Etapa.class);
    private final Button botaoVoltar = new Button("Voltar");
    private final Button botaoReconectar = new Button("Voltar à conexão");
    private final javafx.scene.control.Label avisoRodape = new javafx.scene.control.Label();
    private final Button botaoLimpar = new Button("Limpar tudo");
    private final Button botaoConferir = new Button("Conferir");
    private final Button botaoPreencher = new Button("Preencher");
    private final Button botaoNovaDh = new Button("Novo documento hábil");
    private final AvisoPanel painel;
    private final ConfirmadorOrigemFx confirmador;
    private final javafx.scene.control.Label faixaParada = new javafx.scene.control.Label();
    private final BorderPane conteudo = new BorderPane();
    private final ReadOnlyBooleanWrapper naoPodeSair = new ReadOnlyBooleanWrapper(false);
    private boolean chromeOcupado;
    private Etapa visivel = Etapa.CONECTAR;
    private LiquidacaoController coordenador;

    public LiquidacaoPane(JanelaController estado) {
        this.estado = estado;
        getStyleClass().add("janela");
        etapas.put(Etapa.CONECTAR, conectar);
        etapas.put(Etapa.PEDIDO, pedido);
        etapas.put(Etapa.CONFERIR, conferir);
        etapas.put(Etapa.PREENCHER, preencher);
        StackPane area = new StackPane();
        etapas.values().forEach(n -> {
            n.setVisible(false);
            n.setManaged(false);
            area.getChildren().add(n);
        });
        etapas.get(visivel).setVisible(true);
        etapas.get(visivel).setManaged(true);
        ScrollPane rolagem = new ScrollPane(area);
        rolagem.setFitToWidth(true);
        rolagem.getStyleClass().add("rolagem");

        botaoVoltar.getStyleClass().add("botao-secundario");
        botaoReconectar.getStyleClass().add("botao-secundario");
        avisoRodape.setWrapText(true);
        avisoRodape.setVisible(false);
        avisoRodape.setManaged(false);
        Dicas.em(botaoConferir, "Lê o CONNE e o CONDH e monta o resumo para você aprovar. Não grava nada no SIAFI.");
        Dicas.em(botaoPreencher, "Preenche as telas do incdh até o Pré-Doc e para. Verificar Consistência, Salvar "
                + "Rascunho e Registrar são com você.");
        Dicas.em(botaoNovaDh, "Limpa o formulário e o resumo para começar outra DH.");
        Dicas.em(preencher.botaoLerNp(), "Depois de registrar no SIAFI: lê o número da nota de pagamento na mensagem "
                + "do SIAFI e pergunta se atualiza o índice. Não clica em nada.");
        Dicas.em(botaoVoltar, "Volta ao formulário para corrigir algo. O resumo é refeito no próximo Conferir.");
        Dicas.em(botaoReconectar, "Volta à etapa de conexão com o Chrome.");
        botaoLimpar.getStyleClass().add("botao-secundario");
        Dicas.em(botaoLimpar, "Apaga tudo o que foi digitado no formulário (NE, CNPJ, notas, datas, valores, "
                + "observação). Não mexe no SIAFI.");
        botaoConferir.getStyleClass().add("botao-principal");
        botaoPreencher.getStyleClass().add("botao-principal");
        botaoNovaDh.getStyleClass().add("botao-principal");
        Region espaco = new Region();
        HBox.setHgrow(espaco, Priority.ALWAYS);
        HBox.setHgrow(avisoRodape, Priority.ALWAYS);
        avisoRodape.setMaxWidth(Double.MAX_VALUE);
        HBox rodape = new HBox(12, botaoLimpar, avisoRodape, espaco, botaoReconectar, botaoVoltar, botaoConferir, botaoPreencher,
                preencher.botaoLerNp(), botaoNovaDh);
        rodape.setAlignment(Pos.CENTER_RIGHT);
        rodape.setPadding(new Insets(12, 24, 16, 24));

        faixaParada.setWrapText(true);
        faixaParada.getStyleClass().addAll("texto-parada", "faixa-parada");
        faixaParada.setMaxWidth(Double.MAX_VALUE);
        faixaParada.setVisible(false);
        faixaParada.setManaged(false);
        VBox topo = new VBox(12, trilho, faixaParada);
        topo.setPadding(new Insets(20, 26, 12, 26));
        VBox.setMargin(trilho, new Insets(0, 22, 0, 22));
        conteudo.setCenter(rolagem);
        conteudo.setTop(topo);
        conteudo.setBottom(rodape);
        BorderPane.setMargin(rolagem, new Insets(0, 24, 0, 24));
        painel = AvisoPanel.sobre(this);
        getChildren().add(0, conteudo);
        // Com uma pergunta aberta, nada de trás recebe mouse nem teclado (Tab não chega nos botões do rodapé).
        conteudo.disableProperty().bind(painel.abertoProperty());
        painel.abertoProperty().addListener((o, antes, agora) -> atualizarNaoPodeSair());
        confirmador = new ConfirmadorOrigemFx(painel);
        estadoMudou();
    }

    /** Liga os botões ao coordenador. Tem de ser chamado antes de a janela abrir. */
    public void ligar(LiquidacaoController c) {
        this.coordenador = c;
        conectar.conectar().setOnAction(e -> c.conectar());
        botaoLimpar.setOnAction(e -> c.limparPedido());
        botaoConferir.setOnAction(e -> c.conferir());
        botaoPreencher.setOnAction(e -> c.preencher());
        botaoVoltar.setOnAction(e -> c.formularioMudou());
        botaoReconectar.setOnAction(e -> c.voltarParaConexao());
        botaoNovaDh.setOnAction(e -> c.novaDh());
        preencher.botaoLerNp().setOnAction(e -> c.lerNpRegistrada());
        preencher.botaoTentarNovamente().setOnAction(e -> c.tentarNovamente());
        pedido.aoMudar(c::formularioMudou);
        pedido.aoCompletarCnpj(c::cnpjCompleto);
        pedido.aoDigitarNe(c::neDigitada);
        pedido.aoDigitarCnpj(c::cnpjDigitado);
    }

    /** Fechar a janela: no meio do Preencher pede confirmação; senão fecha na hora, respondendo o que estiver aberto. */
    public void tentarFechar(Runnable fechar) {
        Runnable fecharDeVez = () -> {
            painel.fecharComPadrao();
            if (coordenador != null) {
                coordenador.fechar();
            }
            fechar.run();
        };
        if (coordenador != null && coordenador.confirmarAoFechar()) {
            painel.perguntar("Fechar", "Há um preenchimento em andamento. Fechar agora pode deixar um rascunho aberto "
                    + "no SIAFI.\n\nFechar mesmo assim?", List.of("Fechar", "Cancelar"), 1, i -> {
                        if (i == 0) {
                            fecharDeVez.run();
                        }
                    });
        } else {
            fecharDeVez.run();
        }
    }

    // ---- consultas para a janela e os testes --------------------------------------------------------------

    public Etapa etapaVisivel() { return visivel; }
    public Trilho trilho() { return trilho; }
    public AvisoPanel painelAviso() { return painel; }
    public javafx.scene.control.Label faixaParada() { return faixaParada; }
    public BorderPane conteudo() { return conteudo; }
    public ConferirStep conferirNo() { return conferir; }
    public ConectarStep conectarNo() { return conectar; }
    public PedidoStep pedidoNo() { return pedido; }
    public PreencherStep preencherNo() { return preencher; }
    public List<Node> etapas() { return List.copyOf(etapas.values()); }
    /** Verdadeira enquanto algo roda (conectando, conferindo, preenchendo, Chrome abrindo) ou há pergunta aberta. */
    public ReadOnlyBooleanProperty naoPodeSairProperty() { return naoPodeSair.getReadOnlyProperty(); }
    public Button botaoVoltar() { return botaoVoltar; }
    public Button botaoReconectar() { return botaoReconectar; }
    public javafx.scene.control.Label avisoRodape() { return avisoRodape; }
    public Button botaoLimpar() { return botaoLimpar; }

    public Button botaoConferir() { return botaoConferir; }
    public Button botaoPreencher() { return botaoPreencher; }
    public Button botaoNovaDh() { return botaoNovaDh; }

    // ---- LiquidacaoView ------------------------------------------------------------------------------------

    @Override
    public EntradaDh lerEntrada() {
        return pedido.lerEntrada();
    }

    @Override
    public boolean naoOptante() {
        return pedido.naoOptante();
    }

    @Override
    public String percentual() {
        return pedido.percentual();
    }

    @Override
    public String codigoRecolhimento() {
        return pedido.codigoRecolhimento();
    }

    @Override
    public String naturezaRendimento() {
        return pedido.naturezaRendimento();
    }

    @Override
    public void divisaoNecessaria(br.tesouraria.siafi.dh.fluxo.DivisaoNecessariaException divisao) {
        java.text.DecimalFormat reais = new java.text.DecimalFormat("#,##0.00",
                java.text.DecimalFormatSymbols.getInstance(java.util.Locale.forLanguageTag("pt-BR")));
        pedido.preencherDivisao(divisao.ne().formatado(), divisao.subelementos().stream()
                .map(s -> new String[] {s.codigo(), reais.format(s.aLiquidar())}).toList());
    }

    @Override
    public void confirmarEdicao() {
        pedido.confirmarEdicao();
    }

    @Override
    public void limparFormulario() {
        pedido.limpar();
    }

    @Override
    public void mensagemEntrada(String texto, Tom tom) {
        pedido.mensagem(texto, tom);
    }

    @Override
    public void mensagemConexao(String texto, Tom tom) {
        conectar.mensagem(texto, tom);
    }

    @Override
    public void sugerirApelido(String cnpj, String apelido) {
        pedido.sugerirApelido(cnpj, apelido);
    }

    @Override
    public void mostrarNeLembrada(String neFormatada, String texto) {
        pedido.mostrarNeLembrada(neFormatada, texto);
    }

    @Override
    public void sugerirCnpj(String neFormatada, String cnpj) {
        pedido.sugerirCnpj(neFormatada, cnpj);
    }

    @Override
    public void sugerirOrigem(String neFormatada, String cnpj, String np) {
        pedido.sugerirOrigem(neFormatada, cnpj, np);
    }

    @Override
    public void sugerirOrigens(String neFormatada, String cnpj, List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origens) {
        pedido.sugerirOrigens(neFormatada, cnpj, origens);
    }

    /** A Liquidação voltou à tela (por exemplo, depois da lista de DHs lançadas): reavalia as sugestões. */
    public void aoReaparecer() {
        if (coordenador != null) {
            coordenador.reavaliarSugestoes();
        }
    }

    @Override
    public void avisoRodape(String texto, Tom tom) {
        boolean mostrar = texto != null && !texto.isBlank();
        avisoRodape.setText(mostrar ? texto : "");
        Tons.aplicar(avisoRodape, tom);
        avisoRodape.setVisible(mostrar);
        avisoRodape.setManaged(mostrar);
    }

    @Override
    public void resumoAoVivo(String linha) {
        conferir.aoVivo(linha);
    }

    @Override
    public void resumoPronto(Resumo resumo, List<String> leitura) {
        conferir.mostrar(resumo, leitura);
    }

    @Override
    public void limparResumo() {
        conferir.limpar();
    }

    @Override
    public void detalheDeTela(String texto) {
        preencher.acrescentar(texto);
    }

    @Override
    public void resultadoDeTela(br.tesouraria.siafi.dh.preenchimento.ResultadoTela resultado) {
        preencher.mostrarTela(resultado);
        preencher.acrescentar(resultado.paraTexto());
    }

    @Override
    public void limparDetalhes() {
        preencher.limparDetalhes();
    }

    @Override
    public void estadoMudou() {
        Etapa etapa = estado.etapaAtual();
        if (etapa != visivel) {
            Node saiu = etapas.get(visivel);
            saiu.setVisible(false);
            saiu.setManaged(false);
            Node entrou = etapas.get(etapa);
            entrou.setVisible(true);
            entrou.setManaged(true);
            visivel = etapa;
            Movimento.deslizarEAparecer(entrou, () -> { });
        }
        trilho.definir(etapa, estado.estado() == JanelaController.Estado.PAROU);
        conectar.habilitar(estado.barraDeConexaoAtiva() && !chromeOcupado);
        atualizarFaixaDeParada(etapa);
        pedido.editavel(estado.formularioEditavel());
        mostrar(botaoLimpar, etapa == Etapa.PEDIDO, estado.formularioEditavel());
        mostrar(botaoConferir, etapa == Etapa.PEDIDO, estado.podeConferir());
        mostrar(botaoReconectar, (etapa == Etapa.PEDIDO || estado.estado() == JanelaController.Estado.COM_RESUMO),
                estado.podeVoltarParaConexao());
        mostrar(botaoVoltar, etapa == Etapa.CONFERIR, estado.estado() == JanelaController.Estado.COM_RESUMO);
        mostrar(botaoPreencher, etapa == Etapa.CONFERIR, estado.podePreencher());
        mostrar(preencher.botaoLerNp(), etapa == Etapa.PREENCHER, estado.estado() == JanelaController.Estado.CONCLUIDA);
        mostrar(botaoNovaDh, etapa == Etapa.PREENCHER, estado.podeNovaDh());
        preencher.atualizar(estado.telas(), estado.ondeParou(), estado.respostaSiafi(),
                estado.estado() == JanelaController.Estado.CONCLUIDA);
        preencher.mostrarTentarNovamente(estado.podeTentarNovamente());
        setCursor(estado.ocupado() ? Cursor.WAIT : Cursor.DEFAULT);
        atualizarNaoPodeSair();
    }

    /**
     * Uma parada precisa aparecer em qualquer etapa: no Conferir a janela volta ao Pedido, e uma parada sem efeito do
     * Preencher volta ao Conferir. Na etapa 4 quem mostra é a própria etapa.
     */
    private void atualizarFaixaDeParada(Etapa etapa) {
        String onde = estado.ondeParou();
        boolean mostrar = !onde.isEmpty() && etapa != Etapa.PREENCHER;
        if (mostrar) {
            String resposta = estado.respostaSiafi().isEmpty() ? "" : "  O SIAFI respondeu: " + estado.respostaSiafi();
            StringBuilder texto = new StringBuilder("PAROU: " + onde + resposta
                    + "\nNada foi repetido. Confira a tela do SIAFI antes de qualquer outra ação.");
            List<String> tocadas = estado.telas().stream()
                    .filter(t -> t.situacao() != JanelaController.Situacao.PENDENTE
                            && t.situacao() != JanelaController.Situacao.NAO_SE_APLICA)
                    .map(JanelaController.LinhaStatus::tela).toList();
            if (!tocadas.isEmpty()) {
                texto.append("\nTelas já preenchidas: ").append(String.join(", ", tocadas))
                        .append(". Pode haver um rascunho aberto no SIAFI.");
            }
            faixaParada.setText(texto.toString());
        }
        faixaParada.setVisible(mostrar);
        faixaParada.setManaged(mostrar);
    }

    private void atualizarNaoPodeSair() {
        naoPodeSair.set(estado.ocupado() || chromeOcupado || painel.aberto());
    }

    private static void mostrar(Button botao, boolean visivel, boolean habilitado) {
        botao.setVisible(visivel);
        botao.setManaged(visivel);
        botao.setDisable(!habilitado);
    }

    /** O Chrome está abrindo (pela barra de conexão): Conectar espera. */
    public void conexaoOcupada(boolean ocupada) {
        chromeOcupado = ocupada;
        conectar.habilitar(estado.barraDeConexaoAtiva() && !ocupada);
        atualizarNaoPodeSair();
    }

    @Override
    public void pedirConfirmacaoDoPreencher(Consumer<Boolean> resposta) {
        painel.perguntar("Preencher", "A ferramenta vai escrever no SIAFI e parar no Pré-Doc.\n"
                + "Deixe só UMA aba aberta no Chrome da ferramenta.\n\nContinuar?",
                List.of("OK", "Cancelar"), 1, i -> resposta.accept(i == 0));
    }

    @Override
    public void mensagemRegistro(String texto, Tom tom) {
        Label rotulo = preencher.mensagemRegistro();
        rotulo.setText(texto);
        rotulo.getStyleClass().removeAll("estado-ok", "estado-parou");
        if (tom == Tom.OK) {
            rotulo.getStyleClass().add("estado-ok");
        } else if (tom == Tom.ERRO) {
            rotulo.getStyleClass().add("estado-parou");
        }
    }

    @Override
    public void perguntar(String titulo, String corpo, List<String> botoes, int padrao, Consumer<Integer> resposta) {
        painel.perguntar(titulo, corpo, botoes, padrao, resposta::accept);
    }

    @Override
    public ConfirmadorOrigem confirmador() {
        return confirmador;
    }
}
