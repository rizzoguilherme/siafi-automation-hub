package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.dh.DhPermissions;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Aba Detacustos do incdh sobre a tela salva (docs/telas-siafi/incdh_detacustos.html), com dados fictícios. */
class DetacustosIncdhPageTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }

    @Test
    void lerALinhaCopiadaETotalizadores() {
        var aba = chrome.fixture("incdh_detacustos.html");
        var pagina = new DetacustosIncdhPage(aba.navegador());
        var linha = pagina.ler();
        assertEquals("S000123S", linha.centroCusto());
        assertEquals("000999", linha.siorg());
        assertEquals("999002", linha.ugBeneficiada());
        assertEquals("240,00", linha.valor());
        assertEquals("240,00", pagina.lerAInformar());
        assertEquals("0,00", pagina.lerInformado());
        assertEquals("999001", new IncdhPage(aba.navegador()).lerUgEmitente());
    }

    @Test
    void abrirAbaNaTelaComAAbaJaAberta() {
        var aba = chrome.fixture("incdh_detacustos.html");
        assertDoesNotThrow(() -> new DetacustosIncdhPage(aba.navegador()).abrirAba());
    }

    @Test
    void confirmarLinhaClicaSoOCheckDaLinha() {
        var aba = chrome.fixture("incdh_detacustos.html");
        aba.pagina().evaluate("() => { window.clicados = []; document.querySelectorAll('button').forEach(b => "
                + "b.addEventListener('click', () => window.clicados.push(b.getAttribute('aria-label') || b.getAttribute('label')))); }");
        new DetacustosIncdhPage(aba.navegador()).confirmarLinha();
        @SuppressWarnings("unchecked")
        List<Object> cliques = (List<Object>) aba.pagina().evaluate("() => window.clicados");
        assertEquals(List.of("Confirmar"), cliques.stream().map(String::valueOf).toList());
    }

    @Test
    void lerParaSeHaDuasLinhas() {
        var aba = chrome.html("<cpr-item-centro-custo><button aria-label='Confirmar'>x</button></cpr-item-centro-custo>"
                + "<cpr-item-centro-custo><button aria-label='Confirmar'>x</button></cpr-item-centro-custo>",
                seletoresPadrao(), DhPermissions.padrao());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DetacustosIncdhPage(aba.navegador()).ler());
        assertTrue(e.getMessage().contains("achei 2"), e.getMessage());
    }

    @Test
    void lerParaSeALinhaNaoEstaEmEdicao() {
        var aba = chrome.html("<cpr-item-centro-custo><span>S000123S</span></cpr-item-centro-custo>",
                seletoresPadrao(), DhPermissions.padrao());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DetacustosIncdhPage(aba.navegador()).ler());
        assertTrue(e.getMessage().contains("Confirmar"), e.getMessage());
    }
}
