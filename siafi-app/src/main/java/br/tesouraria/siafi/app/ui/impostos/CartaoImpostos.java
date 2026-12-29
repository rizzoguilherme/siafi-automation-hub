package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Dicas;
import br.tesouraria.siafi.impostos.conferencia.ProgressoConferencia;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.Entrada;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.OrientacaoDctfweb;
import br.tesouraria.siafi.impostos.ui.Parada;
import br.tesouraria.siafi.impostos.ui.Situacao;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Um cartão da tela Impostos: título, recomendação, situação, a lista de passos, a caixa "Agora é com você" (quando o fluxo
 * pergunta), o resumo e histórico (cartões 2 e 4; no 1 e no 3 vai junto da situação), os detalhes técnicos recolhidos (quando parou) e o botão que delega ao controlador. Sem lógica de negócio.
 */
public final class CartaoImpostos extends VBox {
    private final Fase fase;
    private final ImpostosController controlador;
    private final Label titulo = new Label();
    private final Label texto = new Label();
    // O que o cartão faz e o que fica com o usuário, sempre visível embaixo do título
    private final Label dica = new Label();
    // Uma linha curta perto do título, só quando o cartão anterior não está concluído
    private final Label recomendado = new Label();
    // Cartões 2 e 4: o resumo (plano, resultado, histórico) à parte, depois dos passos e da caixa; o 1 e o 3 o têm no texto
    private final Label textoResumo = new Label();
    private final TitledPane resumoPane = new TitledPane("Resumo e histórico", textoResumo);
    private final boolean resumoSeparado;
    private final Button botao = new Button("Iniciar");
    // Cartão 1: a planilha e o dia de vencimento (20 a 25), como o --dia-vencimento do laboratório Python.
    private final Button escolher = new Button("Escolher planilha...");
    private final Label nomeArquivo = new Label("nenhuma planilha escolhida");
    private final Spinner<Integer> dia = new Spinner<>(20, 25, 22);
    private Path planilha;
    // Parada ou progresso em disco: continuar de onde parou ou recomeçar do zero (o botão Iniciar some)
    private final Button continuar = new Button("Continuar de onde parou");
    private final Button recomecar = new Button("Recomeçar do zero");
    private final Button interromper = new Button("Interromper");
    private final PlanilhaPanel painel;
    // Cartões 1, 2 e 4: os passos do fluxo e a caixa da pergunta. O 3 é manual (caixas de marcar): nulos.
    private final PassosPanel painelPassos;
    private final CaixaDoUsuario caixa;
    // Quando parou: Tela / Passo / O SIAFI respondeu, recolhido (o motivo claro está no passo com erro)
    private final Label textoDetalhes = new Label();
    private final TitledPane detalhes = new TitledPane("Detalhes técnicos", textoDetalhes);
    private Parada paradaMostrada;
    private boolean recomecou;
    // Cartão 3 (manual): um passo por caixa, o PDF da guia e o botão Pronto. Sem ação no navegador.
    private final List<CheckBox> passos = new ArrayList<>();
    private final VBox caixasDosPassos = new VBox(10);
    // De qual pagamento do mês são os campos e as caixas na tela (outro pagamento começa com tudo em branco)
    private int geracaoMostrada;
    private int pagamentoMostrado;
    private final Button escolherGuia = new Button("Informar PDF da DARF...");
    private final Label nomeGuia = new Label("nenhum PDF informado");
    // O PDF é opcional no cartão 3 (decisão de 15/10/2026): o cartão 4 também o pede.
    private final Label dicaGuia = new Label("PDF da DARF (opcional; pode informar no cartão 4)");
    private Path guia;
    private final Supplier<Path> seletorPlanilha;
    private final Supplier<Path> seletorGuia;
    private final Confirmador confirmador;
    private boolean perguntando;
    // Cartão 2: planilha "- conferido" escolhida do disco (outro dia, outra sessão).
    private final Button planilhaConferida = new Button("Escolher planilha conferida...");
    private final Label nomePlanilhaConferida = new Label("nenhuma planilha conferida escolhida");
    // Cartão 2: depois de uma parada, segue na aba do EFD-Reinf que ficou aberta (sem passar pela Receita). O Iniciar
    // continua lá, com o caminho de sempre.
    private final Button continuarReinf = new Button("Continuar de onde parou");
    // Cartão 4: o PDF da guia, quando o cartão 3 não foi feito nesta sessão.
    private final Button guia4 = new Button("Informar PDF da DARF...");
    private final Label nomeGuia4 = new Label("nenhum PDF informado");
    // Cartão 4: fecha as outras abas do Chrome da ferramenta (Receita, EFD-Reinf, DCTFWeb) e volta à do SIAFI, depois
    // de confirmar. A automação do SIAFI exige uma única aba com página.
    static final String TEXTO_RETORNAR = "Retornar ao SIAFI";
    static final String PERGUNTA_RETORNAR = "Tem certeza? Essa ação fechará as abas abertas e retornará ao SIAFI.";
    private final Button retornar = new Button(TEXTO_RETORNAR);
    private boolean perguntandoRetorno;
    private final java.util.concurrent.Executor naTela;
    // Só a etapa atual fica aberta: recolhido, o cartão é uma linha com o título e a situação
    private final VBox corpo = new VBox(10);
    private final Label selo = new Label();
    private final Button abrir = new Button();
    private boolean aberto = true;
    private boolean pediaVoce;

    CartaoImpostos(Fase fase, ImpostosController controlador, Supplier<Path> seletorPlanilha,
                   Supplier<Path> seletorGuia, LongSupplier agoraMs, Confirmador confirmador, DialogoFx dialogo,
                   java.util.concurrent.Executor naTela) {
        super(10);
        this.naTela = naTela;
        this.fase = fase;
        this.controlador = controlador;
        this.seletorPlanilha = seletorPlanilha;
        this.seletorGuia = seletorGuia;
        this.confirmador = confirmador;
        getStyleClass().add("cartao");
        titulo.setText(ImpostosController.titulo(fase));
        titulo.getStyleClass().add("secao-titulo");
        dica.setText(dica(fase));
        dica.setWrapText(true);
        dica.getStyleClass().add("dica-cartao");
        texto.setWrapText(true);
        recomendado.setWrapText(true);
        recomendado.getStyleClass().add("recomendado-cartao");
        textoResumo.setWrapText(true);
        resumoSeparado = fase == Fase.REINF || fase == Fase.GUIA_NP;
        resumoPane.setExpanded(true);
        resumoPane.setAnimated(false);
        resumoPane.getStyleClass().add("resumo-cartao");
        botao.getStyleClass().add("botao-principal");
        escolher.getStyleClass().add("botao-secundario");
        escolherGuia.getStyleClass().add("botao-secundario");
        planilhaConferida.getStyleClass().add("botao-secundario");
        guia4.getStyleClass().add("botao-secundario");
        retornar.getStyleClass().add("botao-secundario");
        continuarReinf.getStyleClass().add("botao-secundario");
        continuarReinf.setVisible(false);
        continuarReinf.setManaged(false);
        dia.setEditable(false);
        dia.setPrefWidth(80);
        continuar.getStyleClass().add("botao-principal");
        recomecar.getStyleClass().add("botao-secundario");
        interromper.getStyleClass().add("botao-secundario");
        interromper.setVisible(false);
        interromper.setManaged(false);
        painel = fase == Fase.PLANILHA ? new PlanilhaPanel(controlador.estado(), agoraMs) : null;
        selo.getStyleClass().add("selo");
        selo.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        abrir.getStyleClass().add("botao-recolher");
        abrir.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        abrir.setOnAction(e -> aberto(!aberto));
        javafx.scene.layout.Region espaco = new javafx.scene.layout.Region();
        HBox.setHgrow(espaco, javafx.scene.layout.Priority.ALWAYS);
        HBox cabecalho = new HBox(12, titulo, selo, espaco, abrir);
        cabecalho.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        getChildren().addAll(cabecalho, corpo);
        corpo.getChildren().addAll(dica, recomendado, texto);
        if (fase == Fase.DCTFWEB) {
            painelPassos = null;
            caixa = null;
        } else {
            painelPassos = new PassosPanel(fase, () -> controlador.estado().passos(fase));
            caixa = new CaixaDoUsuario(dialogo, () -> controlador.emExecucao().filter(f -> f == fase).isPresent(),
                    this::atualizar);
            corpo.getChildren().addAll(painelPassos, caixa);
            if (resumoSeparado) corpo.getChildren().add(resumoPane);
        }
        if (painel != null) corpo.getChildren().add(painel);
        textoDetalhes.setWrapText(true);
        detalhes.setExpanded(false);
        detalhes.setAnimated(false);
        detalhes.getStyleClass().add("detalhes-tecnicos");
        detalhes.setVisible(false);
        detalhes.setManaged(false);
        corpo.getChildren().add(detalhes);
        if (fase == Fase.DCTFWEB) {
            montarPassosManuais();
            corpo.getChildren().add(caixasDosPassos);
        }
        geracaoMostrada = controlador.estado().geracao();
        HBox sul = new HBox(12);
        sul.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        if (fase == Fase.PLANILHA) {
            sul.getChildren().addAll(escolher, nomeArquivo, new Label("Dia de vencimento:"), dia);
            escolher.setOnAction(e -> escolherPlanilha());
        }
        if (fase == Fase.DCTFWEB) {
            sul.getChildren().addAll(dicaGuia, escolherGuia, nomeGuia);
            botao.setText("Pronto");
            escolherGuia.setOnAction(e -> informarGuia());
            botao.setOnAction(e -> comConfirmacao(() -> controlador.concluirManual(Fase.DCTFWEB, marcados(), guia)));
        } else {
            botao.setOnAction(e -> comConfirmacao(() -> controlador.executar(fase, fase == Fase.PLANILHA
                    ? Entrada.comPlanilha(planilha, dia.getValue()) : Entrada.vazia())));
        }
        if (fase == Fase.REINF) {
            sul.getChildren().addAll(planilhaConferida, nomePlanilhaConferida);
            planilhaConferida.setOnAction(e -> escolherPlanilhaConferida());
            continuarReinf.setOnAction(e -> comConfirmacao(() -> controlador.continuar(fase, Entrada.vazia())));
        }
        if (fase == Fase.GUIA_NP) {
            sul.getChildren().addAll(guia4, nomeGuia4, retornar);
            guia4.setOnAction(e -> informarGuiaDoCartao4());
            retornar.setOnAction(e -> retornarAoSiafi());
        }
        if (fase == Fase.PLANILHA) {
            interromper.setOnAction(e -> {
                controlador.interromper(fase);
                atualizar();
            });
            continuar.setOnAction(e -> controlador.continuar(fase, Entrada.retomando(planilha, dia.getValue())));
            recomecar.setOnAction(e -> {
                controlador.recomecarDoZero(planilha);
                recomecou = !ProgressoConferencia.existe(planilha);
                atualizar();
            });
        }
        sul.getChildren().add(botao);
        if (fase == Fase.PLANILHA) sul.getChildren().add(interromper);
        if (fase == Fase.REINF) sul.getChildren().add(continuarReinf);
        corpo.getChildren().add(sul);
        if (fase == Fase.PLANILHA) {
            // numa linha própria: com a planilha e o dia na mesma linha os textos dos botões ficariam cortados
            HBox retomada = new HBox(12, continuar, recomecar);
            retomada.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            retomada.managedProperty().bind(continuar.managedProperty());
            retomada.visibleProperty().bind(continuar.visibleProperty());
            corpo.getChildren().add(retomada);
        }
        dicasDosBotoes();
        aberto(true);
        atualizar();
    }

    /** Aberto mostra tudo; recolhido, só a linha do título com a situação. Nada do que está dentro se perde. */
    void aberto(boolean abre) {
        aberto = abre;
        corpo.setVisible(abre);
        corpo.setManaged(abre);
        selo.setVisible(!abre);
        selo.setManaged(!abre);
        abrir.setText(abre ? "Recolher" : "Abrir");
        abrir.setAccessibleText((abre ? "Recolher " : "Abrir ") + titulo.getText());
    }

    public boolean aberto() { return aberto; }

    VBox corpo() { return corpo; }

    /** "Abrir" ou "Recolher", na linha do título. */
    public Button botaoAbrir() { return abrir; }

    /** A situação em uma ou duas palavras, que aparece com o cartão recolhido. */
    public Label selo() { return selo; }

    /** Parou ou espera o usuário: um cartão recolhido abre sozinho, uma vez, para a pergunta não ficar escondida. */
    private void atualizarCabecalho(Situacao situacao) {
        selo.setText(ImpostosController.rotulo(situacao)
                + (controlador.estado().desatualizada(fase) ? " (desatualizado)" : ""));
        selo.getStyleClass().removeAll("selo-ok", "selo-aviso", "selo-info");
        boolean pede = situacao == Situacao.PAROU || situacao == Situacao.AGUARDANDO_USUARIO
                || caixa != null && caixa.isManaged();
        selo.getStyleClass().add(situacao == Situacao.CONCLUIDO ? "selo-ok" : pede ? "selo-aviso" : "selo-info");
        if (pede && !pediaVoce) aberto(true);
        pediaVoce = pede;
    }

    /** Uma ou duas frases: o que o cartão faz e o que é com o usuário. */
    static String dica(Fase f) {
        return switch (f) {
            case PLANILHA -> "Escolha a planilha de impostos do mês e o dia de vencimento e clique em Iniciar. A ferramenta "
                    + "lê cada nota de pagamento no SIAFI (GERCOMP), compara com a planilha e grava uma cópia "
                    + "\"- conferido\" ao lado dela. O que divergir fica marcado na tabela.";
            case REINF -> "Com a planilha conferida, a ferramenta abre o EFD-Reinf no portal da Receita e preenche cada "
                    + "beneficiário. O captcha, a entrada no SERPRO e o envio de cada beneficiário são com você.";
            case DCTFWEB -> "Este cartão é feito por você, na DCTFWeb. Siga os passos abaixo e marque cada um. Se já "
                    + "tiver o PDF da DARF, informe aqui (ou depois, no cartão 4) e clique em Pronto.";
            case GUIA_NP -> "Informe o PDF da DARF e clique em Iniciar. A ferramenta confere a guia, copia uma nota de "
                    + "pagamento anterior e preenche a nova no SIAFI até o Pré-Doc. Verificar Consistência e "
                    + "Registrar são com você.";
        };
    }

    private void dicasDosBotoes() {
        Dicas.em(escolher, "A planilha de impostos retidos do mês, em Excel (.xlsx).");
        Dicas.em(dia, "Dia de vencimento das DARFs deste mês.");
        Dicas.em(planilhaConferida, "Para continuar outro dia: a cópia \"- conferido\" gravada pelo cartão 1.");
        Dicas.em(continuarReinf, "Volta ao beneficiário em que o Reinf parou, na aba do EFD-Reinf já aberta.");
        Dicas.em(escolherGuia, "O PDF da DARF gerada na DCTFWeb. Também pode ser informado no cartão 4.");
        Dicas.em(guia4, "O PDF da DARF gerada na DCTFWeb.");
        Dicas.em(retornar, "Fecha as abas abertas pelo fluxo e volta para a aba do SIAFI.");
        Dicas.em(continuar, "Continua a conferência de onde parou, sem reler as notas já lidas. Se deu erro nos filtros do GERCOMP, acerte-os na mão no SIAFI e clique aqui: a ferramenta só clica em Pesquisar.");
        Dicas.em(recomecar, "Apaga o progresso salvo e confere a planilha inteira de novo.");
        Dicas.em(interromper, "Para depois da nota de pagamento que está sendo lida. Dá para continuar depois.");
    }

    public Fase fase() { return fase; }

    public Button botao() { return botao; }

    public Button escolher() { return escolher; }

    public Button botaoGuia() { return escolherGuia; }

    public List<CheckBox> passos() { return List.copyOf(passos); }

    public Button botaoContinuar() { return continuar; }

    public Button botaoRecomecar() { return recomecar; }

    public Button botaoInterromper() { return interromper; }

    public Button botaoPlanilhaConferida() { return planilhaConferida; }

    /** Cartão 2: "Continuar de onde parou (benef. N)", na aba do EFD-Reinf já aberta (nos outros fica fora da tela). */
    public Button botaoContinuarReinf() { return continuarReinf; }

    public Button botaoGuia4() { return guia4; }

    /** "Retornar ao SIAFI" (só no cartão 4; nos outros fica fora da tela). */
    public Button botaoRetornarAoSiafi() { return retornar; }

    /** Os passos do fluxo (nulo no cartão 3, que é manual). */
    public PassosPanel painelPassos() { return painelPassos; }

    /** A caixa "Agora é com você" (nula no cartão 3). */
    public CaixaDoUsuario caixa() { return caixa; }

    /** Tela, passo e resposta do SIAFI da parada, recolhidos; só visível quando o cartão parou. */
    public TitledPane detalhesTecnicos() { return detalhes; }

    /** O painel de andamento (só no cartão da planilha; nulo nos outros). */
    public PlanilhaPanel painel() { return painel; }

    public Label rotuloTexto() { return texto; }

    /** A recomendação de ordem (vazia e escondida com o cartão anterior concluído). */
    public Label rotuloRecomendado() { return recomendado; }

    /** O resumo e histórico dos cartões 2 e 4 (aberto por padrão); nos outros, sem uso. */
    public TitledPane painelResumo() { return resumoPane; }

    public Spinner<Integer> dia() { return dia; }

    /** O dia guardado em Configurações; uma conferência já começada mantém o dela. */
    void diaPadrao(int novo) {
        if (controlador.estado().situacao(fase) == Situacao.PENDENTE && !dia.isDisabled()) {
            dia.getValueFactory().setValue(novo);
        }
    }

    /** Fora de ordem pergunta antes ("executar mesmo assim?"); na ordem certa executa direto. */
    private void comConfirmacao(Runnable acao) {
        String motivo = controlador.motivoDeForaDeOrdem(fase);
        if (motivo.isEmpty()) {
            acao.run();
            return;
        }
        if (perguntando) return; // uma pergunta por cartão: dois cliques seguidos não executam duas vezes
        perguntando = true;
        confirmador.perguntar("Executar fora de ordem?", motivo + "\n\nExecutar o cartão "
                + (fase.ordinal() + 1) + " mesmo assim?", () -> {
                    if (controlador.podeExecutar(fase)) acao.run();
                }, () -> perguntando = false);
    }

    private void escolherPlanilhaConferida() {
        Path p = seletorPlanilha.get();
        if (p == null) return;
        String erro = controlador.aceitarPlanilhaConferida(p);
        if (erro != null) confirmador.avisar("Planilha conferida recusada", erro);
        atualizar();
    }

    /**
     * Pergunta antes (Cancelar é o padrão; dois cliques seguidos geram uma pergunta só) e, confirmado, pede ao
     * controlador; a resposta (quantas abas fechou, se abriu o login do SIAFI, ou por que parou) aparece num aviso.
     */
    private void retornarAoSiafi() {
        if (perguntandoRetorno || controlador.ocupado()) return;
        perguntandoRetorno = true;
        confirmador.perguntar(TEXTO_RETORNAR, PERGUNTA_RETORNAR, "Fechar abas e retornar", () -> {
            controlador.retornarAoSiafi().thenAccept(mensagem -> naTela.execute(() -> {
                confirmador.avisar(TEXTO_RETORNAR, mensagem);
                atualizar();
            }));
            atualizar();
        }, () -> perguntandoRetorno = false);
    }

    private void informarGuiaDoCartao4() {
        Path p = seletorGuia.get();
        if (p == null) return;
        controlador.aceitarGuia(p);
        atualizar();
    }

    private void escolherPlanilha() {
        Path p = seletorPlanilha.get();
        if (p != null) {
            planilha = p;
            recomecou = false;
            nomeArquivo.setText(p.getFileName().toString());
            atualizar();
        }
    }

    private void informarGuia() {
        Path p = seletorGuia.get();
        if (p != null) {
            guia = p;
            nomeGuia.setText(p.getFileName().toString());
            atualizar();
        }
    }

    /** Cartão 3: as caixas do pagamento em curso (do segundo em diante, os passos da retificadora). */
    private void montarPassosManuais() {
        pagamentoMostrado = controlador.estado().numeroPagamento();
        passos.clear();
        for (String p : OrientacaoDctfweb.passos(pagamentoMostrado)) {
            CheckBox c = new CheckBox((passos.size() + 1) + ". " + p);
            c.setWrapText(true);
            c.getStyleClass().add("passo-linha"); // o mesmo visual dos passos dos outros cartões
            c.setOnAction(e -> atualizar());
            passos.add(c);
        }
        caixasDosPassos.getChildren().setAll(passos);
    }

    /** Outro pagamento do mês: os campos do anterior (planilha, guia, caixas marcadas) não podem ficar na tela. */
    private void acompanharPagamento() {
        int geracao = controlador.estado().geracao();
        boolean trocou = geracao != geracaoMostrada;
        if (trocou) {
            geracaoMostrada = geracao;
            planilha = null;
            nomeArquivo.setText("nenhuma planilha escolhida");
            recomecou = false;
            guia = null;
            nomeGuia.setText("nenhum PDF informado");
        }
        if (fase == Fase.DCTFWEB && (trocou || pagamentoMostrado != controlador.estado().numeroPagamento())) {
            montarPassosManuais();
        }
    }

    private List<Boolean> marcados() {
        return passos.stream().map(CheckBox::isSelected).toList();
    }

    /** Redesenha o cartão com o estado atual do controlador. Só na thread da interface. */
    public void atualizar() {
        acompanharPagamento();
        String situacaoTexto = controlador.textoSituacao(fase);
        String resumo = controlador.estado().resumo(fase).orElse("");
        texto.setText(resumoSeparado || resumo.isEmpty() ? situacaoTexto : situacaoTexto + "\n" + resumo);
        String recomendacao = controlador.recomendacao(fase);
        recomendado.setText(recomendacao);
        recomendado.setVisible(!recomendacao.isEmpty());
        recomendado.setManaged(!recomendacao.isEmpty());
        textoResumo.setText(resumo);
        resumoPane.setVisible(resumoSeparado && !resumo.isEmpty());
        resumoPane.setManaged(resumoSeparado && !resumo.isEmpty());
        Situacao situacao = controlador.estado().situacao(fase);
        atualizarDetalhes();
        if (painelPassos != null) painelPassos.atualizar();
        if (caixa != null) caixa.atualizar();
        atualizarCabecalho(situacao);
        texto.getStyleClass().removeAll("estado-ok", "estado-parou");
        if (situacao == Situacao.CONCLUIDO) {
            texto.getStyleClass().add("estado-ok");
        } else if (situacao == Situacao.PAROU) {
            texto.getStyleClass().add("estado-parou");
        }
        if (fase == Fase.DCTFWEB) {
            boolean livre = !controlador.ocupado();
            passos.forEach(c -> {
                c.setDisable(!livre);
                c.getStyleClass().remove("passo-ok");
                if (c.isSelected()) c.getStyleClass().add("passo-ok");
            });
            escolherGuia.setDisable(!livre);
            botao.setDisable(!(livre && OrientacaoDctfweb.podeConcluir(pagamentoMostrado, marcados(), guia)));
            botao.setText(situacao == Situacao.CONCLUIDO ? "Refazer" : "Pronto");
            return;
        }
        if (painel != null) painel.atualizar();
        if (fase == Fase.REINF) {
            planilhaConferida.setDisable(controlador.ocupado());
            nomePlanilhaConferida.setText(controlador.estado().planilhaConferida()
                    .map(p -> p.getFileName().toString()).orElse("nenhuma planilha conferida escolhida"));
            atualizarContinuarReinf(situacao);
        }
        if (fase == Fase.GUIA_NP) {
            guia4.setDisable(controlador.ocupado());
            retornar.setDisable(controlador.ocupado());
            nomeGuia4.setText(controlador.estado().guiaPdf()
                    .map(p -> p.getFileName().toString()).orElse("nenhum PDF informado"));
        }
        boolean semEntrada = fase == Fase.PLANILHA && planilha == null;
        escolher.setDisable(!controlador.podeExecutar(fase));
        dia.setDisable(!controlador.podeExecutar(fase));
        botao.setDisable(!controlador.podeExecutar(fase) || semEntrada);
        botao.setText(situacao == Situacao.CONCLUIDO ? "Refazer" : "Iniciar");
        if (fase == Fase.PLANILHA) {
            atualizarRetomada(situacao);
            atualizarInterromper(situacao);
        }
    }

    /** Só com um beneficiário guardado e o cartão parado ou pendente; travado com outra execução em curso. */
    private void atualizarContinuarReinf(Situacao situacao) {
        java.util.OptionalInt proximo = controlador.estado().proximoBeneficiario();
        boolean oferecer = proximo.isPresent() && (situacao == Situacao.PAROU || situacao == Situacao.PENDENTE);
        continuarReinf.setVisible(oferecer);
        continuarReinf.setManaged(oferecer);
        if (oferecer) continuarReinf.setText("Continuar de onde parou (benef. " + proximo.getAsInt() + ")");
        continuarReinf.setDisable(controlador.ocupado());
    }

    /** Detalhes técnicos só com parada; uma parada nova chega recolhida (o usuário abre se quiser). */
    private void atualizarDetalhes() {
        Parada p = controlador.estado().parada(fase).orElse(null);
        detalhes.setVisible(p != null);
        detalhes.setManaged(p != null);
        if (p != null && !p.equals(paradaMostrada)) {
            StringBuilder t = new StringBuilder("Tela: ").append(p.tela()).append("\nPasso: ").append(p.passo());
            if (!p.mensagem().isBlank()) t.append("\nO SIAFI respondeu: ").append(p.mensagem());
            textoDetalhes.setText(t.toString());
            detalhes.setExpanded(false);
        }
        paradaMostrada = p;
    }

    /** Só aparece com o cartão em andamento; depois do clique espera a NP atual terminar. */
    private void atualizarInterromper(Situacao situacao) {
        boolean rodando = situacao == Situacao.EM_ANDAMENTO;
        interromper.setVisible(rodando);
        interromper.setManaged(rodando);
        boolean pedida = rodando && controlador.estado().interrompida();
        interromper.setDisable(pedida);
        interromper.setText(pedida ? "Interrompendo… (termina a NP atual)" : "Interromper");
    }

    /** Parou (ou há progresso em disco): oferece continuar e recomeçar no lugar de Iniciar. */
    private void atualizarRetomada(Situacao situacao) {
        if (situacao != Situacao.PAROU) recomecou = recomecou && situacao == Situacao.PENDENTE;
        int lidas = 0;
        boolean oferecer = false;
        if (planilha != null && !recomecou && (situacao == Situacao.PAROU || situacao == Situacao.PENDENTE)) {
            // com o arquivo de progresso desta planilha: continua sem reler as NPs já lidas (leituras só em memória, de
            // gravação que falhou ou de outra planilha, não valem). Parou com erro, mesmo sem progresso: o botão força a
            // ferramenta a tentar de novo. Se o GERCOMP está na tela, os filtros que o usuário acertou na mão são mantidos.
            oferecer = ProgressoConferencia.existe(planilha);
            if (oferecer) lidas = ProgressoConferencia.quantasLidas(planilha);
            else if (situacao == Situacao.PAROU) oferecer = true;
        }
        continuar.setVisible(oferecer);
        continuar.setManaged(oferecer);
        recomecar.setVisible(oferecer);
        recomecar.setManaged(oferecer);
        botao.setVisible(!oferecer);
        botao.setManaged(!oferecer);
        if (oferecer) {
            continuar.setText(lidas == 0 ? "Continuar (pesquisar de novo)"
                    : "Continuar de onde parou (" + lidas + (lidas == 1 ? " já lida)" : " já lidas)"));
        }
        boolean livre = controlador.podeExecutar(fase);
        continuar.setDisable(!livre);
        recomecar.setDisable(!livre);
    }
}
