package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.dh.DhPermissions;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Diagnóstico, só com {@code -Ddiag=true}: imprime a mensagem COMPLETA do Playwright quando o clique no filtro do CONDH
 * não responde (o Navegador resume a mensagem). Não afirma nada: serve para ler a saída.
 */
class DiagnosticoCliqueCondhTest {
    static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(Boolean.getBoolean("diag"), "diagnóstico desligado (use -Ddiag=true)");
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    @Test
    void clicarNoFiltroImprimeOMotivo() {
        var aba = chrome.fixture("condh-pesquisado.html");
        Page pagina = aba.pagina();
        String alvo = "[id='formConsultarDH:rbtTipoConsulta:0']";
        System.out.println("DIAG chrome=" + pagina.context().browser().version());
        System.out.println("DIAG url=" + pagina.url());
        System.out.println("DIAG elementos=" + pagina.locator(alvo).count());
        System.out.println("DIAG visivel=" + pagina.locator(alvo).first().isVisible()
                + " habilitado=" + pagina.locator(alvo).first().isEnabled());
        System.out.println("DIAG caixa=" + pagina.locator(alvo).first().boundingBox());
        System.out.println("DIAG noPonto=" + pagina.evaluate("""
                () => { const e = document.querySelector("[id='formConsultarDH:rbtTipoConsulta:0']");
                  if (!e) return 'ausente'; const r = e.getBoundingClientRect();
                  const t = document.elementFromPoint(r.x + r.width/2, r.y + r.height/2);
                  return t ? (t.tagName + '#' + t.id + '.' + t.className) : 'nada'; }"""));
        try {
            pagina.locator(alvo).first().click(new com.microsoft.playwright.Locator.ClickOptions().setTimeout(5000));
            System.out.println("DIAG clique=OK");
        } catch (PlaywrightException e) {
            System.out.println("DIAG clique=FALHOU\n" + e.getMessage());
        }
    }
}
