package br.tesouraria.siafi.core.conexao;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConexaoControllerTest {
    @TempDir Path dir;

    private static HttpServer servidorQueResponde() throws IOException {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/json/version", troca -> {
            byte[] corpo = "{}".getBytes();
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
        return servidor;
    }

    private ConexaoController comLeitor(int porta, Path perfil, Path log, IntFunction<ResultadoConexao> leitor,
                                         Duration limite) {
        return new ConexaoController(List.of(), porta, perfil, new LogErros(log), leitor, limite);
    }

    @Test
    void marcadorSoValeParaProcessoVivoDoExecutavelEDaPortaCertos() throws IOException {
        Path perfil = Files.createDirectory(dir.resolve("perfil-marcador"));
        long meuPid = ProcessHandle.current().pid();

        assertFalse(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9222, "java"), "sem arquivo");

        Files.writeString(perfil.resolve(ConexaoController.MARCADOR), meuPid + "\n9222\n");
        assertTrue(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9222, "java"));
        assertFalse(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9222, "chrome"), "outro executável");
        assertFalse(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9223, "java"), "outra porta");

        Files.writeString(perfil.resolve(ConexaoController.MARCADOR), "999999999\n9222\n");
        assertFalse(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9222, "java"), "processo morto");

        Files.writeString(perfil.resolve(ConexaoController.MARCADOR), "lixo");
        assertFalse(ConexaoController.marcadorEhDeProcessoVivo(perfil, 9222, "java"), "arquivo inválido");
    }

    @Test
    void semChromeInstaladoExplicaEPara() throws IOException {
        Path log = dir.resolve("erros.log");
        var controlador = new ConexaoController(
                List.of(dir.resolve("nao/existe/chrome.exe")), 9444, dir.resolve("perfil"), new LogErros(log));
        var mensagem = controlador.abrirChrome();
        assertFalse(mensagem.ok());
        assertTrue(mensagem.texto().contains("Chrome não encontrado"));
        assertTrue(Files.readString(log).contains("CHROME_NAO_ENCONTRADO"));
    }

    @Test
    void lerTituloComChromeFechadoFalhaERegistraNoLog() throws IOException {
        int livre;
        try (ServerSocket s = new ServerSocket(0)) {
            livre = s.getLocalPort();
        }
        Path log = dir.resolve("erros.log");
        var controlador = new ConexaoController(List.of(), livre, dir.resolve("perfil"), new LogErros(log));
        var mensagem = controlador.lerTitulo();
        assertFalse(mensagem.ok());
        assertTrue(mensagem.texto().contains("não está aberto"));
        assertTrue(Files.readString(log).contains("CONEXAO_FALHA"));
    }

    @Test
    void leituraQueDemoraMaisQueOLimiteViraTimeoutSemRepetir() throws IOException {
        Path log = dir.resolve("erros.log");
        AtomicInteger chamadas = new AtomicInteger();
        IntFunction<ResultadoConexao> lento = p -> {
            chamadas.incrementAndGet();
            try {
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new ResultadoConexao.Conectado("tarde demais");
        };
        var mensagem = comLeitor(9444, dir.resolve("perfil"), log, lento, Duration.ofMillis(500)).lerTitulo();
        assertFalse(mensagem.ok());
        assertEquals("O Chrome não respondeu a tempo. Nada foi alterado.", mensagem.texto());
        assertTrue(Files.readString(log).contains("CONEXAO_TIMEOUT"));
        assertEquals(1, chamadas.get());
    }

    @Test
    void excecaoInesperadaDoLeitorViraFalhaComCodigoNoLog() throws IOException {
        Path log = dir.resolve("erros.log");
        IntFunction<ResultadoConexao> quebra = p -> {
            throw new IllegalStateException("segredo");
        };
        var mensagem = comLeitor(9444, dir.resolve("perfil"), log, quebra, Duration.ofSeconds(5)).lerTitulo();
        assertFalse(mensagem.ok());
        String conteudo = Files.readString(log);
        assertTrue(conteudo.contains("CONEXAO_ERRO_INESPERADO"));
        assertFalse(conteudo.contains("segredo"));
    }

    @Test
    void portaDeOutroProgramaSemArquivoDevToolsBloqueiaLeitura() throws Exception {
        HttpServer servidor = servidorQueResponde();
        try {
            int porta = servidor.getAddress().getPort();
            Path log = dir.resolve("erros.log");
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            AtomicInteger chamadas = new AtomicInteger();
            var mensagem = comLeitor(porta, perfil, log, p -> {
                chamadas.incrementAndGet();
                return new ResultadoConexao.Conectado("x");
            }, Duration.ofSeconds(5)).lerTitulo();
            assertFalse(mensagem.ok());
            assertTrue(mensagem.texto().contains("A porta " + porta + " está em uso por outro programa"));
            assertTrue(Files.readString(log).contains("PORTA_DE_OUTRO_PROGRAMA"));
            assertEquals(0, chamadas.get());
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void portaDeOutroProgramaComArquivoDiferenteBloqueiaAbrirChrome() throws Exception {
        HttpServer servidor = servidorQueResponde();
        try {
            int porta = servidor.getAddress().getPort();
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            Files.writeString(perfil.resolve("DevToolsActivePort"), (porta + 1) + "\n/devtools/browser/abc\n");
            Path log = dir.resolve("erros.log");
            var controlador = new ConexaoController(
                    List.of(executavelJava()), porta, perfil,
                    new LogErros(log));
            var mensagem = controlador.abrirChrome();
            assertFalse(mensagem.ok());
            assertTrue(mensagem.texto().contains("em uso por outro programa"));
            assertTrue(Files.readString(log).contains("PORTA_DE_OUTRO_PROGRAMA"));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void arquivoDevToolsComAMesmaPortaLiberaALeitura() throws Exception {
        HttpServer servidor = servidorQueResponde();
        try {
            int porta = servidor.getAddress().getPort();
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            Files.writeString(perfil.resolve("DevToolsActivePort"), porta + "\n/devtools/browser/abc\n");
            var mensagem = comLeitor(porta, perfil, dir.resolve("erros.log"),
                    p -> new ResultadoConexao.Conectado("Título"), Duration.ofSeconds(5)).lerTitulo();
            assertTrue(mensagem.ok());
            assertTrue(mensagem.texto().contains("Título"));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void arquivoDevToolsComAMesmaPortaLiberaAbrirChromeJaAberto() throws Exception {
        HttpServer servidor = servidorQueResponde();
        try {
            int porta = servidor.getAddress().getPort();
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            Files.writeString(perfil.resolve("DevToolsActivePort"), porta + "\n/devtools/browser/abc\n");
            var controlador = new ConexaoController(
                    List.of(executavelJava()), porta, perfil,
                    new LogErros(dir.resolve("erros.log")));
            var mensagem = controlador.abrirChrome();
            assertTrue(mensagem.ok());
            assertTrue(mensagem.texto().contains("já está aberto"));
        } finally {
            servidor.stop(0);
        }
    }

    @Test
    void chromeVivoSemNenhumaJanelaEhReabertoEmVezDeDizerQueJaEstaAberto() throws Exception {
        AtomicInteger consultas = new AtomicInteger();
        HttpServer servidor = servidorQueResponde();
        servidor.createContext("/json/list", troca -> {
            // 1ª consulta: Chrome sem janela; depois que a ferramenta pede uma janela nova, há uma aba de página.
            byte[] corpo = (consultas.getAndIncrement() == 0 ? "[]" : "[{\"type\": \"page\"}]").getBytes();
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        try {
            int porta = servidor.getAddress().getPort();
            Path perfil = Files.createDirectories(dir.resolve("perfil"));
            Files.writeString(perfil.resolve("DevToolsActivePort"), porta + "\n/devtools/browser/abc\n");
            var controlador = new ConexaoController(List.of(executavelJava()), porta, perfil,
                    new LogErros(dir.resolve("erros.log")));
            var mensagem = controlador.abrirChrome();
            assertTrue(mensagem.ok(), mensagem.texto());
            assertTrue(mensagem.texto().contains("sem janela"), mensagem.texto());
        } finally {
            servidor.stop(0);
        }
    }

    private static Path executavelJava() {
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
    }
}
