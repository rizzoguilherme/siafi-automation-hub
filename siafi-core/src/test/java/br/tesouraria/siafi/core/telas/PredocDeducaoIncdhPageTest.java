package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.telas.PredocDeducaoIncdhPage.Lido;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Pré-Doc da Dedução (DARF, Recurso 3) e a troca de tipo de OB do incdh (OB Crédito). As fixtures são fictícias.
 * A do Pré-Doc da Dedução é salva em modo de consulta (Recurso e Período são texto, a Observação é só leitura e não há
 * Confirmar): os testes de escrita põem campos com os mesmos ids do Pré-Doc de DARF no lugar, como o teste do Pré-Doc de
 * DARF faz com a sua fixture.
 */
class PredocDeducaoIncdhPageTest {
    private static NavegadorDeTeste chrome;

    private static final String F = "form_manterDocumentoHabil:";
    private static final String OBS = "DARF NF 4730: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40";
    private static final LocalDate PERIODO = LocalDate.of(2026, 10, 29);

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(permissoes());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    /** Só as chaves que estas telas usam para escrever (as da DH real estão em DhPermissions, no siafi-dh). */
    private static Permissions permissoes() {
        return new Permissions(Set.of(), Set.of(), Set.of(), Set.of(),
                Map.of("incdh.predoc_deducao.confirmar", "CONFIRMAR", "incdh.predoc.tipo_ob_confirmar", "CONFIRMAR"),
                Set.of("incdh.predoc_deducao.periodo", "incdh.predoc_deducao.observacao"),
                Set.of("incdh.predoc_deducao.recurso", "incdh.predoc.tipo_ob"));
    }

    /** Pré-Doc da Dedução com campos editáveis e um Confirmar que só marca o clique (o SIAFI esconderia o Pré-Doc). */
    private static NavegadorDeTeste.Aba telaDeducao() {
        var aba = chrome.fixture("predoc_deducao.html");
        aba.pagina().evaluate("() => {"
                + "const F = '" + F + "';"
                + "document.getElementById(F + 'observacaoPredoc').removeAttribute('readonly');"
                + "const sel = document.createElement('select'); sel.id = F + 'predocDarfModal_recursoItens';"
                + "sel.innerHTML = '<option value=\"\"></option><option value=\"VINCULACAO_PAGAMENTO\">"
                + "3 - Com Vinculação de Pagamento</option>';"
                + "document.getElementById(F + 'recursoDarf_Output').replaceWith(sel);"
                + "const data = document.createElement('input'); data.id = F + 'predocDarfModal_periodoApuracao_calendarInputDate';"
                + "document.getElementById(F + 'predocDarfModal_periodoApuracao_outputText').replaceWith(data);"
                + "const b = document.createElement('input'); b.type = 'button'; b.id = F + 'btnConfirmarPredoc'; b.value = 'Confirmar';"
                + "b.onclick = () => { document.body.dataset.confirmou = 'sim'; return false; };"
                + "document.body.appendChild(b);"
                + "}");
        return aba;
    }

    private static PredocDeducaoIncdhPage pagina(NavegadorDeTeste.Aba aba) {
        return new PredocDeducaoIncdhPage(aba.navegador());
    }

    private static String confirmou(NavegadorDeTeste.Aba aba) {
        return (String) aba.pagina().evaluate("document.body.dataset.confirmou");
    }

    @Test
    void preencheELeDeVoltaOPredocDaDeducao() {
        var aba = telaDeducao();
        pagina(aba).preencher("3", PERIODO, OBS);
        assertEquals(new Lido("3", PERIODO, OBS), pagina(aba).ler());
        assertNull(confirmou(aba), "preencher não confirma");
    }

    @Test
    void confirmarClicaSoNoConfirmarDoPredoc() {
        var aba = telaDeducao();
        pagina(aba).preencher("3", PERIODO, OBS);
        pagina(aba).confirmar();
        assertEquals("sim", confirmou(aba));
    }

    /** A Observação já vem preenchida na fixture: a parada não pode ter digitado nada por cima. */
    @Test
    void recursoDiferenteDeTresParaAntesDeDigitar() {
        var aba = telaDeducao();
        String antes = aba.pagina().locator("[id='" + F + "observacaoPredoc']").inputValue();
        assertThrows(ParadaNoSiafiException.class, () -> pagina(aba).preencher("1", PERIODO, OBS));
        assertEquals(antes, aba.pagina().locator("[id='" + F + "observacaoPredoc']").inputValue());
    }

    @Test
    void observacaoAcimaDoLimiteParaAntesDeDigitar() {
        var aba = telaDeducao();
        String antes = aba.pagina().locator("[id='" + F + "observacaoPredoc']").inputValue();
        String longa = "X".repeat(PredocDeducaoIncdhPage.LIMITE_OBSERVACAO + 1);
        assertThrows(ParadaNoSiafiException.class, () -> pagina(aba).preencher("3", PERIODO, longa));
        assertEquals(antes, aba.pagina().locator("[id='" + F + "observacaoPredoc']").inputValue());
    }

    /** Na fixture salva a Observação tem o id usado pelo seletor (o campo é só leitura, mas o id resolve). */
    @Test
    void fixtureSalvaTemAObservacaoComOMesmoId() {
        var aba = chrome.fixture("predoc_deducao.html");
        assertTrue(aba.navegador().existe("incdh.predoc_deducao.observacao"));
    }

    // ---- garantirTipoOb (incdh_nao_optante_pre_doc.html: tipoOBSelect com OB Crédito) ----------------------------

    private static NavegadorDeTeste.Aba telaTipoOb() {
        return chrome.fixture("incdh_nao_optante_pre_doc.html");
    }

    /** Grava o id de todo controle clicado, na ordem (o SIAFI real só recebe cliques que a ferramenta faz). */
    private static void gravarCliques(NavegadorDeTeste.Aba aba) {
        aba.pagina().evaluate("() => { window.cliques = []; document.addEventListener('click', e => {"
                + "const t = e.target.closest('input,button,select,a'); window.cliques.push(t ? t.id : '?'); }, true); }");
    }

    @SuppressWarnings("unchecked")
    private static List<String> cliques(NavegadorDeTeste.Aba aba) {
        return (List<String>) aba.pagina().evaluate("window.cliques");
    }

    /** Põe o tipo em OB Banco sem disparar o onchange; o teste escolhe o comportamento do aviso. */
    private static void tipoEm(NavegadorDeTeste.Aba aba, String valor) {
        aba.pagina().evaluate("(v) => { document.getElementById('" + F + "tipoOBSelect').value = v; }", valor);
    }

    /**
     * Como o SIAFI: escolher o tipo abre o aviso de confirmação (o onchange real chama Richfaces.showModalPanel, que a
     * fixture não tem). Mostra e esconde o painel e o container do aviso, como o Richfaces faz; o outro aviso é um modal
     * de erro qualquer, aberto junto quando {@code outro}.
     */
    private static void avisoDaTroca(NavegadorDeTeste.Aba aba, boolean abreAvisoEsperado, boolean abreOutroAviso) {
        aba.pagina().evaluate("(opcoes) => {"
                + "const F = '" + F + "';"
                + "const sel = document.getElementById(F + 'tipoOBSelect');"
                + "const painel = document.getElementById(F + 'modalConfirmaTipoOB');"
                + "const container = document.getElementById(F + 'modalConfirmaTipoOBContainer');"
                + "const outro = document.getElementById('modal_erro_DHContainer');"
                + "const mostra = (el) => { el.style.display = 'block'; };"
                + "const esconde = (el) => { el.style.display = 'none'; };"
                + "sel.onchange = () => { if (opcoes.esperado) { mostra(painel); mostra(container); }"
                + "  if (opcoes.outro) { mostra(outro); } };"
                + "document.getElementById(F + 'btnConfirmarTrocaTipoOB').onclick = () => {"
                + "  esconde(painel); esconde(container); return false; };"
                + "}", Map.of("esperado", abreAvisoEsperado, "outro", abreOutroAviso));
    }

    @Test
    void comOBCreditoJaSelecionadaNaoClicaEmNada() {
        var aba = telaTipoOb();
        gravarCliques(aba);
        new IncdhPage(aba.navegador()).garantirTipoOb("OB Crédito");
        assertEquals(List.of(), cliques(aba));
    }

    @Test
    void semAListaSuspensaOTipoJaVeioPreenchidoENaoClicaEmNada() {
        var aba = telaTipoOb();
        aba.pagina().evaluate("id => document.getElementById(id).remove()", F + "tipoOBSelect");
        gravarCliques(aba);
        new IncdhPage(aba.navegador()).garantirTipoOb("OB Crédito");
        assertEquals(List.of(), cliques(aba));
    }

    @Test
    void trocaParaOBCreditoConfirmaSoOBotaoDaTroca() {
        var aba = telaTipoOb();
        tipoEm(aba, "OB_BANCO");
        gravarCliques(aba);
        avisoDaTroca(aba, true, false);
        new IncdhPage(aba.navegador()).garantirTipoOb("OB Crédito");
        assertEquals(List.of(F + "btnConfirmarTrocaTipoOB"), cliques(aba));
        assertEquals("OB_CREDITO", aba.pagina().locator("[id='" + F + "tipoOBSelect']").inputValue());
    }

    @Test
    void outroAvisoAbertoParaSemClicarEmConfirmar() {
        var aba = telaTipoOb();
        tipoEm(aba, "OB_BANCO");
        gravarCliques(aba);
        avisoDaTroca(aba, true, true);
        assertThrows(ParadaNoSiafiException.class,
                () -> new IncdhPage(aba.navegador()).garantirTipoOb("OB Crédito"));
        assertEquals(List.of(), cliques(aba));
    }

    @Test
    void semAvisoDeConfirmacaoParaSemClicarEmNada() {
        var aba = telaTipoOb();
        tipoEm(aba, "OB_BANCO");
        gravarCliques(aba);
        avisoDaTroca(aba, false, false);
        assertThrows(ParadaNoSiafiException.class,
                () -> new IncdhPage(aba.navegador()).garantirTipoOb("OB Crédito"));
        assertEquals(List.of(), cliques(aba));
    }

    @Test
    void rotuloQueNaoExisteParaAntesDeTocarNaTela() {
        var aba = telaTipoOb();
        tipoEm(aba, "OB_BANCO");
        gravarCliques(aba);
        assertThrows(ParadaNoSiafiException.class,
                () -> new IncdhPage(aba.navegador()).garantirTipoOb("OB Inexistente"));
        assertEquals(List.of(), cliques(aba));
    }
}
