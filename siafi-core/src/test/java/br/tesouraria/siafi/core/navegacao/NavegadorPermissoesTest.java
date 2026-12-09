package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;

/** O que cada automação declara vira o limite do Navegador; os rótulos proibidos valem para todas. */
class NavegadorPermissoesTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        org.junit.jupiter.api.Assumptions.assumeTrue(NavegadorDeTeste.chromeDisponivel(), "sem Chrome");
        chrome = NavegadorDeTeste.iniciar();
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) chrome.close();
    }

    private static Properties seletores() {
        Properties p = new Properties();
        p.setProperty("t.botao", "#botao");
        return p;
    }

    private static final String HTML = "<button id='botao' onclick='window.x=1'>Registrar</button>";

    @Test
    void cliqueNaoDeclaradoParaOSiafi() {
        var vazio = new Permissions(Set.of(), Set.of(), Set.of(), Set.of(), Map.of(), Set.of(), Set.of());
        var aba = chrome.html(HTML, seletores(), vazio);
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().clicar("t.botao"));
    }

    @Test
    void chaveProibidaContinuaBloqueadaMesmoDeclarada() {
        var declara = new Permissions(Set.of("t.botao"), Set.of(), Set.of(), Set.of(),
                Map.of("t.botao", "REGISTRAR"), Set.of(), Set.of());
        var aba = chrome.html(HTML, seletores(), declara);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("t.botao"));
        assertTrue(e.getMessage().contains("proibido"), e.getMessage());
        assertEquals(null, aba.pagina().evaluate("window.x"));
    }
}
