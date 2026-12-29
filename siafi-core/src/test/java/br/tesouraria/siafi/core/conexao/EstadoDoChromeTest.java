package br.tesouraria.siafi.core.conexao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.tesouraria.siafi.core.conexao.EstadoDoChrome.Chrome;
import br.tesouraria.siafi.core.conexao.EstadoDoChrome.Siafi;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EstadoDoChromeTest {
    private static final String INICIO = "https://siafi.tesouro.gov.br/siafi2026/faces/index.jsf";

    @TempDir Path dir;

    @Test
    void classificaPelosEnderecosDasAbas() {
        assertEquals(new EstadoDoChrome(Chrome.SEM_JANELA, Siafi.FECHADO), EstadoDoChrome.dasAbas(List.of()));
        assertEquals(new EstadoDoChrome(Chrome.ABERTO, Siafi.FECHADO),
                EstadoDoChrome.dasAbas(List.of("chrome://newtab/", "https://siafi.exemplo.com/")));
        assertEquals(new EstadoDoChrome(Chrome.ABERTO, Siafi.NO_LOGIN),
                EstadoDoChrome.dasAbas(List.of(ConexaoController.URL_LOGIN)));
        assertEquals(new EstadoDoChrome(Chrome.ABERTO, Siafi.ABERTO),
                EstadoDoChrome.dasAbas(List.of(ConexaoController.URL_LOGIN, INICIO)));
    }

    @Test
    void leOEstadoDaListaDeAbasDoChrome() throws Exception {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/json/list", troca -> {
            byte[] corpo = ("[ {\n   \"id\": \"A\",\n   \"title\": \"Início {x}\",\n   \"type\": \"page\",\n   \"url\": \""
                    + INICIO + "\"\n}, {\n   \"type\": \"iframe\",\n   \"url\": \"https://outro.exemplo.com/\"\n} ]")
                    .getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        try {
            int porta = servidor.getAddress().getPort();
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            Path log = dir.resolve("erros.log");
            ConexaoController c = new ConexaoController(List.of(), porta, perfil, new LogErros(log));
            assertEquals(Chrome.PORTA_DE_OUTRO_PROGRAMA, c.estado().chrome(), "sem a marca do perfil da ferramenta");
            Files.writeString(perfil.resolve("DevToolsActivePort"), porta + "\n/devtools/browser/abc\n");
            assertEquals(new EstadoDoChrome(Chrome.ABERTO, Siafi.ABERTO), c.estado());
            assertTrue(Files.notExists(log), "só olhar o estado não enche o log");
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void portaSemNinguemEChromeFechado() throws Exception {
        int livre;
        try (ServerSocket s = new ServerSocket(0)) {
            livre = s.getLocalPort();
        }
        assertEquals(EstadoDoChrome.FECHADO,
                new ConexaoController(List.of(), livre, dir, new LogErros(dir.resolve("e.log"))).estado());
    }
}
