package br.tesouraria.siafi.app.ui;

import java.util.concurrent.Executors;
import java.util.concurrent.Executor;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import br.tesouraria.siafi.app.ui.conexao.BarraConexao;
import br.tesouraria.siafi.app.ui.configuracoes.BackupPanel;
import br.tesouraria.siafi.app.ui.configuracoes.ConfiguracoesView;
import br.tesouraria.siafi.app.ui.inicio.InicioView;
import br.tesouraria.siafi.app.ui.inicio.Pendencias;
import br.tesouraria.siafi.app.ui.lancadas.DhsLancadasView;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoController;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoPane;
import br.tesouraria.siafi.app.ui.liquidacao.OperacoesDh;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.app.ui.tema.Dicas;
import br.tesouraria.siafi.app.ui.tema.Preferencias;
import br.tesouraria.siafi.app.ui.tema.Tema;
import br.tesouraria.siafi.app.dados.Armazenamento;
import br.tesouraria.siafi.app.dados.SqliteDatabase;
import br.tesouraria.siafi.core.calendario.ArquivosDeFeriados;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.ChromeLocator;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.ui.JanelaController;
import br.tesouraria.siafi.app.ui.impostos.DialogoFx;
import br.tesouraria.siafi.app.ui.impostos.ImpostosView;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.ImpostosPermissions;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.AcaoFase;
import br.tesouraria.siafi.impostos.ui.AcaoGuia;
import br.tesouraria.siafi.impostos.ui.AcaoPlanilha;
import br.tesouraria.siafi.impostos.ui.AcaoReinf;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;

import java.time.Duration;
import java.util.EnumMap;

/** A janela da ferramenta. A partida fica em {@code br.tesouraria.siafi.app.Main}, que não estende Application. */
public final class SiafiAutomationHubApplication extends Application {
    private final StackPane conteudo = new StackPane();
    private final javafx.scene.control.Button botaoVoltar = new javafx.scene.control.Button("\u2190");
    private final javafx.scene.control.Button botaoAvancar = new javafx.scene.control.Button("\u2192");
    private final Historico historico = new Historico();
    private LiquidacaoPane fluxo;
    private Armazenamento armazenamento;
    private Stage palco;
    private DhsLancadasView lancadas;
    private ExecutorSiafi executor;
    private br.tesouraria.siafi.app.ui.lancadas.CatalogoNpPanel catalogoNp;
    private ImpostosView impostos;
    private DialogoFx dialogoImpostos;
    private UnidadesImpostos unidades;
    private ConfiguracoesView configuracoes;
    private final Preferencias preferencias = Preferencias.padrao();
    private final javafx.scene.control.Button botaoConfiguracoes = new javafx.scene.control.Button("Configurações");
    private String avisoDoBanco;
    private BarraConexao barra;

    public static void iniciar(String[] args) {
        Application.launch(SiafiAutomationHubApplication.class, args);
    }

    @Override
    public void start(Stage palco) {
        this.palco = palco;
        Label titulo = new Label("Siafi Automation Hub");
        Label versao = new Label("v" + VersaoApp.atual());
        versao.getStyleClass().add("versao-app");
        Dicas.em(versao, "Versão em execução do aplicativo.");
        Region espaco = new Region();
        HBox.setHgrow(espaco, Priority.ALWAYS);
        for (javafx.scene.control.Button seta : new javafx.scene.control.Button[] {botaoVoltar, botaoAvancar}) {
            seta.getStyleClass().addAll("botao-cabecalho", "botao-seta");
        }
        botaoVoltar.setOnAction(e -> exibir(historico.voltar()));
        botaoAvancar.setOnAction(e -> exibir(historico.avancar()));
        Dicas.em(botaoVoltar, "Volta à tela anterior. O que já foi digitado continua lá.");
        Dicas.em(botaoAvancar, "Avança para a tela de onde você voltou.");
        botaoConfiguracoes.getStyleClass().add("botao-cabecalho");
        botaoConfiguracoes.setOnAction(e -> abrirConfiguracoes());
        Dicas.em(botaoConfiguracoes, "Unidades, vencimento, feriados, aparência e cópia de segurança.");
        if (preferencias.reduzirAnimacoes()) {
            Movimento.definirLigado(false);
        }
        HBox setas = new HBox(6, botaoVoltar, botaoAvancar);
        setas.setAlignment(Pos.CENTER_LEFT);
        HBox marca = new HBox(10, Tema.iconeDoCabecalho(), titulo, versao);
        marca.setAlignment(Pos.CENTER_LEFT);
        HBox cabecalho = new HBox(16, setas, marca, espaco, botaoConfiguracoes);
        cabecalho.setAlignment(Pos.CENTER_LEFT);
        cabecalho.getStyleClass().add("cabecalho");
        BorderPane raiz = new BorderPane(conteudo);
        barra = barraDeConexao();
        raiz.setTop(new VBox(cabecalho, barra));
        raiz.getStyleClass().add("janela");
        Scene cena = new Scene(raiz, 960, 720);
        Tema.aplicar(cena);
        Tema.definirEscuro(cena, preferencias.escuro());
        palco.getIcons().setAll(Tema.icones());
        palco.setTitle("Siafi Automation Hub");
        palco.setScene(cena);
        palco.setOnCloseRequest(e -> {
            e.consume();
            if (fluxo == null) {
                encerrar();
            } else {
                fluxo.tentarFechar(this::encerrar);
            }
        });
        mostrar(menu());
        atualizarSetas();
        palco.show();
    }

    /** O estado da conexão e o botão Abrir Chrome, no topo de todas as telas. */
    private static BarraConexao barraDeConexao() {
        ConexaoController conexao = new ConexaoController(ChromeLocator.candidatosPadrao(),
                ChromeLauncher.PORTA_PADRAO, ChromeLauncher.perfilPadrao(), LogErros.padrao());
        Executor emFundo = Executors.newCachedThreadPool(tarefa -> {
            Thread thread = new Thread(tarefa, "barra-conexao");
            thread.setDaemon(true);
            return thread;
        });
        return new BarraConexao(conexao::estado, conexao::abrirChrome, emFundo, Platform::runLater);
    }

    /** Abre a Liquidação; se já foi aberta antes, volta a ela como estava (formulário e conexão intactos). */
    void abrirLiquidacao() {
        historico.ir(Historico.Tela.LIQUIDACAO);
        exibirLiquidacao();
    }

    private void exibirLiquidacao() {
        if (fluxo != null) {
            mostrarLiquidacao();
            return;
        }
        LogErros log = LogErros.padrao();
        ExecutorSiafi executor = executor();
        JanelaController estado = new JanelaController();
        fluxo = new LiquidacaoPane(estado);
        LiquidacaoPane tela = fluxo;
        Armazenamento dados = armazenamento();
        fluxo.ligar(new LiquidacaoController(estado, executor,
                OperacoesDh.reais(dados.catalogoEmOutraThread()), fluxo,
                Platform::runLater, log, dados, dados, dados, dados.executor()));
        if (avisoDoBanco != null) {
            tela.avisoRodape(avisoDoBanco, br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom.NEUTRO);
        }
        barra.abrindoProperty().addListener((o, antes, agora) -> fluxo.conexaoOcupada(agora));
        fluxo.conexaoOcupada(barra.abrindoProperty().get());
        fluxo.naoPodeSairProperty().addListener((o, antes, agora) -> atualizarSetas());
        mostrarLiquidacao();
    }

    private void mostrarLiquidacao() {
        mostrar(fluxo);
        fluxo.aoReaparecer();
    }

    /** O fluxo continua na memória: nada é fechado nem apagado, só a tela troca. */
    void voltarAoMenu() {
        historico.ir(Historico.Tela.MENU);
        mostrar(menu());
    }

    /** Mostra a tela que as setas escolheram, sem mexer no histórico. */
    private void exibir(Historico.Tela tela) {
        switch (tela) {
            case MENU -> mostrar(menu());
            case LIQUIDACAO -> exibirLiquidacao();
            case LANCADAS -> exibirLancadas();
            case IMPOSTOS -> exibirImpostos();
            case CONFIGURACOES -> exibirConfiguracoes();
        }
    }

    /**
     * Setas desligadas quando não há para onde ir; elas e o botão Configurações, enquanto a Liquidação não pode ser deixada (algo roda
     * ou há uma pergunta aberta).
     */
    private void atualizarSetas() {
        boolean preso = historico.atual() == Historico.Tela.LIQUIDACAO && fluxo != null
                && fluxo.naoPodeSairProperty().get();
        botaoVoltar.setDisable(preso || !historico.podeVoltar());
        botaoAvancar.setDisable(preso || !historico.podeAvancar());
        botaoConfiguracoes.setDisable(preso);
    }

    private InicioView menu() {
        InicioView inicio = new InicioView(this::abrirLiquidacao, this::abrirLancadas, this::abrirImpostos);
        Armazenamento dados = armazenamento();
        // Lido de novo a cada volta ao menu, na thread dos dados locais: a janela aparece na hora e as linhas depois.
        dados.executor().execute(() -> {
            Pendencias p = Pendencias.ler(dados, UnidadesConfig.caminhoPadrao());
            Platform.runLater(() -> inicio.pendencias(p, this::abrirLancadasSemNp, this::abrirImpostosDa));
        });
        return inicio;
    }

    void abrirLancadasSemNp() {
        abrirLancadas();
        lancadas.filtrar(DhsLancadasView.Filtro.SEM_NP);
    }

    void abrirImpostosDa(Unidade u) {
        abrirImpostos();
        impostos.selecionar(u);
    }

    /**
     * Um único executor (uma sessão do Chrome por vez) para a Liquidação e os Impostos: cada tarefa diz com que
     * permissões roda, e trocar de automação fecha a sessão anterior antes de abrir a nova.
     */
    private ExecutorSiafi executor() {
        if (executor == null) {
            executor = new ExecutorSiafi(permissoes -> ExecutorSiafi.sessaoReal(ChromeLauncher.PORTA_PADRAO,
                    limiteDaSessao(permissoes), permissoes), DhPermissions.padrao());
        }
        return executor;
    }

    /** Os Impostos esperam até 30 s por passo (telas mais lentas); a Liquidação, 15 s. */
    static Duration limiteDaSessao(br.tesouraria.siafi.core.navegacao.Permissions p) {
        boolean impostos = p == ImpostosPermissions.padrao() || p == ImpostosPermissions.darf()
                || (p != null && (p.equals(ImpostosPermissions.padrao()) || p.equals(ImpostosPermissions.darf())));
        return Duration.ofSeconds(impostos ? 30 : 15);
    }

    /** Abre os Impostos; se já foram abertos antes, volta a eles como estavam (cartões e conexão intactos). */
    void abrirImpostos() {
        historico.ir(Historico.Tela.IMPOSTOS);
        exibirImpostos();
    }

    private void exibirImpostos() {
        if (impostos == null) {
            UnidadesImpostos dasUnidades = unidades();
            impostos = new ImpostosView(dasUnidades, dialogoImpostos);
            impostos.diaPadrao(preferencias.diaVencimento());
            impostos.aoAbrirConfiguracoes(this::abrirConfiguracoes);
        }
        impostos.atualizar();
        mostrar(impostos);
    }

    /** As unidades e os controladores dos Impostos, os mesmos para a tela Impostos e para as Configurações. */
    private UnidadesImpostos unidades() {
        if (unidades == null) {
            LogErros log = LogErros.padrao();
            dialogoImpostos = new DialogoFx();
            java.nio.file.Path arquivoUnidades = UnidadesConfig.caminhoPadrao();
            EnumMap<Unidade, ImpostosController> controladores = new EnumMap<>(Unidade.class);
            for (Unidade u : Unidade.values()) {
                EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
                acoes.put(Fase.PLANILHA, AcaoPlanilha.real(dialogoImpostos));
                acoes.put(Fase.REINF, AcaoReinf.real(ChromeLauncher.PORTA_PADRAO, dialogoImpostos));
                // o cartão 4 precisa das unidades para reconhecer o CNPJ da guia: só lidas quando ele roda
                acoes.put(Fase.GUIA_NP, AcaoGuia.real(dialogoImpostos, cnpj -> unidades.unidadeDoCnpj(cnpj)));
                ImpostosController controlador = new ImpostosController(
                        new EstadoImpostos(u, arquivoUnidades.getParent()), acoes, executor(),
                        ImpostosPermissions.padrao(), log);
                controlador.permissoesDaFase(Fase.GUIA_NP, ImpostosPermissions.darf());
                controladores.put(u, controlador);
            }
            unidades = new UnidadesImpostos(controladores, UnidadesConfig.carregar(arquivoUnidades), arquivoUnidades);
        }
        return unidades;
    }

    /** As Configurações; se já foram abertas, voltam como estavam (o que foi digitado continua lá). */
    void abrirConfiguracoes() {
        historico.ir(Historico.Tela.CONFIGURACOES);
        exibirConfiguracoes();
    }

    private void exibirConfiguracoes() {
        if (configuracoes == null) {
            Armazenamento dados = armazenamento();
            configuracoes = new ConfiguracoesView(unidades(), preferencias, ArquivosDeFeriados.padrao(), dia -> {
                if (impostos != null) {
                    impostos.diaPadrao(dia);
                }
            });
            configuracoes.habilitarBackup(transferencia(dados), arquivosDeBackup(), dados.executor(), Platform::runLater);
            if (avisoDoBanco != null) {
                configuracoes.backup().avisar(avisoDoBanco);
            }
        }
        configuracoes.atualizar();
        mostrar(configuracoes);
    }

    ConfiguracoesView configuracoes() {
        return configuracoes;
    }

    ImpostosView impostos() {
        return impostos;
    }

    /** Os dados locais abrem uma vez, na primeira vez que alguma tela precisa deles. */
    private Armazenamento armazenamento() {
        if (armazenamento == null) {
            armazenamento = Armazenamento.abrir(SqliteDatabase.caminhoPadrao(), mensagem -> Platform.runLater(() -> {
                avisoDoBanco = mensagem;
                if (fluxo != null) {
                    fluxo.avisoRodape(mensagem, br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom.NEUTRO);
                }
                if (lancadas != null) {
                    lancadas.avisar(mensagem);
                }
                if (configuracoes != null) {
                    configuracoes.backup().avisar(mensagem);
                }
            }));
        }
        return armazenamento;
    }

    /** A lista das DHs lançadas: só lê e altera os dados locais, nunca o SIAFI. Sempre recarregada ao abrir. */
    void abrirLancadas() {
        historico.ir(Historico.Tela.LANCADAS);
        exibirLancadas();
    }

    private void exibirLancadas() {
        Armazenamento dados = armazenamento();
        lancadas = new DhsLancadasView(dados, dados, dados.executor(), Platform::runLater);
        lancadas.habilitarCatalogo(catalogo(dados));
        if (avisoDoBanco != null) {
            lancadas.avisar(avisoDoBanco);
        }
        lancadas.atualizar();
        mostrar(lancadas);
    }

    private static BackupPanel.Transferencia transferencia(Armazenamento dados) {
        return new BackupPanel.Transferencia() {
            @Override
            public void exportar(java.nio.file.Path destino) {
                dados.exportar(destino);
            }

            @Override
            public br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao comparar(java.nio.file.Path origem) {
                return dados.compararImportacao(origem);
            }

            @Override
            public java.nio.file.Path importar(java.nio.file.Path origem) {
                return dados.importar(origem);
            }
        };
    }

    private BackupPanel.Arquivos arquivosDeBackup() {
        return new BackupPanel.Arquivos() {
            @Override
            public java.nio.file.Path paraSalvar(String nomeSugerido) {
                javafx.stage.FileChooser escolha = escolhaDeBanco("Exportar dados");
                escolha.setInitialFileName(nomeSugerido);
                java.io.File arquivo = escolha.showSaveDialog(palco);
                return arquivo == null ? null : arquivo.toPath();
            }

            @Override
            public java.nio.file.Path paraAbrir() {
                java.io.File arquivo = escolhaDeBanco("Importar dados").showOpenDialog(palco);
                return arquivo == null ? null : arquivo.toPath();
            }
        };
    }

    /**
     * O quadro do catálogo de NPs, criado uma vez (uma varredura em andamento continua ao sair e voltar à tela). As
     * unidades vêm do arquivo das unidades dos Impostos, relido a cada atualização.
     */
    private br.tesouraria.siafi.app.ui.lancadas.CatalogoNpPanel catalogo(Armazenamento dados) {
        if (catalogoNp == null) {
            br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository repositorio = dados.catalogoEmOutraThread();
            catalogoNp = new br.tesouraria.siafi.app.ui.lancadas.CatalogoNpPanel(
                    new br.tesouraria.siafi.app.ui.lancadas.AtualizacaoCatalogo(executor(), repositorio),
                    () -> alvosDoCatalogo(UnidadesConfig.carregar(UnidadesConfig.caminhoPadrao())), repositorio::todas,
                    tarefa -> new Thread(tarefa, "catalogo-np").start(), Platform::runLater);
        }
        return catalogoNp;
    }

    /** Matriz e Secundária com a UG definida; sem nenhuma, a UG em que o SIAFI está. */
    static java.util.List<br.tesouraria.siafi.app.ui.lancadas.AtualizacaoCatalogo.Alvo> alvosDoCatalogo(UnidadesConfig config) {
        java.util.List<br.tesouraria.siafi.app.ui.lancadas.AtualizacaoCatalogo.Alvo> alvos = new java.util.ArrayList<>();
        for (Unidade u : Unidade.values()) {
            String ug = config.dados(u).ug();
            if (ug != null && !ug.isBlank()) {
                alvos.add(new br.tesouraria.siafi.app.ui.lancadas.AtualizacaoCatalogo.Alvo(u.rotulo(), ug.strip()));
            }
        }
        if (alvos.isEmpty()) {
            alvos.add(new br.tesouraria.siafi.app.ui.lancadas.AtualizacaoCatalogo.Alvo("Unidade atual", ""));
        }
        return java.util.List.copyOf(alvos);
    }

    private static javafx.stage.FileChooser escolhaDeBanco(String titulo) {
        javafx.stage.FileChooser escolha = new javafx.stage.FileChooser();
        escolha.setTitle(titulo);
        escolha.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Dados da ferramenta (*.db)", "*.db"));
        return escolha;
    }

    DhsLancadasView lancadas() {
        return lancadas;
    }

    LiquidacaoPane fluxo() {
        return fluxo;
    }

    javafx.scene.control.Button botaoConfiguracoes() {
        return botaoConfiguracoes;
    }

    javafx.scene.control.Button botaoVoltar() {
        return botaoVoltar;
    }

    javafx.scene.control.Button botaoAvancar() {
        return botaoAvancar;
    }

    BarraConexao barra() {
        return barra;
    }

    StackPane conteudo() {
        return conteudo;
    }

    private void mostrar(Node novo) {
        atualizarSetas();
        conteudo.getChildren().setAll(novo);
        Movimento.deslizarEAparecer(novo, () -> { });
    }

    private void encerrar() {
        if (armazenamento != null) {
            armazenamento.close();
        }
        if (executor != null) {
            executor.close();
        }
        sair();
    }

    private static void sair() {
        Platform.exit();
        System.exit(0);
    }
}
