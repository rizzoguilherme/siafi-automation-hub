package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.app.ui.CampoCnpj;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.AcaoFase;
import br.tesouraria.siafi.impostos.ui.ImpostosController;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class UnidadePanelTest {
    private static final String CNPJ_A = "11222333000181";
    private static final String CNPJ_B = "45997418000153";

    private final ExecutorSiafi executor = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
        public Navegador navegador() { return null; }
        public boolean viva() { return true; }
        public void close() { }
    });
    @TempDir Path pasta;

    @AfterEach
    void fechar() { executor.close(); }

    private UnidadesImpostos unidades() {
        Map<Unidade, ImpostosController> m = new EnumMap<>(Unidade.class);
        for (Unidade u : Unidade.values()) {
            EnumMap<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
            acoes.put(Fase.PLANILHA, (e, in, nav) -> { });
            m.put(u, new ImpostosController(new EstadoImpostos(u), acoes, executor));
        }
        return new UnidadesImpostos(m, UnidadesConfig.carregar(null), pasta.resolve("unidades.properties"));
    }

    @Test
    void aplicarGuardaSoOPeriodoEMantemCnpjEUg() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        u.controlador(Unidade.MATRIZ).estado().dados(new DadosUnidade(CNPJ_A, "160001", "08/2026"));
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("09/2026"); p.aplicar().fire(); return null; });
        assertEquals(new DadosUnidade(CNPJ_A, "160001", "09/2026"), u.controlador(Unidade.MATRIZ).estado().dados());
        assertTrue(java.nio.file.Files.isRegularFile(pasta.resolve("unidades.properties")));
        assertFalse(FxTeste.naThread(() -> p.mensagem().getStyleClass().contains("estado-parou")));
    }

    @Test
    void periodoInvalidoMostraErro() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("13/2026"); p.aplicar().fire(); return null; });
        assertEquals(DadosUnidade.VAZIO, u.controlador(Unidade.MATRIZ).estado().dados());
        assertTrue(FxTeste.naThread(() -> p.mensagem().getText()).contains("MM/AAAA"));
    }

    @Test
    void mostraCnpjEUgEOBotaoDeAlterarLevaAsConfiguracoes() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains("CNPJ não informado"));
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains("UG não informada"));
        assertFalse(FxTeste.naThread(() -> p.botaoAlterar().isVisible()), "sem a tela, o botão não aparece");
        List<String> chamadas = new ArrayList<>();
        FxTeste.naThread(() -> { p.aoAlterar(() -> chamadas.add("abriu")); p.botaoAlterar().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> p.botaoAlterar().isVisible()));
        assertEquals(List.of("abriu"), chamadas);
        // guardado em Configurações: o relógio da tela mostra o novo valor sozinho
        u.controlador(Unidade.MATRIZ).estado().dados(new DadosUnidade(CNPJ_A, "160001", ""));
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains(CampoCnpj.formatar(CNPJ_A)));
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains("160001"));
    }

    @Test
    void camposECampoAplicarFicamDesabilitadosComExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        u.controlador(Unidade.SECUNDARIA).estado().iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> p.campoPeriodo().isDisable() && p.aplicar().isDisable()));
    }

    @Test
    void seletorContinuaHabilitadoComExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        u.controlador(Unidade.MATRIZ).estado().iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertFalse(FxTeste.naThread(() -> p.botaoUnidade(Unidade.MATRIZ).isDisable()
                || p.botaoUnidade(Unidade.SECUNDARIA).isDisable()));
    }

    @Test
    void trocarOSeletorMostraOsDadosDaOutra() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        u.controlador(Unidade.MATRIZ).estado().dados(new DadosUnidade(CNPJ_A, "160001", "09/2026"));
        u.controlador(Unidade.SECUNDARIA).estado().dados(new DadosUnidade(CNPJ_B, "", "08/2026"));
        List<Unidade> trocas = new ArrayList<>();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, trocas::add));
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains(CampoCnpj.formatar(CNPJ_A)));
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals(Unidade.SECUNDARIA, p.selecionada());
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains(CampoCnpj.formatar(CNPJ_B)));
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains("UG não informada"));
        assertEquals("08/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
        assertEquals(List.of(Unidade.SECUNDARIA), trocas);
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.MATRIZ).fire(); return null; });
        assertTrue(FxTeste.naThread(() -> p.identificacao().getText()).contains(CampoCnpj.formatar(CNPJ_A)));
    }

    @Test
    void avisoDeUgNomeiaAUnidadeEscolhida() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        u.controlador(Unidade.SECUNDARIA).estado().dados(new DadosUnidade("", "160002", ""));
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        assertEquals("Sem unidade gestora definida: confira à mão que o SIAFI está na UG de Matriz (ou informe a UG em "
                + "Configurações para o app conferir e trocar).", FxTeste.naThread(() -> p.avisoUg().getText()));
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals("O app confere a UG do SIAFI (UG 160002, Secundária) antes dos cartões 1 e 4 e só troca com a sua "
                + "confirmação.",
                FxTeste.naThread(() -> p.avisoUg().getText()));
    }

    /** Causa raiz do relato "os dados do topo apagam": o relógio de 1 s redesenhava e pisava no texto digitado quando o campo não tinha o foco (ex.: janela do app em segundo plano). */
    @Test
    void relogioNaoApagaOQueFoiDigitadoMasAindaNaoAplicado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("09/2026"); p.atualizar(); p.atualizar(); return null; });
        assertEquals("09/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
    }

    @Test
    void depoisDeAplicarOuTrocarDeUnidadeOCampoMostraOQueEstaGuardado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("09/2026"); p.aplicar().fire(); p.atualizar(); return null; });
        assertEquals("09/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("1"); p.botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals("", FxTeste.naThread(() -> p.campoPeriodo().getText()));
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.MATRIZ).fire(); return null; });
        assertEquals("09/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
    }

    @Test
    void edicaoPendenteNaoImpedeOAtualizarDeTravarOsCamposComExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoPeriodo().setText("09/2026"); return null; });
        u.controlador(Unidade.MATRIZ).estado().iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> p.campoPeriodo().isDisable()));
        assertEquals("09/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
    }
}
