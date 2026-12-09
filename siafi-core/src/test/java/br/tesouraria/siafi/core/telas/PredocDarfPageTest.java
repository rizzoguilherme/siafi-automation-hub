package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.PredocDarfPage.PredocLido;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_predoc_darf.py (Pré-Doc de DARF numerada, código de barras em Entrada Manual). */
class PredocDarfPageTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoesDarf());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static final List<String> BARRAS = List.of("85800000170", "0", "10390001001", "1", "07162628603", "2",
            "61329120102", "3");
    private static final String OBS = "RECOLHIMENTO DARF NUMERADO, DOC N 07162628603613291";
    private static final String DOC_N = "07162628603613291";
    private static final LocalDate PERIODO = LocalDate.of(2026, 9, 30);
    private static final String F = "form_manterDocumentoHabil:";

    /** A tela salva tem o A4J real nos botões; o Confirmar vira um marcador e, como no SIAFI real, esconde o Pré-Doc. */
    private static NavegadorDeTeste.Aba telaReal() {
        var aba = chrome.fixture("incdh-pre-doc-imposto.html");
        aba.pagina().evaluate("() => { document.getElementById('" + F + "btnConfirmarPredoc').onclick = "
                + "() => { document.body.dataset.confirmou = 'sim'; "
                + "document.getElementById('" + F + "observacaoPredoc').style.display = 'none'; return false; }; }");
        return aba;
    }

    private static PredocDarfPage tela(NavegadorDeTeste.Aba aba) {
        return new PredocDarfPage(aba.navegador());
    }

    @Test
    void preenchOs8CamposDeBarrasNaOrdem() {
        var aba = telaReal();
        tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS);
        assertNull(aba.pagina().evaluate("document.body.dataset.confirmou"));
        tela(aba).confirmar();
        for (int n = 1; n <= 8; n++) {
            assertEquals(BARRAS.get(n - 1),
                    aba.pagina().locator("[id='" + F + "codigoBarraManual" + n + "_input']").inputValue());
        }
        assertEquals("sim", aba.pagina().evaluate("document.body.dataset.confirmou"));
    }

    @Test
    void leDeVoltaEConfereTudo() {
        var aba = telaReal();
        tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS);
        assertEquals(new PredocLido(OBS, PERIODO, "VINCULACAO_PAGAMENTO", DOC_N, BARRAS), tela(aba).ler());
    }

    /** Regressão: depois do Confirmar o Pré-Doc fecha; a leitura de volta tem de acontecer antes do clique. */
    @Test
    void preencherNaoConfirmaEAConfirmacaoEhUmPassoSeparado() {
        var aba = telaReal();
        tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS);
        assertNull(aba.pagina().evaluate("document.body.dataset.confirmou"));
        assertEquals(new PredocLido(OBS, PERIODO, "VINCULACAO_PAGAMENTO", DOC_N, BARRAS), tela(aba).ler());
        tela(aba).confirmar();
        assertEquals("sim", aba.pagina().evaluate("document.body.dataset.confirmou"));
    }

    @Test
    void campoQueAMascaraAlterouPara() {
        var aba = telaReal();
        aba.pagina().evaluate("() => { const e = document.getElementById('" + F + "codigoBarraManual3_input');"
                + " e.oninput = () => { e.value = e.value.slice(0, 5); }; }");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS));
        assertTrue(e.getMessage().contains("formato esperado: 99999999999; ficou: 99999"), e.getMessage());
        assertNull(aba.pagina().evaluate("document.body.dataset.confirmou"));
    }

    @Test
    void observacaoAcimaDoLimiteDoPredocPara() {
        var aba = telaReal();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(aba).preencher("x".repeat(235), PERIODO, DOC_N, BARRAS));
        assertTrue(e.getMessage().contains("aceita 234"), e.getMessage());
        assertNull(aba.pagina().evaluate("document.body.dataset.confirmou"));
    }

    @Test
    void seNaoSaoOitoCamposParaAntesDeDigitar() {
        var aba = telaReal();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS.subList(0, 7)));
        assertTrue(e.getMessage().contains("Esperados 8 campos"), e.getMessage());
    }

    @Test
    void entradaManualDesmarcadaPara() {
        var aba = telaReal();
        aba.pagina().evaluate("document.getElementById('" + F + "radioCodigoBarra:0').checked = false");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencher(OBS, PERIODO, DOC_N, BARRAS));
        assertTrue(e.getMessage().contains("Entrada Manual"), e.getMessage());
    }

    @Test
    void abrirPredocConfereOTipoDeDarf() {
        var aba = chrome.fixture("incdh-pre-doc-imposto.html");
        aba.pagina().evaluate("() => { const b = document.getElementById('" + F
                + "itensDadosPagto:0:btnPredoc'); b.onclick = () => false; }");
        tela(aba).abrir();
        aba.pagina().evaluate("document.getElementById('" + F + "tipoDARF_out').textContent = 'DARF Preto'");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrir());
        assertTrue(e.getMessage().contains("DARF Preto"), e.getMessage());
        assertTrue(e.getMessage().contains("A ferramenta não troca o tipo"), e.getMessage());
    }
}
