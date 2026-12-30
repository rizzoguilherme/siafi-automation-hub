package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.impostos.ui.AcaoFase;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Situacao;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;

import br.tesouraria.siafi.impostos.conferencia.Andamento;
import br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida;
import br.tesouraria.siafi.impostos.conferencia.LeituraNp;
import br.tesouraria.siafi.impostos.conferencia.ProgressoConferencia;
import br.tesouraria.siafi.impostos.planilha.CodigoNP;
import br.tesouraria.siafi.impostos.planilha.Lancamento;
import br.tesouraria.siafi.impostos.Periodos.Periodo;
import javafx.scene.Group;
import javafx.scene.Scene;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ImpostosViewTest {
    private final ExecutorSiafi executor = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
        public Navegador navegador() { return null; }
        public boolean viva() { return true; }
        public void close() { }
    });
    private final EstadoImpostos estado = new EstadoImpostos(Unidade.MATRIZ);
    private final EstadoImpostos estadoSec = new EstadoImpostos(Unidade.SECUNDARIA);
    private UnidadesImpostos unidades;
    private final AtomicLong relogio = new AtomicLong(1_000_000L);
    private final DialogoFx dialogo = new DialogoFx();
    @TempDir Path pasta;
    private ImpostosController controladorMatriz;

    @AfterEach
    void fechar() { executor.close(); }

    private ImpostosView tela(AcaoFase planilha, Path arquivo) throws Exception {
        return telaCom(planilha, extensao -> arquivo);
    }

    private ImpostosView telaCom(AcaoFase planilha, java.util.function.Function<String, Path> seletor) throws Exception {
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.PLANILHA, planilha);
        return telaComAcoes(acoes, seletor);
    }

    private ImpostosView telaComAcoes(EnumMap<Fase, AcaoFase> acoes, java.util.function.Function<String, Path> seletor) throws Exception {
        return telaComAcoes(acoes, seletor, ImpostosViewTest::naTelaEsperando);
    }

    /** Como no app, só a thread do JavaFX mexe na tela; quem pediu espera, e o teste já lê a tela atualizada. */
    private static void naTelaEsperando(Runnable tarefa) {
        if (javafx.application.Platform.isFxApplicationThread()) {
            tarefa.run();
            return;
        }
        try {
            FxTeste.naThread(() -> { tarefa.run(); return null; });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code naTela}: os testes da caixa usam a thread do JavaFX de verdade (o fluxo pede de outra thread). */
    private ImpostosView telaComAcoes(EnumMap<Fase, AcaoFase> acoes, java.util.function.Function<String, Path> seletor,
                                      java.util.concurrent.Executor naTela) throws Exception {
        EnumMap<Unidade, ImpostosController> controladores = new EnumMap<>(Unidade.class);
        controladores.put(Unidade.MATRIZ, new ImpostosController(estado, acoes, executor));
        controladorMatriz = controladores.get(Unidade.MATRIZ);
        controladores.put(Unidade.SECUNDARIA, new ImpostosController(estadoSec, acoes, executor));
        unidades = new UnidadesImpostos(controladores, UnidadesConfig.carregar(null), pasta.resolve("unidades.properties"));
        return FxTeste.naThread(() -> new ImpostosView(unidades, dialogo, naTela, seletor, relogio::get));
    }


    @Test
    void seletorTrocaOsCartoesSemPerderOAndamento() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estado.iniciar(Fase.PLANILHA);
        estado.andamentoDaPlanilha(relogio::get).total(3);
        estado.parou(Fase.PLANILHA, "GERCOMP", "Pesquisar", "ER0001");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        String antes = FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).rotuloTexto().getText());
        CartaoImpostos cartaoMatriz = tela.cartao(Fase.PLANILHA);
        assertTrue(antes.contains("Parou"), antes);
        FxTeste.naThread(() -> { tela.painelUnidade().botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals(Unidade.SECUNDARIA, tela.painelUnidade().selecionada());
        assertFalse(cartaoMatriz == tela.cartao(Fase.PLANILHA), "outros cartões");
        assertFalse(FxTeste.naThread(() -> cartaoMatriz.getParent().isVisible()));
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).getParent().isVisible() && tela.cartao(Fase.PLANILHA).getParent().isManaged()));
        assertEquals(Situacao.PENDENTE, estadoSec.situacao(Fase.PLANILHA));
        FxTeste.naThread(() -> { tela.painelUnidade().botaoUnidade(Unidade.MATRIZ).fire(); return null; });
        assertTrue(cartaoMatriz == tela.cartao(Fase.PLANILHA));
        assertEquals(antes, FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).rotuloTexto().getText()));
        assertEquals(3, estado.andamentoPlanilha().total());
        assertEquals(4, tela.cartoes(Unidade.SECUNDARIA).size());
    }

    @Test
    void cartoesDaSecundariaFicamBloqueadosEnquantoAMatrizExecuta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.painelUnidade().botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().isDisable()));
        estado.iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().isDisable()));
        assertTrue(FxTeste.naThread(() -> tela.painelUnidade().aplicar().isDisable()));
    }

    @Test
    void reinfDaSecundariaUsaOCnpjDaSecundaria() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        List<DadosUnidade> vistos = new ArrayList<>();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> vistos.add(e.dados()));
        ImpostosView tela = telaComAcoes(acoes, x -> Path.of("planilha.xlsx"));
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        estadoSec.dados(new DadosUnidade("45997418000153", "", "08/2026"));
        estadoSec.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.painelUnidade().botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botao().fire(); return null; });
        for (int i = 0; i < 100 && estadoSec.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertEquals(List.of(new DadosUnidade("45997418000153", "", "08/2026")), vistos);
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.REINF));
    }

    private static void controles(Node no, List<ButtonBase> lista) {
        if (no instanceof ButtonBase b) lista.add(b);
        if (no instanceof javafx.scene.control.ScrollPane sp && sp.getContent() != null) controles(sp.getContent(), lista);
        if (no instanceof javafx.scene.control.TitledPane tp && tp.getContent() != null) controles(tp.getContent(), lista);
        if (no instanceof Parent p) p.getChildrenUnmodifiable().forEach(f -> controles(f, lista));
    }

    @Test
    void mostraOsQuatroCartoesEsoOPrimeiroAbre() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        String textos = FxTeste.naThread(() -> FxTeste.textos(tela));
        for (String titulo : List.of("1. Conferir a planilha", "2. EFD-Reinf", "3. DCTFWeb (feito por você)", "4. Pagamento da DARF")) {
            assertTrue(textos.contains(titulo), titulo);
        }
        assertEquals(4, tela.cartoes().size());
        // sem planilha escolhida o botão do cartão 1 fica travado; os demais ficam livres (fora de ordem pede confirmação)
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().isDisable()));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.REINF).botao().isDisable()));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botao().isDisable()));
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.REINF).rotuloRecomendado().getText())
                .contains("Recomendado: conclua o cartão anterior"));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.REINF).rotuloTexto().getText())
                .contains("Recomendado"), "a recomendação tem linha própria, perto do título");
    }

    @Test
    void escolherPlanilhaHabilitaOCartaoEIniciarRodaAAcao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        List<Integer> dias = new ArrayList<>();
        ImpostosView tela = tela((e, in, nav) -> dias.add(in.diaVencimento()), Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().isDisable()));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertEquals(List.of(22), dias);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
        assertEquals("Refazer", FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().getText()));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.REINF).botao().isDisable()), "o cartão 2 abriu");
    }

    @Test
    void paradaApareceNoCartaoComTelaPassoERespostaDoSiafi() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> {
            throw new ParadaNoSiafiException("GERCOMP, passo Pesquisar.", "ER0001 inválido");
        }, Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        String texto = FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).rotuloTexto().getText());
        // parou antes de qualquer passo: o motivo vai no texto; a resposta do SIAFI fica nos detalhes técnicos
        assertTrue(texto.contains("Parou") && texto.contains("GERCOMP, passo Pesquisar."), texto);
        String detalhes = FxTeste.naThread(() -> FxTeste.textos(tela.cartao(Fase.PLANILHA).detalhesTecnicos().getContent()));
        assertTrue(detalhes.contains("ER0001 inválido"), detalhes);
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).rotuloTexto().getStyleClass()).contains("estado-parou"));
    }

    @Test
    void nenhumControleTemRotuloQueRegistraVerificaOuEnvia() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, null);
        List<ButtonBase> botoes = FxTeste.naThread(() -> {
            List<ButtonBase> lista = new ArrayList<>();
            controles(tela, lista);
            return lista;
        });
        assertTrue(botoes.size() >= 5);
        for (ButtonBase b : botoes) {
            String rotulo = Texto.normalizar(FxTeste.naThread(b::getText) == null ? "" : b.getText());
            for (String proibido : List.of("REGISTRAR", "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "CONCLUIR E ENVIAR",
                    "DESCARTAR")) {
                assertFalse(rotulo.contains(proibido), "controle proibido: " + b.getText());
            }
        }
    }

    // ---- cartão Planilha: andamento ao vivo e continuar/recomeçar ----

    private static NpLida np(int n, NpLida.Situacao s, String motivo) {
        return new NpLida(n, 2026, "FORNECEDOR " + n, 123456L * n, s, motivo);
    }

    private static <T extends javafx.scene.Node> List<T> achar(javafx.scene.Node raiz, String seletor, Class<T> tipo) {
        raiz.applyCss();
        return raiz.lookupAll(seletor).stream().filter(tipo::isInstance).map(tipo::cast).toList();
    }

    @Test
    void barraEEtapaAcompanhamOsEventos() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PlanilhaPanel painel = FxTeste.naThread(() -> new PlanilhaPanel(estado, relogio::get));
        Andamento a = estado.andamentoDaPlanilha(relogio::get);
        a.etapa("Lendo o GERCOMP");
        a.total(4);
        a.npLida(np(1, NpLida.Situacao.CONFERE, ""));
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertEquals(0.25, FxTeste.naThread(() -> painel.barra().getProgress()), 1e-9);
        assertTrue(FxTeste.naThread(() -> painel.rotuloEtapa().getText()).contains("Lendo o GERCOMP"));
        a.npLida(np(2, NpLida.Situacao.CONFERE, ""));
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertEquals(0.5, FxTeste.naThread(() -> painel.barra().getProgress()), 1e-9);
    }

    @Test
    void tabelaGanhaUmaLinhaPorNpEDivergenciaFicaDestacada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PlanilhaPanel painel = FxTeste.naThread(() -> new PlanilhaPanel(estado, relogio::get));
        Andamento a = estado.andamentoDaPlanilha(relogio::get);
        a.total(3);
        a.npLida(np(1, NpLida.Situacao.CONFERE, ""));
        a.npLida(np(2, NpLida.Situacao.DIVERGE, "valor diferente da planilha"));
        a.npLida(np(3, NpLida.Situacao.OUTRO_ANO, "NP de 2025"));
        assertEquals(List.of("Nota de pagamento", "Ano", "Favorecido", "Valor", "Situação", "Motivo"), FxTeste.naThread(() ->
                painel.tabela().getColumns().stream().map(c -> c.getText()).toList()));
        List<String> classes = FxTeste.naThread(() -> {
            painel.atualizar();
            painel.setPrefWidth(900);
            Scene cena = new Scene(new Group(painel));
            br.tesouraria.siafi.app.ui.tema.Tema.aplicar(cena);
            cena.getRoot().applyCss();
            cena.getRoot().layout();
            List<String> r = new ArrayList<>();
            for (var no : painel.tabela().lookupAll(".table-row-cell")) {
                if (no instanceof javafx.scene.control.TableRow<?> linha && linha.getItem() != null) {
                    r.add(linha.getStyleClass().contains("celula-diferente") ? "D" : "-");
                }
            }
            return r;
        });
        assertEquals(3, FxTeste.naThread(() -> painel.tabela().getItems().size()));
        assertEquals(List.of("-", "D", "D"), classes);
        assertEquals("2.469,12", PlanilhaPanel.moeda(246_912L));
        assertEquals("0,05", PlanilhaPanel.moeda(5L));
    }

    @Test
    void painelMostraMediaEEstimativa() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PlanilhaPanel painel = FxTeste.naThread(() -> new PlanilhaPanel(estado, relogio::get));
        Andamento a = estado.andamentoDaPlanilha(relogio::get);
        a.total(5);
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> painel.rotuloContagem().getText()).contains("média"), "sem NP lida ainda");
        for (int i = 1; i <= 3; i++) {
            a.npLida(np(i, NpLida.Situacao.CONFERE, ""));
            a.tempoNp(i, 14_000, java.util.Map.of());
        }
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        String t = FxTeste.naThread(() -> painel.rotuloContagem().getText());
        assertTrue(t.contains("3 de 5 notas de pagamento") && t.contains("média 14 s por nota") && t.contains("faltam ~30 s"), t);
    }

    @Test
    void esperaLongaMostraHaNSegundos() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PlanilhaPanel painel = FxTeste.naThread(() -> new PlanilhaPanel(estado, relogio::get));
        estado.iniciar(Fase.PLANILHA);
        Andamento a = estado.andamentoDaPlanilha(relogio::get);
        a.etapa("Lendo a NP 5");
        relogio.addAndGet(9_000);
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> painel.rotuloEtapa().getText()).contains("aguardando o SIAFI"));
        relogio.addAndGet(16_000);
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> painel.rotuloEtapa().getText()).contains("aguardando o SIAFI há 25 s"));
    }

    @Test
    void naParadaAparecemContinuarERecomecarEIniciarSome() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path planilha = pasta.resolve("p.xlsx");
        ImpostosView tela = tela(paraNaSegundaNp(), planilha);
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        // a conferência real grava o arquivo a cada NP lida; o simulado não, então grava-se aqui
        ProgressoConferencia.gravar(planilha, chave(), List.of(leitura()));
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertTrue(FxTeste.naThread(() -> c.botaoContinuar().getText()).contains("Continuar de onde parou"));
        assertTrue(FxTeste.naThread(() -> c.botaoContinuar().getText()).contains("1 já lida"));
        assertEquals("Recomeçar do zero", FxTeste.naThread(() -> c.botaoRecomecar().getText()));
        assertTrue(FxTeste.naThread(() -> c.botaoContinuar().isVisible() && c.botaoRecomecar().isVisible()));
        assertFalse(FxTeste.naThread(() -> c.botao().isVisible() || c.botao().isManaged()), "Iniciar some");
        assertEquals(1, FxTeste.naThread(() -> c.painel().tabela().getItems().size()));
    }

    @Test
    void paradaSemArquivoDeProgressoOfereceContinuarParaPesquisarDeNovo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path planilha = pasta.resolve("p.xlsx");
        ImpostosView tela = tela(paraNaSegundaNp(), planilha);
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertEquals(1, FxTeste.naThread(() -> c.painel().lidasNaMemoria()), "há leitura só em memória");
        // parou com erro, mesmo sem progresso em disco: Continuar força a tentar de novo (leitura em memória não vale)
        assertTrue(FxTeste.naThread(() -> c.botaoContinuar().isVisible() && c.botaoRecomecar().isVisible()));
        assertEquals("Continuar (pesquisar de novo)", FxTeste.naThread(() -> c.botaoContinuar().getText()));
        assertFalse(FxTeste.naThread(() -> c.botao().isVisible() || c.botao().isManaged()), "Iniciar some");
    }

    @Test
    void trocarDePlanilhaDepoisDeUmaParadaNaoCarregaAsLeiturasDaOutra() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path a = pasta.resolve("a.xlsx");
        Path b = pasta.resolve("b.xlsx");
        ProgressoConferencia.gravar(a, chave(), List.of(leitura()));
        Path[] escolhida = {a};
        ImpostosView tela = telaCom(paraNaSegundaNp(), extensao -> escolhida[0]);
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botaoContinuar().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> c.botaoContinuar().isVisible()), "mesma planilha: continua");
        escolhida[0] = b;
        FxTeste.naThread(() -> { c.escolher().fire(); return null; });
        assertEquals(Situacao.PAROU, estado.situacao(Fase.PLANILHA));
        // a planilha nova não tem progresso: continua oferecido, mas sem contar as lidas da outra
        assertEquals("Continuar (pesquisar de novo)", FxTeste.naThread(() -> c.botaoContinuar().getText()));
    }

    @Test
    void avisoDeDescarteFicaVisivelEmDestaqueDepoisDoFimDaExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> {
            Andamento an = estado.andamentoDaPlanilha(relogio::get);
            an.aviso("Descartei o progresso anterior: o período mudou desde a última conferência");
            an.etapa("Lendo a NP 1");
            an.total(1);
            an.npLida(np(1, NpLida.Situacao.CONFERE, ""));
            an.etapa("Gravando a planilha conferida.");
        }, Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        PlanilhaPanel painel = tela.cartao(Fase.PLANILHA).painel();
        assertTrue(FxTeste.naThread(() -> painel.rotuloAvisos().getText()).contains("Descartei o progresso anterior"));
        assertTrue(FxTeste.naThread(() -> painel.rotuloAvisos().isVisible() && painel.rotuloAvisos().isManaged()));
        assertTrue(FxTeste.naThread(() -> painel.rotuloAvisos().getStyleClass().contains("estado-aviso")));
    }

    private AcaoFase paraNaSegundaNp() {
        return (e, in, nav) -> {
            Andamento a = estado.andamentoDaPlanilha(relogio::get);
            a.total(3);
            a.npLida(np(1, NpLida.Situacao.CONFERE, ""));
            throw new ParadaNoSiafiException("Consulta da NP 2", "ER0001 inválido");
        };
    }

    @Test
    void continuarChamaOControladorComRetomar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        List<Boolean> retomadas = new ArrayList<>();
        AtomicInteger chamadas = new AtomicInteger();
        ImpostosView tela = tela((e, in, nav) -> {
            retomadas.add(in.retomar());
            if (chamadas.incrementAndGet() == 1) throw new ParadaNoSiafiException("Consulta da NP 2", "ER0001");
            estado.andamentoDaPlanilha(relogio::get).total(1);
        }, Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        // sem nenhuma NP lida e sem arquivo, o cartão volta a oferecer Iniciar; com o arquivo, oferece continuar
        Path planilha = pasta.resolve("p.xlsx");
        ProgressoConferencia.gravar(planilha, chave(), List.of(leitura()));
        ImpostosView tela2 = tela((e, in, nav) -> retomadas.add(in.retomar()), planilha);
        FxTeste.naThread(() -> { tela2.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela2.cartao(Fase.PLANILHA).botaoContinuar().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
        assertEquals(List.of(false, true), retomadas);
    }

    @Test
    void recomecarDoZeroApagaOArquivoEVoltaAoIniciar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path planilha = pasta.resolve("p.xlsx");
        ProgressoConferencia.gravar(planilha, chave(), List.of(leitura()));
        ImpostosView tela = tela((e, in, nav) -> { }, planilha);
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertTrue(FxTeste.naThread(() -> c.botaoRecomecar().isVisible()));
        FxTeste.naThread(() -> { c.botaoRecomecar().fire(); return null; });
        assertFalse(ProgressoConferencia.existe(planilha));
        assertFalse(FxTeste.naThread(() -> c.botaoContinuar().isVisible() || c.botaoRecomecar().isVisible()));
        assertTrue(FxTeste.naThread(() -> c.botao().isVisible() && c.botao().isManaged()));
        assertEquals("Iniciar", FxTeste.naThread(() -> c.botao().getText()));
    }

    private void responder(ImpostosView tela, int botao) throws Exception {
        FxTeste.naThread(() -> { tela.painelAviso().botoes().get(botao).fire(); return null; });
    }

    @Test
    void iniciarCartao2ForaDeOrdemPedeConfirmacaoECancelarNaoExecuta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger reinf = new AtomicInteger();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> reinf.incrementAndGet());
        ImpostosView tela = telaComAcoes(acoes, ext -> null);
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botao().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.painelAviso().aberto()), "pergunta aberta");
        String texto = FxTeste.naThread(() -> FxTeste.textos(tela.painelAviso()));
        assertTrue(texto.contains("O cartão 1 não foi concluído nesta sessão.") && texto.contains("cartão 2 mesmo assim"), texto);
        assertEquals(List.of("Executar mesmo assim", "Cancelar"),
                FxTeste.naThread(() -> tela.painelAviso().botoes().stream().map(b -> b.getText()).toList()));
        responder(tela, 1); // Cancelar
        assertEquals(0, reinf.get());
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.REINF));
    }

    @Test
    void executarMesmoAssimExecutaUmaVezMesmoComDoisCliques() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger reinf = new AtomicInteger();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> reinf.incrementAndGet());
        ImpostosView tela = telaComAcoes(acoes, ext -> null);
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botao().fire(); tela.cartao(Fase.REINF).botao().fire(); return null; });
        assertEquals(1, FxTeste.naThread(() -> tela.painelAviso().botoes().size() > 0 ? 1 : 0), "uma só pergunta");
        responder(tela, 0); // Executar mesmo assim
        for (int i = 0; i < 100 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()), "o 2º clique não enfileirou outra pergunta");
        assertEquals(1, reinf.get());
        // resolvida a pergunta, um novo clique volta a perguntar
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botao().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.painelAviso().aberto()));
        responder(tela, 1);
    }

    @Test
    void naOrdemCertaIniciaDiretoSemPerguntar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger n = new AtomicInteger();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.PLANILHA, (e, in, nav) -> n.incrementAndGet());
        ImpostosView tela = telaComAcoes(acoes, ext -> Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()));
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertEquals(1, n.get());
    }

    @Test
    void escolherPlanilhaConferidaMostraONomeERecusaComMensagem() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path semAba = pasta.resolve("sem-aba.xlsx");
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(); var out = java.nio.file.Files.newOutputStream(semAba)) {
            wb.createSheet("Planilha1");
            wb.write(out);
        }
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), ext -> semAba);
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botaoPlanilhaConferida().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.painelAviso().aberto()), "recusada: mensagem no painel");
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(tela.painelAviso())).contains("aba Reinf"));
        assertTrue(estado.planilhaConferida().isEmpty());
        responder(tela, 0); // OK
    }

    @Test
    void cartao4PedeOPdfQuandoNaoHaGuia() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), ext -> Path.of("guia-2026.pdf"));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botaoGuia4().isDisable()));
        FxTeste.naThread(() -> { tela.cartao(Fase.GUIA_NP).botaoGuia4().fire(); return null; });
        assertEquals(Path.of("guia-2026.pdf"), estado.guiaPdf().orElseThrow());
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(tela.cartao(Fase.GUIA_NP))).contains("guia-2026.pdf"));
    }

    @Test
    void botaoInterromperSoApareceEmAndamentoEMudaDeTexto() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, pasta.resolve("p.xlsx"));
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertFalse(FxTeste.naThread(() -> c.botaoInterromper().isVisible()), "pendente: escondido");
        estado.iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> c.botaoInterromper().isVisible() && c.botaoInterromper().isManaged()));
        assertEquals("Interromper", FxTeste.naThread(() -> c.botaoInterromper().getText()));
        FxTeste.naThread(() -> { c.botaoInterromper().fire(); return null; });
        assertTrue(estado.interrompida());
        assertTrue(FxTeste.naThread(() -> c.botaoInterromper().getText()).startsWith("Interrompendo"));
        assertTrue(FxTeste.naThread(() -> c.botaoInterromper().isDisable()));
        estado.parou(Fase.PLANILHA, "t", "p", "m");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> c.botaoInterromper().isVisible()), "parou: escondido");
    }

    @Test
    void recomecarDoZeroLimpaATabelaNaHora() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path planilha = pasta.resolve("p.xlsx");
        ProgressoConferencia.gravar(planilha, chave(), List.of(leitura()));
        ImpostosView tela = tela((e, in, nav) -> { }, planilha);
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        FxTeste.naThread(() -> { c.escolher().fire(); return null; });
        estado.iniciar(Fase.PLANILHA);
        Andamento a = estado.andamentoDaPlanilha(relogio::get);
        a.total(3);
        a.etapa("Lendo a NP 3 (3 de 3).");
        a.aviso("Descartei o progresso anterior: x");
        a.npLida(np(1, NpLida.Situacao.CONFERE, ""));
        a.npLida(np(2, NpLida.Situacao.DIVERGE, "valor"));
        estado.parou(Fase.PLANILHA, "t", "p", "m");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertEquals(2, FxTeste.naThread(() -> c.painel().tabela().getItems().size()));
        FxTeste.naThread(() -> { c.botaoRecomecar().fire(); return null; });
        assertEquals(0, FxTeste.naThread(() -> c.painel().tabela().getItems().size()), "tabela vazia já no 1º clique");
        assertEquals("", FxTeste.naThread(() -> c.painel().rotuloAvisos().getText()));
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.PLANILHA));
        assertEquals("Iniciar", FxTeste.naThread(() -> c.botao().getText()));
    }

    @Test
    void comProgressoEmDiscoOCartaoPendenteJaOferecaContinuar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Path planilha = pasta.resolve("p.xlsx");
        ProgressoConferencia.gravar(planilha, chave(), List.of(leitura(), leitura()));
        ImpostosView tela = tela((e, in, nav) -> { }, planilha);
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botao().isVisible()), "antes de escolher: Iniciar");
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.PLANILHA));
        assertEquals("Continuar de onde parou (2 já lidas)", FxTeste.naThread(() -> c.botaoContinuar().getText()));
        assertFalse(FxTeste.naThread(() -> c.botao().isVisible()));
    }

    @Test
    void capturaComTabelaDeTresLinhasEBotoesDeParada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> {
            Andamento a = estado.andamentoDaPlanilha(relogio::get);
            a.etapa("Lendo a nota de pagamento 3 no SIAFI");
            a.total(5);
            a.npLida(np(1, NpLida.Situacao.CONFERE, ""));
            a.npLida(np(2, NpLida.Situacao.DIVERGE, "valor da planilha 1.000,00; do SIAFI 1.234,56"));
            a.npLida(np(3, NpLida.Situacao.CONFERE, ""));
            throw new ParadaNoSiafiException("Consulta da nota de pagamento 4", "ER0001 inválido");
        }, Path.of("planilha.xlsx"));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        FxTeste.naThread(() -> { tela.atualizar(); tela.setPrefSize(960, 900); return null; });
        Path png = Path.of("target", "visual", "janela-impostos.png");
        FxTeste.capturar(tela, png);
        assertTrue(Files.size(png) > 0);
        // os cartões 2 a 4, com a dica de cada um embaixo do título
        for (Fase f : List.of(Fase.REINF, Fase.DCTFWEB, Fase.GUIA_NP)) {
            CartaoImpostos c = FxTeste.naThread(() -> tela.cartao(f));
            FxTeste.naThread(() -> {
                ((javafx.scene.layout.Pane) c.getParent()).getChildren().remove(c);
                c.setPrefWidth(900);
                return null;
            });
            Path foto = Path.of("target", "visual", "cartao-impostos-" + (f.ordinal() + 1) + ".png");
            FxTeste.capturar(c, foto);
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(c)).contains(CartaoImpostos.dica(f)));
        }
    }

    private static ProgressoConferencia.Chave chave() {
        Periodo pag = new Periodo(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30));
        Periodo ven = new Periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        return new ProgressoConferencia.Chave(3L, 22, pag, ven);
    }

    private static LeituraNp leitura() {
        var lanc = new Lancamento(12, 2026, "11222333000181", 123456L, "6147", 2, 5);
        return new LeituraNp(12, 2026, lanc, List.of(new CodigoNP(12, "6147", 1000L, "11222333000181")), List.of(),
                false, false, false, List.of(), List.of(), "11222333000181:123456");
    }

    // ---- passos e a caixa "Agora é com você" dentro do cartão ----

    /** Reinf falso: chega no envio (passo ESPERANDO_VOCE), espera o Continuar e confere o totalizador. */
    private EnumMap<Fase, AcaoFase> reinfQueEsperaOEnvio() {
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> {
            e.avancarPara(Fase.REINF, "preencher", "beneficiário 1 de 1");
            e.avancarPara(Fase.REINF, "enviar", "");
            e.passo(Fase.REINF, "enviar", br.tesouraria.siafi.impostos.ui.EstadoPasso.ESPERANDO_VOCE, "");
            e.aguardarUsuario(Fase.REINF, "Enviar o beneficiário 1 de 1 no Reinf.");
            dialogo.esperarUsuario("Enviar o beneficiário 1 de 1 no Reinf.");
            e.retomar(Fase.REINF);
            e.avancarPara(Fase.REINF, "totalizador", "");
        });
        return acoes;
    }

    private ImpostosView telaComReinfEsperando() throws Exception {
        ImpostosView tela = telaComAcoes(reinfQueEsperaOEnvio(), x -> null, javafx.application.Platform::runLater);
        estado.concluir(Fase.PLANILHA); // na ordem: sem a pergunta "executar fora de ordem"
        FxTeste.naThread(() -> { tela.atualizar(); tela.cartao(Fase.REINF).botao().fire(); return null; });
        for (int i = 0; i < 200 && dialogo.pedido().isEmpty(); i++) Thread.sleep(25);
        assertTrue(dialogo.pedido().isPresent(), "o fluxo pediu o Continuar");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        return tela;
    }

    private static boolean dentroDe(Node no, Node pai) {
        for (Node n = no; n != null; n = n.getParent()) if (n == pai) return true;
        return false;
    }

    private static boolean visivel(Node no) {
        return no.isVisible() && no.isManaged();
    }

    @Test
    void sinalDeQueAOutraUnidadeEsperaOUsuarioAparecePertoDoSeletor() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComReinfEsperando();
        UnidadePanel painel = tela.painelUnidade();
        assertFalse(FxTeste.naThread(() -> painel.esperaOutra().isVisible()), "a unidade que espera é a escolhida: sem sinal");
        FxTeste.naThread(() -> { painel.botaoUnidade(Unidade.SECUNDARIA).fire(); tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> painel.esperaOutra().isVisible() && painel.esperaOutra().isManaged()));
        assertEquals("✋ Matriz espera você", FxTeste.naThread(() -> painel.esperaOutra().getText()));
        FxTeste.naThread(() -> { painel.botaoUnidade(Unidade.MATRIZ).fire(); tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> painel.esperaOutra().isVisible()));
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
        FxTeste.naThread(() -> { painel.botaoUnidade(Unidade.SECUNDARIA).fire(); tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> painel.esperaOutra().isVisible()), "respondido, o sinal some");
    }

    /** Reinf falso com um plano longo no resumo, esperando o "Confere?" inicial. */
    private ImpostosView telaComPlanoEsperando() throws Exception {
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> {
            e.avancarPara(Fase.REINF, "preencher", "");
            e.resumo(Fase.REINF, "PLANO-XYZ Período 09/2026\nBeneficiários: 18\nNaturezas: 17001");
            e.passo(Fase.REINF, "preencher", br.tesouraria.siafi.impostos.ui.EstadoPasso.ESPERANDO_VOCE, "");
            e.aguardarUsuario(Fase.REINF, "Confere? Clique em Continuar para começar.");
            dialogo.esperarUsuario("Confere? Clique em Continuar para começar.");
            e.retomar(Fase.REINF);
        });
        ImpostosView tela = telaComAcoes(acoes, x -> null, javafx.application.Platform::runLater);
        estado.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); tela.cartao(Fase.REINF).botao().fire(); return null; });
        for (int i = 0; i < 200 && dialogo.pedido().isEmpty(); i++) Thread.sleep(25);
        assertTrue(dialogo.pedido().isPresent());
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        return tela;
    }

    @Test
    void caixaMostraSoOPedidoEOPlanoApareceUmaVezNoResumo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComPlanoEsperando();
        CartaoImpostos c = tela.cartao(Fase.REINF);
        assertEquals("Confere? Clique em Continuar para começar.",
                FxTeste.naThread(() -> c.caixa().rotuloTexto().getText()));
        assertFalse(FxTeste.naThread(() -> c.rotuloTexto().getText()).contains("PLANO-XYZ"),
                "a situação não carrega o resumo");
        String todo = FxTeste.naThread(() -> FxTeste.textos(c));
        assertEquals(1, todo.split("PLANO-XYZ", -1).length - 1, "o plano aparece uma só vez no cartão");
        TitledPane resumo = c.painelResumo();
        assertEquals("Resumo e histórico", resumo.getText());
        assertTrue(FxTeste.naThread(() -> resumo.isExpanded() && visivel(resumo)));
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(resumo.getContent())).contains("PLANO-XYZ"));
        // ordem: situação, passos, caixa, resumo
        List<Node> filhos = FxTeste.naThread(() -> List.copyOf(c.corpo().getChildren()));
        int iTexto = filhos.indexOf(c.rotuloTexto());
        int iPassos = filhos.indexOf(c.painelPassos());
        int iCaixa = filhos.indexOf(c.caixa());
        int iResumo = filhos.indexOf(resumo);
        assertTrue(iTexto >= 0 && iTexto < iPassos && iPassos < iCaixa && iCaixa < iResumo, filhos.toString());
        FxTeste.naThread(() -> { c.caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
    }

    @Test
    void caixaAparecePeloPassoEsperandoVoceEFicaDentroDoCartao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComReinfEsperando();
        CartaoImpostos c = tela.cartao(Fase.REINF);
        assertTrue(FxTeste.naThread(() -> visivel(c.caixa())));
        assertTrue(FxTeste.naThread(() -> dentroDe(c.caixa(), c)), "a caixa é do cartão, não cobre a janela");
        assertEquals(List.of("Continuar", "Cancelar"),
                FxTeste.naThread(() -> c.caixa().botoes().stream().map(b -> b.getText()).toList()));
        assertTrue(FxTeste.naThread(() -> c.caixa().rotuloTexto().getText()).contains("Enviar o beneficiário 1 de 1"));
        assertTrue(FxTeste.naThread(() -> c.painelPassos().linhas().stream()
                .anyMatch(l -> l.getText().startsWith("✋") && l.getStyleClass().contains("passo-voce"))));
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()), "nada cobre a janela");
        FxTeste.naThread(() -> { c.caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
    }

    @Test
    void caixaSomeQuandoOPassoAvanca() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        CartaoImpostos c = tela.cartao(Fase.REINF);
        // o captcha: a Receita avisa e o passo fica ESPERANDO_VOCE, mas não há botão a clicar (sem pedido)
        estado.iniciar(Fase.REINF);
        estado.avancarPara(Fase.REINF, "representar", "");
        estado.passo(Fase.REINF, "captcha", br.tesouraria.siafi.impostos.ui.EstadoPasso.ESPERANDO_VOCE,
                "Resolva o captcha na tela da Receita");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> c.painelPassos().linhas().stream().anyMatch(l -> l.getText().startsWith("✋")
                && l.getText().contains("Resolva o captcha na tela da Receita") && l.getStyleClass().contains("passo-voce"))));
        assertFalse(FxTeste.naThread(() -> visivel(c.caixa())), "sem pedido, nada para clicar");
        // a ferramenta chega na aba do Reinf: o aviso do captcha some
        estado.avancarPara(Fase.REINF, "abrir", "");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> c.painelPassos().linhas().stream()
                .anyMatch(l -> l.getText().startsWith("✋") || l.getText().contains("Resolva o captcha"))));
        assertFalse(FxTeste.naThread(() -> visivel(c.caixa())));
    }

    @Test
    void continuarNaCaixaLiberaOFluxo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComReinfEsperando();
        CartaoImpostos c = tela.cartao(Fase.REINF);
        assertTrue(FxTeste.naThread(() -> c.botao().isDisable()), "esperando você, nenhum cartão inicia");
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botao().isDisable()));
        FxTeste.naThread(() -> { c.caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.REINF));
        assertTrue(dialogo.pedido().isEmpty());
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> visivel(c.caixa())), "respondido, a caixa some");
    }

    @Test
    void cancelarNaCaixaParaOCartao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComReinfEsperando();
        CartaoImpostos c = tela.cartao(Fase.REINF);
        FxTeste.naThread(() -> { c.caixa().botoes().get(1).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.PAROU; i++) Thread.sleep(25);
        assertEquals(Situacao.PAROU, estado.situacao(Fase.REINF));
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> c.painelPassos().linhas().stream()
                .anyMatch(l -> l.getText().startsWith("✗") && l.getText().contains("cancelou"))));
    }

    @Test
    void soUmaCaixaPorCartao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        // o cartão 4 ficou esperando o registro (passo ESPERANDO_VOCE) e o Reinf foi refeito: a pergunta é só do Reinf
        estado.passo(Fase.GUIA_NP, "registrar", br.tesouraria.siafi.impostos.ui.EstadoPasso.ESPERANDO_VOCE, "registre você mesmo");
        estado.aguardarUsuario(Fase.GUIA_NP, "registrar");
        ImpostosView tela = telaComReinfEsperando();
        for (Unidade u : Unidade.values()) {
            for (CartaoImpostos c : tela.cartoes(u)) {
                assertTrue(FxTeste.naThread(() -> achar(c, ".caixa-voce", javafx.scene.layout.VBox.class).size()) <= 1,
                        "uma caixa no cartão " + c.fase());
            }
        }
        long visiveis = FxTeste.naThread(() -> tela.cartoes(Unidade.MATRIZ).stream()
                .filter(c -> c.caixa() != null && visivel(c.caixa())).count()
                + tela.cartoes(Unidade.SECUNDARIA).stream().filter(c -> c.caixa() != null && visivel(c.caixa())).count());
        assertEquals(1, visiveis);
        assertTrue(FxTeste.naThread(() -> visivel(tela.cartao(Fase.REINF).caixa())));
        assertTrue(tela.cartao(Fase.DCTFWEB).caixa() == null, "o cartão 3 é manual: sem caixa");
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
    }

    @Test
    void textoDoCartaoNaoTemMaisAgoraESeu() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        estado.resumo(Fase.GUIA_NP, "PDF lido e conferido.");
        estado.passo(Fase.GUIA_NP, "registrar", br.tesouraria.siafi.impostos.ui.EstadoPasso.ESPERANDO_VOCE,
                "confira o rascunho no SIAFI e registre você mesmo");
        estado.aguardarUsuario(Fase.GUIA_NP, "conferir o rascunho na tela do SIAFI e registrar.");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        String texto = FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).rotuloTexto().getText());
        assertFalse(texto.contains("Agora é seu"), texto);
        assertTrue(texto.startsWith("Aguardando você"), texto);
        assertFalse(texto.contains("PDF lido e conferido."), "o resumo fica no painel próprio: " + texto);
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(tela.cartao(Fase.GUIA_NP).painelResumo().getContent()))
                .contains("PDF lido e conferido."));
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).painelPassos().linhas().stream()
                .anyMatch(l -> l.getText().contains("registre você mesmo"))));
    }

    @Test
    void detalhesTecnicosRecolhidosNaParada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> {
            e.avancarPara(Fase.PLANILHA, "gercomp", "");
            throw new ParadaNoSiafiException("GERCOMP, passo Pesquisar.", "ER0001 inválido");
        }, Path.of("planilha.xlsx"));
        CartaoImpostos c = tela.cartao(Fase.PLANILHA);
        assertFalse(FxTeste.naThread(() -> visivel(c.detalhesTecnicos())), "sem parada, sem detalhes");
        FxTeste.naThread(() -> { c.escolher().fire(); c.botao().fire(); return null; });
        for (int i = 0; i < 100 && estado.situacao(Fase.PLANILHA) != Situacao.PAROU; i++) Thread.sleep(50);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> visivel(c.detalhesTecnicos()) && !c.detalhesTecnicos().isExpanded()));
        assertEquals("Detalhes técnicos", FxTeste.naThread(() -> c.detalhesTecnicos().getText()));
        String detalhes = FxTeste.naThread(() -> FxTeste.textos(c.detalhesTecnicos().getContent()));
        assertTrue(detalhes.contains("Tela:") && detalhes.contains("Passo: GERCOMP, passo Pesquisar.")
                && detalhes.contains("O SIAFI respondeu: ER0001 inválido"), detalhes);
        String texto = FxTeste.naThread(() -> c.rotuloTexto().getText());
        assertFalse(texto.contains("ER0001") || texto.contains("Tela:"), texto);
        assertTrue(FxTeste.naThread(() -> c.painelPassos().linhas().stream().anyMatch(l -> l.getText().startsWith("✗")
                && l.getText().contains("GERCOMP, passo Pesquisar.") && l.getStyleClass().contains("passo-erro"))));
        // Recomeçar do zero / Refazer: o cartão pendente não mostra o erro velho
        estado.refazer(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> visivel(c.detalhesTecnicos())));
        assertFalse(FxTeste.naThread(() -> c.painelPassos().linhas().stream().anyMatch(l -> l.getText().startsWith("✗"))));
    }

    @Test
    void nenhumRotuloProibidoNasCaixas() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComReinfEsperando();
        List<String> rotulos = FxTeste.naThread(() -> {
            List<ButtonBase> lista = new ArrayList<>();
            controles(tela, lista);
            return lista.stream().map(b -> b.getText() == null ? "" : b.getText()).toList();
        });
        for (String r : rotulos) {
            String n = Texto.normalizar(r);
            for (String proibido : List.of("REGISTRAR", "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "CONCLUIR E ENVIAR",
                    "DESCARTAR")) {
                assertFalse(n.contains(proibido), "controle proibido: " + r);
            }
        }
        List<String> daCaixa = FxTeste.naThread(() -> tela.cartao(Fase.REINF).caixa().botoes().stream()
                .map(b -> b.getText()).toList());
        assertTrue(List.of("Continuar", "Cancelar", "Sim", "Não").containsAll(daCaixa), daCaixa.toString());
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).caixa().botoes().get(0).fire(); return null; });
        for (int i = 0; i < 200 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(25);
    }

    @Test
    void cartao3ProntoValeSemPdfEDizQueOPdfEOpcional() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        estado.concluir(Fase.PLANILHA);
        estado.concluir(Fase.REINF);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        CartaoImpostos c = tela.cartao(Fase.DCTFWEB);
        String textos = FxTeste.naThread(() -> FxTeste.textos(c));
        assertTrue(textos.contains("PDF da DARF (opcional; pode informar no cartão 4)"), textos);
        assertTrue(FxTeste.naThread(() -> c.botao().isDisable()), "sem os passos marcados");
        FxTeste.naThread(() -> { c.passos().forEach(javafx.scene.control.CheckBox::fire); return null; });
        assertFalse(FxTeste.naThread(() -> c.botao().isDisable()), "os 5 passos bastam; o PDF é opcional");
        FxTeste.naThread(() -> { c.botao().fire(); return null; });
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.DCTFWEB));
        assertTrue(estado.guiaPdf().isEmpty());
    }

    @Test
    void cartao3ComPdfEscolhidoInexistenteNaoLiberaOPronto() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> pasta.resolve("nao-existe.pdf"));
        CartaoImpostos c = tela.cartao(Fase.DCTFWEB);
        FxTeste.naThread(() -> { c.passos().forEach(javafx.scene.control.CheckBox::fire); c.botaoGuia().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> c.botao().isDisable()), "PDF escolhido precisa existir");
    }

    @Test
    void cartao3MantemAsCaixasDeMarcarComOEstiloDosPassos() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        CartaoImpostos c = tela.cartao(Fase.DCTFWEB);
        assertTrue(c.painelPassos() == null, "o cartão 3 é manual: sem lista de passos de fluxo");
        assertFalse(c.passos().isEmpty());
        assertTrue(FxTeste.naThread(() -> c.passos().stream().allMatch(b -> b.getStyleClass().contains("passo-linha"))));
        FxTeste.naThread(() -> { c.passos().get(0).fire(); return null; });
        assertTrue(FxTeste.naThread(() -> c.passos().get(0).getStyleClass().contains("passo-ok")));
        assertTrue(tela.cartao(Fase.PLANILHA).painelPassos() != null && tela.cartao(Fase.PLANILHA).painel() != null,
                "o cartão 1 tem os passos e a tabela");
    }

    // ---- cartão 4: Retornar ao SIAFI (fecha as outras abas do Chrome da ferramenta, com confirmação) ----

    private static List<ButtonBase> botoesComTexto(Node raiz, String texto) {
        List<ButtonBase> lista = new ArrayList<>();
        controles(raiz, lista);
        return lista.stream().filter(b -> texto.equals(b.getText())).toList();
    }

    private ImpostosView telaComRetorno(AtomicInteger chamadas, String resposta) throws Exception {
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null, javafx.application.Platform::runLater);
        controladorMatriz.retornoAoSiafi(nav -> {
            chamadas.incrementAndGet();
            return resposta;
        });
        return tela;
    }

    private static void esperarFx() throws Exception {
        for (int i = 0; i < 3; i++) FxTeste.naThread(() -> null);
    }

    @Test
    void botaoRetornarAoSiafiSoNoCartao4() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        for (CartaoImpostos c : tela.cartoes()) {
            int n = FxTeste.naThread(() -> botoesComTexto(c, "Retornar ao SIAFI").size());
            assertEquals(c.fase() == Fase.GUIA_NP ? 1 : 0, n, c.fase().name());
        }
        assertTrue(tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi() != null);
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().isDisable()));
        String rotulo = Texto.normalizar("Retornar ao SIAFI");
        for (String proibido : List.of("REGISTRAR", "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "CONCLUIR E ENVIAR",
                "DESCARTAR", "CANCELAR")) {
            assertFalse(rotulo.contains(proibido), proibido);
        }
        // ocupado: travado
        estado.iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().isDisable()));
    }

    @Test
    void retornarAoSiafiPerguntaECancelarNaoFazNada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger chamadas = new AtomicInteger();
        ImpostosView tela = telaComRetorno(chamadas, "Abas fechadas: 2. O Chrome está de volta ao SIAFI.");
        FxTeste.naThread(() -> { tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.painelAviso().aberto()), "pede confirmação antes");
        String texto = FxTeste.naThread(() -> FxTeste.textos(tela.painelAviso()));
        assertTrue(texto.contains("Tem certeza? Essa ação fechará as abas abertas e retornará ao SIAFI."), texto);
        assertEquals(List.of("Fechar abas e retornar", "Cancelar"),
                FxTeste.naThread(() -> tela.painelAviso().botoes().stream().map(b -> b.getText()).toList()));
        responder(tela, 1); // Cancelar
        esperarFx();
        Thread.sleep(100);
        assertEquals(0, chamadas.get());
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()));
        for (Fase f : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(f));
    }

    @Test
    void retornarAoSiafiConfirmadoChamaUmaVezEMostraOResultado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger chamadas = new AtomicInteger();
        ImpostosView tela = telaComRetorno(chamadas, "Abas fechadas: 2. O Chrome está de volta ao SIAFI.");
        FxTeste.naThread(() -> {
            tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().fire();
            tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().fire();
            return null;
        });
        responder(tela, 0); // Fechar abas e retornar
        String aviso = "";
        for (int i = 0; i < 100 && !aviso.contains("Abas fechadas: 2."); i++) {
            Thread.sleep(25);
            aviso = FxTeste.naThread(() -> tela.painelAviso().aberto() ? FxTeste.textos(tela.painelAviso()) : "");
        }
        assertTrue(aviso.contains("Retornar ao SIAFI") && aviso.contains("Abas fechadas: 2. O Chrome está de volta ao SIAFI."),
                aviso);
        assertEquals(List.of("OK"), FxTeste.naThread(() -> tela.painelAviso().botoes().stream().map(b -> b.getText()).toList()),
                "o segundo clique não enfileirou outra pergunta");
        assertEquals(1, chamadas.get());
        responder(tela, 0); // OK
        esperarFx();
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()));
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().isDisable()));
        for (Fase f : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(f));
    }

    /** Sem aba do SIAFI (teste real de 15/10/2026): o aviso diz que abriu o login e que o login é do usuário. */
    @Test
    void retornarAoSiafiSemAbaDoSiafiMostraQueAbriuOLogin() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicInteger chamadas = new AtomicInteger();
        String esperado = "Abas fechadas: 2. Abri o SIAFI; se pedir login, entre com o token A3.";
        ImpostosView tela = telaComRetorno(chamadas, esperado);
        FxTeste.naThread(() -> { tela.cartao(Fase.GUIA_NP).botaoRetornarAoSiafi().fire(); return null; });
        String pergunta = FxTeste.naThread(() -> FxTeste.textos(tela.painelAviso()));
        assertTrue(pergunta.contains("Tem certeza? Essa ação fechará as abas abertas e retornará ao SIAFI."), pergunta);
        responder(tela, 0); // Fechar abas e retornar
        String aviso = "";
        for (int i = 0; i < 100 && !aviso.contains(esperado); i++) {
            Thread.sleep(25);
            aviso = FxTeste.naThread(() -> tela.painelAviso().aberto() ? FxTeste.textos(tela.painelAviso()) : "");
        }
        assertTrue(aviso.contains(esperado), aviso);
        assertEquals(1, chamadas.get());
        responder(tela, 0); // OK
        esperarFx();
        for (Fase f : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(f));
    }

    // ---- cartão 2: continuar de onde parou na aba do EFD-Reinf já aberta ----

    private static boolean visivel(javafx.scene.control.Button b) throws Exception {
        return FxTeste.naThread(() -> b.isVisible() && b.isManaged());
    }

    @Test
    void continuarReinfSoNoCartao2ComProximoBeneficiarioEParadoOuPendente() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        CartaoImpostos c2 = tela.cartao(Fase.REINF);
        assertFalse(visivel(c2.botaoContinuarReinf()), "sem beneficiário guardado: só Iniciar");
        estado.iniciarBeneficiario(3); // parou no 3
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(visivel(c2.botaoContinuarReinf()), "pendente com próximo beneficiário");
        assertEquals("Continuar de onde parou (benef. 3)", FxTeste.naThread(() -> c2.botaoContinuarReinf().getText()));
        assertTrue(visivel(c2.botao()), "o Iniciar continua lá");
        for (CartaoImpostos c : tela.cartoes()) {
            int n = FxTeste.naThread(() -> (int) botoesComTexto(c, "Continuar de onde parou (benef. 3)").stream()
                    .filter(b -> b.isVisible()).count());
            assertEquals(c.fase() == Fase.REINF ? 1 : 0, n, c.fase().name());
        }
        estado.iniciar(Fase.REINF);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(visivel(c2.botaoContinuarReinf()), "em andamento: some");
        estado.parou(Fase.REINF, "EFD-Reinf", "salvar o pagamento", "");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(visivel(c2.botaoContinuarReinf()), "parou: aparece");
        estado.iniciar(Fase.REINF);
        estado.concluir(Fase.REINF);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(visivel(c2.botaoContinuarReinf()), "concluído: some");
        String rotulo = Texto.normalizar("Continuar de onde parou (benef. 3)");
        for (String proibido : List.of("REGISTRAR", "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "CONCLUIR E ENVIAR",
                "DESCARTAR", "ENVIAR", "CAPTCHA")) {
            assertFalse(rotulo.contains(proibido), proibido);
        }
    }

    @Test
    void continuarReinfTravadoComOutraExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = telaComAcoes(new EnumMap<>(Fase.class), x -> null);
        estado.iniciarBeneficiario(2);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> tela.cartao(Fase.REINF).botaoContinuarReinf().isDisable()));
        estado.iniciar(Fase.PLANILHA); // outra execução em curso
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.REINF).botaoContinuarReinf().isDisable()));
    }

    @Test
    void continuarReinfForaDeOrdemPedeConfirmacaoEPassaAFlagDeReaproveitarAAba() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        List<Boolean> reaproveitar = new java.util.concurrent.CopyOnWriteArrayList<>();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> reaproveitar.add(in.reutilizarAbaDoReinf()));
        ImpostosView tela = telaComAcoes(acoes, ext -> null);
        estado.iniciarBeneficiario(2);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botaoContinuarReinf().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> tela.painelAviso().aberto()), "fora de ordem: pergunta antes");
        responder(tela, 1); // Cancelar
        Thread.sleep(100);
        assertTrue(reaproveitar.isEmpty());
        FxTeste.naThread(() -> { tela.cartao(Fase.REINF).botaoContinuarReinf().fire(); return null; });
        responder(tela, 0); // Executar mesmo assim
        for (int i = 0; i < 100 && estado.situacao(Fase.REINF) != Situacao.CONCLUIDO; i++) Thread.sleep(50);
        assertEquals(List.of(true), reaproveitar);
    }

    @Test
    void continuarReinfNaOrdemCertaRodaDiretoEIniciarNaoReaproveitaAba() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        List<Boolean> reaproveitar = new java.util.concurrent.CopyOnWriteArrayList<>();
        EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(Fase.REINF, (e, in, nav) -> {
            reaproveitar.add(in.reutilizarAbaDoReinf());
            throw new ParadaNoSiafiException("EFD-Reinf, salvar o pagamento: o quadro continuou aberto", null);
        });
        ImpostosView tela = telaComAcoes(acoes, ext -> null);
        estado.iniciar(Fase.PLANILHA);
        estado.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); tela.cartao(Fase.REINF).botao().fire(); return null; });
        for (int i = 0; i < 100 && (estado.situacao(Fase.REINF) != Situacao.PAROU || controladorMatriz.ocupado()); i++) {
            Thread.sleep(50);
        }
        estado.iniciarBeneficiario(1);
        FxTeste.naThread(() -> { tela.atualizar(); tela.cartao(Fase.REINF).botaoContinuarReinf().fire(); return null; });
        assertFalse(FxTeste.naThread(() -> tela.painelAviso().aberto()));
        for (int i = 0; i < 100 && reaproveitar.size() < 2; i++) Thread.sleep(50);
        assertEquals(List.of(false, true), reaproveitar);
    }

    @Test
    void novoPagamentoPerguntaLimpaOsCartoesETrocaOsPassosDaDctfweb() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertEquals("1º pagamento de imposto de 09/2026", tela.pagamentos().titulo().getText());
        assertFalse(tela.pagamentos().anteriores().isVisible());
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).escolher().fire(); return null; });
        FxTeste.naThread(() -> { tela.cartao(Fase.DCTFWEB).passos().get(0).fire(); return null; });
        assertFalse(tela.cartao(Fase.PLANILHA).botao().isDisable());

        FxTeste.naThread(() -> { tela.pagamentos().botaoNovo().fire(); return null; });
        assertEquals(1, estado.numeroPagamento(), "só depois de confirmar");
        responder(tela, 0);
        assertEquals(2, estado.numeroPagamento());
        assertEquals("2º pagamento de imposto de 09/2026", tela.pagamentos().titulo().getText());
        assertTrue(tela.pagamentos().anteriores().getText().startsWith("1º pagamento:"));
        assertTrue(tela.cartao(Fase.PLANILHA).botao().isDisable(), "a planilha do anterior não fica");
        List<javafx.scene.control.CheckBox> caixas = tela.cartao(Fase.DCTFWEB).passos();
        assertEquals(br.tesouraria.siafi.impostos.ui.OrientacaoDctfweb.passos(2).size(), caixas.size());
        assertTrue(caixas.stream().noneMatch(javafx.scene.control.CheckBox::isSelected));
        assertEquals(1, estadoSec.numeroPagamento(), "a outra unidade não muda");

        assertTrue(tela.pagamentos().botaoVoltar().isVisible());
        FxTeste.naThread(() -> { tela.pagamentos().botaoVoltar().fire(); return null; });
        assertEquals(1, estado.numeroPagamento());
        assertEquals(br.tesouraria.siafi.impostos.ui.OrientacaoDctfweb.passos().size(), tela.cartao(Fase.DCTFWEB).passos().size());
        assertFalse(tela.pagamentos().botaoVoltar().isVisible());
    }

    @Test
    void novoPagamentoCanceladoNaoMudaNada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        estado.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.pagamentos().botaoNovo().fire(); return null; });
        responder(tela, 1);
        assertEquals(1, estado.numeroPagamento());
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
    }

    @Test
    void capturaDoSegundoPagamento() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        estado.guiaPreenchida("DOC-1");
        estado.novoPagamento();
        FxTeste.naThread(() -> { tela.atualizar(); tela.setPrefSize(960, 1900); return null; });
        Path png = Path.of("target", "visual", "impostos-segundo-pagamento.png");
        FxTeste.capturar(tela, png);
        assertTrue(Files.size(png) > 0);
    }

    private static List<Boolean> abertos(ImpostosView tela) throws Exception {
        return FxTeste.naThread(() -> tela.cartoes().stream().map(CartaoImpostos::aberto).toList());
    }

    @Test
    void soAEtapaAtualFicaAbertaEOUsuarioPodeAbrirOutra() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        assertEquals(List.of(true, false, false, false), abertos(tela));
        FxTeste.naThread(() -> { tela.cartao(Fase.DCTFWEB).botaoAbrir().fire(); tela.atualizar(); return null; });
        assertEquals(List.of(true, false, true, false), abertos(tela), "o relógio não fecha o que o usuário abriu");
        estado.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertEquals(List.of(false, true, false, false), abertos(tela), "mudou a etapa: só a nova");
        assertEquals("Concluído", FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).selo().getText()));
        assertTrue(FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).selo().isVisible()));
        assertEquals("Abrir", FxTeste.naThread(() -> tela.cartao(Fase.PLANILHA).botaoAbrir().getText()));
        Path png = Path.of("target", "visual", "impostos-etapa-atual.png");
        FxTeste.naThread(() -> { tela.setPrefSize(1000, 900); return null; });
        FxTeste.capturar(tela, png);
        assertTrue(Files.size(png) > 0);
    }

    @Test
    void cartaoRecolhidoAbreSozinhoQuandoPara() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estado.iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.atualizar(); tela.cartao(Fase.PLANILHA).botaoAbrir().fire(); tela.atualizar(); return null; });
        assertEquals(List.of(false, false, false, false), abertos(tela), "recolheu durante a execução");
        estado.parou(Fase.PLANILHA, "GERCOMP", "Pesquisar", "ER0001");
        FxTeste.naThread(() -> { tela.atualizar(); return null; });
        assertEquals(List.of(true, false, false, false), abertos(tela));
        FxTeste.naThread(() -> { tela.cartao(Fase.PLANILHA).botaoAbrir().fire(); tela.atualizar(); return null; });
        assertEquals(List.of(false, false, false, false), abertos(tela), "abre sozinho só uma vez por parada");
    }

    @Test
    void oDiaGuardadoValeNoCartaoAindaNaoComecado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        ImpostosView tela = tela((e, in, nav) -> { }, Path.of("planilha.xlsx"));
        estadoSec.concluir(Fase.PLANILHA);
        FxTeste.naThread(() -> { tela.diaPadrao(24); return null; });
        assertEquals(24, FxTeste.naThread(() -> tela.cartoes(Unidade.MATRIZ).get(0).dia().getValue()));
        assertEquals(22, FxTeste.naThread(() -> tela.cartoes(Unidade.SECUNDARIA).get(0).dia().getValue()));
    }
}
