package br.tesouraria.siafi.app.ui.configuracoes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao;
import br.tesouraria.siafi.app.dados.DadosTransferService.ResumoDados;
import br.tesouraria.siafi.app.ui.CampoCnpj;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.app.ui.tema.Preferencias;
import br.tesouraria.siafi.core.calendario.ArquivosDeFeriados;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.ui.AcaoFase;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfiguracoesViewTest {
    private static final String CNPJ_A = "11222333000181";
    private static final String CNPJ_B = "99888777000100";

    private final ExecutorSiafi executor = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
        public Navegador navegador() { return null; }
        public boolean viva() { return true; }
        public void close() { }
    });
    private final List<Integer> diasAvisados = new ArrayList<>();
    @TempDir Path pasta;
    private UnidadesImpostos unidades;
    private Preferencias preferencias;

    @BeforeEach
    void preparar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        Map<Unidade, ImpostosController> m = new EnumMap<>(Unidade.class);
        for (Unidade u : Unidade.values()) {
            EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
            acoes.put(Fase.PLANILHA, (e, in, nav) -> { });
            m.put(u, new ImpostosController(new EstadoImpostos(u), acoes, executor));
        }
        unidades = new UnidadesImpostos(m, UnidadesConfig.carregar(null), pasta.resolve("unidades.properties"));
        Feriados.padrao(pasta.resolve("feriados"));
        preferencias = new Preferencias(pasta.resolve("interface.properties"));
    }

    @AfterEach
    void fechar() {
        executor.close();
        Movimento.definirLigado(true);
    }

    private ConfiguracoesView tela() throws Exception {
        return FxTeste.naThread(() -> new ConfiguracoesView(unidades, preferencias,
                new ArquivosDeFeriados(pasta.resolve("feriados")), diasAvisados::add));
    }

    private DadosUnidade dados(Unidade u) {
        return unidades.controlador(u).estado().dados();
    }

    private static void guardar(UnidadesConfigPanel p, Unidade u, String cnpj, String ug) throws Exception {
        FxTeste.naThread(() -> {
            p.campoCnpj(u).setText(cnpj);
            p.campoUg(u).setText(ug);
            p.botaoGuardar(u).fire();
            return null;
        });
    }

    private static String mensagem(UnidadesConfigPanel p, Unidade u) throws Exception {
        return FxTeste.naThread(() -> p.mensagem(u).getText());
    }

    @Test
    void guardaCnpjComMascaraEUgSemMexerNoPeriodo() throws Exception {
        unidades.controlador(Unidade.MATRIZ).estado().dados(new DadosUnidade("", "", "09/2026"));
        UnidadesConfigPanel p = tela().unidades();
        guardar(p, Unidade.MATRIZ, "11.222.333/0001-81", "160001");
        assertEquals(new DadosUnidade(CNPJ_A, "160001", "09/2026"), dados(Unidade.MATRIZ));
        assertTrue(mensagem(p, Unidade.MATRIZ).startsWith("Dados da Matriz guardados."));
        assertTrue(Files.readString(pasta.resolve("unidades.properties")).contains(CNPJ_A));
        assertEquals(CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj(Unidade.MATRIZ).getText()));
        assertEquals(DadosUnidade.VAZIO, dados(Unidade.SECUNDARIA), "a outra unidade não muda");
    }

    @Test
    void cnpjErradoMostraOMotivoENaoGuarda() throws Exception {
        UnidadesConfigPanel p = tela().unidades();
        guardar(p, Unidade.SECUNDARIA, "123", "");
        assertEquals(DadosUnidade.VAZIO, dados(Unidade.SECUNDARIA));
        assertTrue(mensagem(p, Unidade.SECUNDARIA).contains("14 números"));
        assertTrue(FxTeste.naThread(() -> p.mensagem(Unidade.SECUNDARIA).getStyleClass().contains("estado-parou")));
        assertEquals("", mensagem(p, Unidade.MATRIZ));
    }

    @Test
    void trocarOCnpjZeraOsFavorecidosJaFeitosEAvisa() throws Exception {
        EstadoImpostos estado = unidades.controlador(Unidade.MATRIZ).estado();
        estado.dados(new DadosUnidade(CNPJ_A, "", "09/2026"));
        estado.concluirBeneficiario(2);
        UnidadesConfigPanel p = tela().unidades();
        guardar(p, Unidade.MATRIZ, CNPJ_B, "");
        assertTrue(estado.proximoBeneficiario().isEmpty());
        assertTrue(mensagem(p, Unidade.MATRIZ).contains("zerado"));
    }

    @Test
    void naoGuardaComExecucaoEmAndamento() throws Exception {
        UnidadesConfigPanel p = tela().unidades();
        unidades.controlador(Unidade.SECUNDARIA).estado().iniciar(Fase.PLANILHA);
        guardar(p, Unidade.MATRIZ, CNPJ_A, "");
        assertEquals(DadosUnidade.VAZIO, dados(Unidade.MATRIZ));
        assertTrue(mensagem(p, Unidade.MATRIZ).contains("execução em andamento"));
    }

    @Test
    void voltarATelaNaoApagaOQueFoiDigitado() throws Exception {
        ConfiguracoesView t = tela();
        FxTeste.naThread(() -> { t.unidades().campoUg(Unidade.MATRIZ).setText("1600"); return null; });
        unidades.controlador(Unidade.SECUNDARIA).estado().dados(new DadosUnidade(CNPJ_B, "160002", ""));
        FxTeste.naThread(() -> { t.atualizar(); return null; });
        assertEquals("1600", FxTeste.naThread(() -> t.unidades().campoUg(Unidade.MATRIZ).getText()));
        assertEquals("160002", FxTeste.naThread(() -> t.unidades().campoUg(Unidade.SECUNDARIA).getText()));
    }

    @Test
    void oDiaDeVencimentoFicaGuardadoEAvisaQuemUsa() throws Exception {
        ConfiguracoesView t = tela();
        assertEquals(Preferencias.DIA_PADRAO, FxTeste.naThread(() -> t.dia().getValue()));
        FxTeste.naThread(() -> { t.dia().getValueFactory().setValue(24); return null; });
        assertEquals(List.of(24), diasAvisados);
        assertEquals(24, preferencias.diaVencimento());
        ConfiguracoesView outra = tela();
        assertEquals(24, FxTeste.naThread(() -> outra.dia().getValue()));
    }

    @Test
    void reduzirAnimacoesFicaGuardado() throws Exception {
        ConfiguracoesView t = tela();
        boolean antes = FxTeste.naThread(() -> t.caixaAnimacoes().isSelected());
        FxTeste.naThread(() -> { t.caixaAnimacoes().fire(); return null; });
        assertEquals(!antes, preferencias.reduzirAnimacoes());
    }

    @Test
    void incluiETiraFeriadoDoArquivoDoAno() throws Exception {
        FeriadosPanel f = tela().feriados();
        int ano = FxTeste.naThread(() -> f.ano().getValue());
        int antes = FxTeste.naThread(() -> f.lista().getItems().size());
        assertTrue(antes > 0, "a lista vem com os feriados nacionais");
        FxTeste.naThread(() -> {
            f.campoData().setText("13/06/" + ano);
            f.campoNome().setText("Feriado de teste");
            f.botaoIncluir().fire();
            return null;
        });
        assertEquals("13/06/" + ano + " incluído nos feriados.", FxTeste.naThread(() -> f.mensagem()));
        assertTrue(new ArquivosDeFeriados(pasta.resolve("feriados")).doAno(ano).stream()
                .anyMatch(x -> x.data().equals(LocalDate.of(ano, 6, 13))));
        FxTeste.naThread(() -> {
            f.lista().getSelectionModel().select(f.lista().getItems().stream()
                    .filter(x -> x.data().equals(LocalDate.of(ano, 6, 13))).findFirst().orElseThrow());
            f.botaoTirar().fire();
            return null;
        });
        assertEquals(antes, FxTeste.naThread(() -> f.lista().getItems().size()));
    }

    @Test
    void dataDeFeriadoErradaNaoGravaNada() throws Exception {
        FeriadosPanel f = tela().feriados();
        int antes = FxTeste.naThread(() -> f.lista().getItems().size());
        assertTrue(FxTeste.naThread(() -> f.botaoTirar().isDisable()), "sem escolher um feriado não há o que tirar");
        FxTeste.naThread(() -> { f.campoData().setText("31/02/2026"); f.botaoIncluir().fire(); return null; });
        assertEquals("Informe a data do feriado como dd/mm/aaaa.", FxTeste.naThread(() -> f.mensagem()));
        assertEquals(antes, FxTeste.naThread(() -> f.lista().getItems().size()));
    }

    @Test
    void importarPedeConfirmacaoComOCompararEOCancelarNaoTrocaNada() throws Exception {
        ConfiguracoesView t = tela();
        List<String> chamadas = new ArrayList<>();
        habilitarBackup(t, chamadas);
        FxTeste.naThread(() -> { t.backup().botaoImportar().fire(); return null; });
        assertEquals(List.of("comparar"), chamadas);
        assertTrue(FxTeste.naThread(() -> t.painel().aberto()), "pede confirmação");
        FxTeste.naThread(() -> { t.painel().fecharComPadrao(); return null; });
        assertEquals(List.of("comparar"), chamadas, "Cancelar é o padrão e não importa");
        FxTeste.naThread(() -> { t.backup().botaoExportar().fire(); return null; });
        assertEquals(List.of("comparar", "exportar"), chamadas);
        assertTrue(FxTeste.naThread(() -> t.backup().mensagem()).startsWith("Dados exportados para "));
    }

    private static void habilitarBackup(ConfiguracoesView t, List<String> chamadas) throws Exception {
        ResumoDados resumo = new ResumoDados(1, 2, 3);
        FxTeste.naThread(() -> {
            t.habilitarBackup(new BackupPanel.Transferencia() {
                @Override public void exportar(Path destino) { chamadas.add("exportar"); }
                @Override public Comparacao comparar(Path origem) {
                    chamadas.add("comparar");
                    return new Comparacao(resumo, resumo);
                }
                @Override public Path importar(Path origem) { chamadas.add("importar"); return null; }
            }, new BackupPanel.Arquivos() {
                @Override public Path paraSalvar(String nome) { return Path.of(nome); }
                @Override public Path paraAbrir() { return Path.of("x.db"); }
            }, Runnable::run, Runnable::run);
            return null;
        });
    }

    @Test
    void aVersaoFechaATelaSemOSufixoDeCompilacao() throws Exception {
        ConfiguracoesView t = tela();
        habilitarBackup(t, new ArrayList<>());
        String textos = FxTeste.naThread(() -> FxTeste.textos(t));
        assertTrue(textos.contains(br.tesouraria.siafi.app.ui.VersaoApp.paraExibir()), textos);
        assertFalse(textos.contains("SNAPSHOT"), textos);
        assertTrue(textos.indexOf("Versão ") > textos.indexOf("Cópia de segurança"), textos);
    }

    @Test
    void capturaDaTela() throws Exception {
        unidades.controlador(Unidade.MATRIZ).estado().dados(new DadosUnidade(CNPJ_A, "160001", "09/2026"));
        ConfiguracoesView t = tela();
        habilitarBackup(t, new ArrayList<>());
        assertFalse(FxTeste.naThread(() -> t.painel().aberto()));
        FxTeste.naThread(() -> { t.setPrefSize(1000, 1250); return null; });
        Path png = Path.of("target", "visual", "configuracoes.png");
        FxTeste.capturar(t, png);
        assertTrue(Files.size(png) > 0);
    }
}
