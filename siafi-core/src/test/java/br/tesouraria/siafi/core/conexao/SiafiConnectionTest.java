package br.tesouraria.siafi.core.conexao;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiafiConnectionTest {
    static final int PORTA = 9333;
    Process chrome;
    Path perfil;

    static boolean chromeDisponivel() {
        return ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).isPresent();
    }

    @AfterEach
    void encerrar() throws Exception {
        if (chrome != null) {
            chrome.descendants().forEach(ProcessHandle::destroyForcibly);
            chrome.destroyForcibly();
            chrome.waitFor(5, TimeUnit.SECONDS);
        }
        if (perfil != null) {
            try (var arquivos = Files.walk(perfil)) {
                arquivos.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    @Test
    void portaFechadaDaFalhaSemTravar() throws IOException {
        int livre;
        try (ServerSocket s = new ServerSocket(0)) {
            livre = s.getLocalPort();
        }
        ResultadoConexao r = SiafiConnection.lerTitulo(livre);
        ResultadoConexao.Falha falha = assertInstanceOf(ResultadoConexao.Falha.class, r);
        assertTrue(falha.motivo().contains("não está aberto"), falha.motivo());
    }

    @Test
    void portaOcupadaPorOutroServicoDaFalha() throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/json/version", troca -> {
            byte[] corpo = "{}".getBytes();
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            assertInstanceOf(ResultadoConexao.Falha.class,
                    SiafiConnection.lerTitulo(servidor.getAddress().getPort()));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void leTituloComAcentoEMantemOChromeAberto() throws Exception {
        perfil = Files.createTempDirectory("siafi-automation-hub-teste");
        Path exe = ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).orElseThrow();
        chrome = ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, PORTA, perfil, List.of(
                "--headless=new",
                "data:text/html;charset=utf-8,%3Ctitle%3EAba%20de%20Teste%20a%C3%A7%C3%A3o%3C/title%3E")));
        assertTrue(ChromeLauncher.aguardarPorta(PORTA, Duration.ofSeconds(20)));

        // O laço espera a página carregar; só existe no teste, a ferramenta real não repete sozinha.
        ResultadoConexao r = null;
        for (int i = 0; i < 20; i++) {
            r = SiafiConnection.lerTitulo(PORTA);
            if (r instanceof ResultadoConexao.Conectado) break;
            Thread.sleep(300);
        }
        assertEquals(new ResultadoConexao.Conectado("Aba de Teste ação"), r);
        assertTrue(ChromeLauncher.portaResponde(PORTA, Duration.ofSeconds(2)),
                "a ferramenta não pode fechar o Chrome do usuário");
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void paginaSemTituloViraSemTitulo() throws Exception {
        perfil = Files.createTempDirectory("siafi-automation-hub-teste");
        Path exe = ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).orElseThrow();
        chrome = ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, PORTA, perfil, List.of(
                "--headless=new",
                "data:text/html;charset=utf-8,%3Cp%3Esem%20titulo%3C/p%3E")));
        assertTrue(ChromeLauncher.aguardarPorta(PORTA, Duration.ofSeconds(20)));

        ResultadoConexao r = null;
        for (int i = 0; i < 20; i++) {
            r = SiafiConnection.lerTitulo(PORTA);
            if (r instanceof ResultadoConexao.Conectado) break;
            Thread.sleep(300);
        }
        assertEquals(new ResultadoConexao.Conectado("(sem título)"), r);
    }
}
