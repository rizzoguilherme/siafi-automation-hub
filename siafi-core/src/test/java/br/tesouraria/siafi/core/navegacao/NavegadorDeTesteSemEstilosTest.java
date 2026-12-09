package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * As telas salvas apontam para estilos em pastas *_files que ficam fora do Git: só existem no computador de quem salvou
 * a tela. Se o navegador de teste carregasse esses estilos, o mesmo teste daria resultados diferentes em cada máquina
 * (por exemplo, a classe "hidden" escondendo um botão). Por isso nenhum estilo local pode ser aplicado.
 */
class NavegadorDeTesteSemEstilosTest {
    @TempDir Path dir;

    static boolean chromeDisponivel() {
        return NavegadorDeTeste.chromeDisponivel();
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void estiloLocalDaTelaSalvaNaoEhAplicado() throws Exception {
        Files.writeString(dir.resolve("tela.css"), ".hidden { display: none; }");
        Path html = dir.resolve("tela.html");
        Files.writeString(html, """
                <html><head><link rel="stylesheet" type="text/css" href="./tela.css"></head>
                <body><div class="hidden"><input type="radio" id="alvo"></div></body></html>""");
        try (NavegadorDeTeste chrome = NavegadorDeTeste.iniciar()) {
            var aba = chrome.abrir(html, null);
            assertTrue(aba.pagina().locator("#alvo").isVisible(),
                    "o CSS local da tela salva escondeu o botão: o resultado dependeria do computador");
        }
    }
}
