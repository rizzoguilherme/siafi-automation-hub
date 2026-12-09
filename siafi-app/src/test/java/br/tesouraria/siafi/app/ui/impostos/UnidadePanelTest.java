package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

    private static void preencher(UnidadePanel p, String cnpj, String ug, String periodo) {
        p.campoCnpj().setText(cnpj);
        p.campoUg().setText(ug);
        p.campoPeriodo().setText(periodo);
    }

    @Test
    void aplicarValidoGravaEMostraAviso() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, CNPJ_A, "160001", "09/2026"); p.aplicar().fire(); return null; });
        assertEquals(new DadosUnidade(CNPJ_A, "160001", "09/2026"), u.controlador(Unidade.MATRIZ).estado().dados());
        assertTrue(java.nio.file.Files.isRegularFile(pasta.resolve("unidades.properties")));
        assertFalse(FxTeste.naThread(() -> p.mensagem().getStyleClass().contains("estado-parou")));
    }

    @Test
    void cnpjComMascaraEAceito() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, "11.222.333/0001-81", "", "09/2026"); p.aplicar().fire(); return null; });
        assertEquals(CNPJ_A, u.controlador(Unidade.MATRIZ).estado().dados().cnpj());
    }

    @Test
    void cnpjInvalidoMostraErroENaoAltera() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, "123", "", "09/2026"); p.aplicar().fire(); return null; });
        assertEquals(DadosUnidade.VAZIO, u.controlador(Unidade.MATRIZ).estado().dados());
        assertTrue(FxTeste.naThread(() -> p.mensagem().getText()).contains("14 números"));
        assertTrue(FxTeste.naThread(() -> p.mensagem().getStyleClass().contains("estado-parou")));
    }

    @Test
    void periodoInvalidoMostraErro() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, CNPJ_A, "", "13/2026"); p.aplicar().fire(); return null; });
        assertEquals(DadosUnidade.VAZIO, u.controlador(Unidade.MATRIZ).estado().dados());
        assertTrue(FxTeste.naThread(() -> p.mensagem().getText()).contains("MM/AAAA"));
    }

    @Test
    void mudarCnpjComBeneficiariosAvisaQueZerou() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        EstadoImpostos estado = u.controlador(Unidade.MATRIZ).estado();
        estado.dados(new DadosUnidade(CNPJ_A, "", "09/2026"));
        estado.concluirBeneficiario(2);
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, CNPJ_B, "", "09/2026"); p.aplicar().fire(); return null; });
        assertTrue(estado.proximoBeneficiario().isEmpty());
        assertTrue(FxTeste.naThread(() -> p.mensagem().getText()).contains("zerado"));
    }

    @Test
    void camposECampoAplicarFicamDesabilitadosComExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        u.controlador(Unidade.SECUNDARIA).estado().iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> p.campoCnpj().isDisable() && p.campoUg().isDisable()
                && p.campoPeriodo().isDisable() && p.aplicar().isDisable()));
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
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals(Unidade.SECUNDARIA, p.selecionada());
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_B), FxTeste.naThread(() -> p.campoCnpj().getText()));
        assertEquals("08/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
        assertEquals("", FxTeste.naThread(() -> p.campoUg().getText()));
        assertEquals(List.of(Unidade.SECUNDARIA), trocas);
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.MATRIZ).fire(); return null; });
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
    }

    @Test
    void avisoDeUgNomeiaAUnidadeEscolhida() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        u.controlador(Unidade.SECUNDARIA).estado().dados(new DadosUnidade("", "160002", ""));
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        assertEquals("Sem unidade gestora definida: confira à mão que o SIAFI está na UG de Matriz (ou defina a UG aqui para o app "
                + "conferir e trocar).", FxTeste.naThread(() -> p.avisoUg().getText()));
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
        FxTeste.naThread(() -> { preencher(p, CNPJ_A, "160001", "09/2026"); p.atualizar(); p.atualizar(); return null; });
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
        assertEquals("160001", FxTeste.naThread(() -> p.campoUg().getText()));
        assertEquals("09/2026", FxTeste.naThread(() -> p.campoPeriodo().getText()));
    }

    @Test
    void depoisDeAplicarOuTrocarDeUnidadeOsCamposMostramOQueEstaGuardado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { preencher(p, "11.222.333/0001-81", "", "09/2026"); p.aplicar().fire(); p.atualizar(); return null; });
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
        FxTeste.naThread(() -> { p.campoCnpj().setText("999"); p.botaoUnidade(Unidade.SECUNDARIA).fire(); return null; });
        assertEquals("", FxTeste.naThread(() -> p.campoCnpj().getText()));
        FxTeste.naThread(() -> { p.botaoUnidade(Unidade.MATRIZ).fire(); return null; });
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
    }

    @Test
    void edicaoPendenteNaoImpedeOAtualizarDeTravarOsCamposComExecucao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        UnidadesImpostos u = unidades();
        UnidadePanel p = FxTeste.naThread(() -> new UnidadePanel(u, x -> { }));
        FxTeste.naThread(() -> { p.campoCnpj().setText(CNPJ_A); return null; });
        u.controlador(Unidade.MATRIZ).estado().iniciar(Fase.PLANILHA);
        FxTeste.naThread(() -> { p.atualizar(); return null; });
        assertTrue(FxTeste.naThread(() -> p.campoCnpj().isDisable()));
        assertEquals(br.tesouraria.siafi.app.ui.CampoCnpj.formatar(CNPJ_A), FxTeste.naThread(() -> p.campoCnpj().getText()));
    }
}
