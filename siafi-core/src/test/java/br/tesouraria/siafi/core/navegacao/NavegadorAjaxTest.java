package br.tesouraria.siafi.core.navegacao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Espelha executar_e_esperar_ajax (siafi_core/espera.py): espera as requisições abertas antes de seguir. */
class NavegadorAjaxTest {
    private static NavegadorDeTeste chrome;
    private static HttpServer servidor;
    private static volatile long atrasoMs;

    @BeforeAll
    static void abrir() throws IOException {
        org.junit.jupiter.api.Assumptions.assumeTrue(NavegadorDeTeste.chromeDisponivel(), "sem Chrome");
        chrome = NavegadorDeTeste.iniciar();
        // Atraso no servidor local (threads próprias): não bloqueia o despachante do Playwright.
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.setExecutor(Executors.newCachedThreadPool());
        servidor.createContext("/lento", troca -> {
            try {
                Thread.sleep(atrasoMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] corpo = "depois".getBytes();
            troca.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
    }

    @AfterAll
    static void fechar() {
        if (servidor != null) servidor.stop(0);
        if (chrome != null) chrome.close();
    }

    private NavegadorDeTeste.Aba pagina(long atraso) {
        atrasoMs = atraso;
        var aba = chrome.html("<div id='r'>antes</div>", new Properties());
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/lento";
        // O NavegadorDeTeste corta toda rede externa; a rota da página tem precedência e libera só o servidor local.
        aba.pagina().route(url, rota -> rota.resume());
        aba.pagina().evaluate("window.pedir=()=>{fetch('" + url + "').then(r=>r.text())"
                + ".then(t=>{document.getElementById('r').textContent=t;});}");  // sem devolver a promessa: o evaluate não espera
        return aba;
    }

    @Test
    void esperaRequisicaoAtrasadaAntesDeSeguir() {
        var aba = pagina(1200);
        aba.navegador().aguardarRequisicoes(() -> aba.pagina().evaluate("pedir()"),
                Duration.ofMillis(300), Duration.ofSeconds(10));
        assertEquals("depois", aba.pagina().textContent("#r"));
    }

    @Test
    void requisicaoEmVooMantemAEsperaAlemDoTempoQuieto() {
        // Tempo quieto (300 ms) menor que a resposta (1200 ms): sem contar a requisição aberta, devolveria antes.
        var aba = pagina(1200);
        long inicio = System.nanoTime();
        aba.navegador().aguardarRequisicoes(() -> aba.pagina().evaluate("pedir()"),
                Duration.ofMillis(300), Duration.ofSeconds(10));
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        assertTrue(ms >= 1200, "devolveu antes da resposta: " + ms + " ms");
    }

    @Test
    void devolveNoLimiteSeARequisicaoNaoTermina() {
        var aba = pagina(4000);
        long inicio = System.nanoTime();
        aba.navegador().aguardarRequisicoes(() -> aba.pagina().evaluate("pedir()"),
                Duration.ofMillis(200), Duration.ofMillis(700));
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        assertTrue(ms >= 700 && ms < 3000, "devia devolver no limite, levou " + ms + " ms");
        assertEquals("antes", aba.pagina().textContent("#r"));
    }
}
