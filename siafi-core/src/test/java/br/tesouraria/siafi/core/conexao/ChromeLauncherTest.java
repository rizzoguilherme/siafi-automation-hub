package br.tesouraria.siafi.core.conexao;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChromeLauncherTest {

    @Test
    void comandoTemPerfilSeparadoEDepuracaoSoNoLocalhost() {
        List<String> comando = ChromeLauncher.montarComando(
                Path.of("C:/chrome.exe"), 9222, Path.of("C:/perfil"), List.of("--extra"));
        assertEquals(List.of(
                Path.of("C:/chrome.exe").toString(),
                "--remote-debugging-port=9222",
                "--remote-debugging-address=127.0.0.1",
                "--user-data-dir=" + Path.of("C:/perfil"),
                "--no-first-run",
                "--no-default-browser-check",
                "--extra"), comando);
    }

    @Test
    void portaLivreNaoResponde() throws Exception {
        int porta;
        try (ServerSocket s = new ServerSocket(0)) {
            porta = s.getLocalPort();
        }
        assertFalse(ChromeLauncher.portaResponde(porta, Duration.ofSeconds(1)));
    }

    @Test
    void portaComJsonVersionResponde() throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/json/version", troca -> {
            byte[] corpo = "{}".getBytes();
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            assertTrue(ChromeLauncher.portaResponde(servidor.getAddress().getPort(), Duration.ofSeconds(2)));
        } finally {
            servidor.stop(0);
        }
    }

    private static HttpServer servidorComVersao(String json) throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/json/version", troca -> {
            byte[] corpo = json.getBytes();
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        return servidor;
    }

    @Test
    void idDoNavegadorEhOEnderecoDeDepuracaoDoChrome() throws Exception {
        HttpServer servidor = servidorComVersao(
                "{\"Browser\": \"Chrome/130\", \"webSocketDebuggerUrl\": \"ws://127.0.0.1:9222/devtools/browser/abc-123\"}");
        try {
            assertEquals(java.util.Optional.of("ws://127.0.0.1:9222/devtools/browser/abc-123"),
                    ChromeLauncher.idDoNavegador(servidor.getAddress().getPort(), Duration.ofSeconds(2)));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void idDoNavegadorVazioSeAPortaNaoResponderOuNaoTemOEndereco() throws Exception {
        int porta;
        try (ServerSocket s = new ServerSocket(0)) {
            porta = s.getLocalPort();
        }
        assertEquals(java.util.Optional.empty(), ChromeLauncher.idDoNavegador(porta, Duration.ofSeconds(1)));
        HttpServer semEndereco = servidorComVersao("{}");
        try {
            assertEquals(java.util.Optional.empty(),
                    ChromeLauncher.idDoNavegador(semEndereco.getAddress().getPort(), Duration.ofSeconds(2)));
        } finally {
            semEndereco.stop(0);
        }
    }

    @Test
    void perfilPadraoUsaALocalAppDataEDepoisAPastaDoUsuario() {
        assertEquals(Path.of("C:\\L", "siafi-automation-hub", "chrome-perfil"),
                ChromeLauncher.perfilPadrao(java.util.Map.of("LOCALAPPDATA", "C:\\L"), "/home/u"));
        assertEquals(Path.of("/home/u", "siafi-automation-hub", "chrome-perfil"),
                ChromeLauncher.perfilPadrao(java.util.Map.of(), "/home/u"));
    }
}
