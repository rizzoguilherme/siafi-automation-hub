package br.tesouraria.siafi.core.conexao;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class ChromeLauncher {
    public static final int PORTA_PADRAO = 9222;

    private ChromeLauncher() {}

    public static Path perfilPadrao() {
        return perfilPadrao(System.getenv(), System.getProperty("user.home"));
    }

    /** chrome-perfil na {@link PastaLocal}. */
    static Path perfilPadrao(java.util.Map<String, String> ambiente, String pastaDoUsuario) {
        return PastaLocal.base(ambiente, pastaDoUsuario).resolve("chrome-perfil");
    }

    public static List<String> montarComando(Path chrome, int porta, Path perfil, List<String> extras) {
        List<String> comando = new ArrayList<>();
        comando.add(chrome.toString());
        comando.add("--remote-debugging-port=" + porta);
        comando.add("--remote-debugging-address=127.0.0.1");
        comando.add("--user-data-dir=" + perfil);
        comando.add("--no-first-run");
        comando.add("--no-default-browser-check");
        comando.addAll(extras);
        return comando;
    }

    public static Process iniciar(List<String> comando) throws IOException {
        return new ProcessBuilder(comando)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    private static final java.util.regex.Pattern ENDERECO_DE_DEPURACAO =
            java.util.regex.Pattern.compile("\"webSocketDebuggerUrl\"\s*:\s*\"([^\"]+)\"");

    /**
     * O endereço de depuração do navegador que está na porta (muda toda vez que o Chrome é aberto), ou vazio se a
     * porta não responder a tempo. Só HTTP com limite de tempo: nunca trava, ao contrário de uma chamada ao Playwright
     * sobre um Chrome que morreu.
     */
    public static java.util.Optional<String> idDoNavegador(int porta, Duration timeout) {
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(timeout).build();
        HttpRequest requisicao = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/json/version"))
                .timeout(timeout)
                .GET()
                .build();
        try {
            HttpResponse<String> resposta = cliente.send(requisicao, HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode() != 200) {
                return java.util.Optional.empty();
            }
            java.util.regex.Matcher m = ENDERECO_DE_DEPURACAO.matcher(resposta.body());
            return m.find() ? java.util.Optional.of(m.group(1)) : java.util.Optional.empty();
        } catch (IOException e) {
            return java.util.Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return java.util.Optional.empty();
        }
    }

    private static final java.util.regex.Pattern ABA_DE_PAGINA =
            java.util.regex.Pattern.compile("\"type\"\\s*:\\s*\"page\"(?:\\s*,\\s*\"url\"\\s*:\\s*\"([^\"]*)\")?");

    /**
     * Quantas abas de página o Chrome da porta tem aberta, ou vazio se a porta não responder. Zero com a porta viva
     * é um Chrome sem janela (o Chrome pode seguir em segundo plano depois de a janela ser fechada).
     */
    public static java.util.Optional<Integer> abasDePagina(int porta, Duration timeout) {
        return enderecosDasAbas(porta, timeout).map(List::size);
    }

    /**
     * O endereço de cada aba de página do Chrome da porta (vazio quando a aba não diz o dela), ou nada se a porta não
     * responder. Só pergunta a lista ao Chrome: não se liga às abas nem mexe nelas.
     */
    public static java.util.Optional<List<String>> enderecosDasAbas(int porta, Duration timeout) {
        HttpRequest requisicao = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/json/list"))
                .timeout(timeout)
                .GET()
                .build();
        try (HttpClient cliente = HttpClient.newBuilder().connectTimeout(timeout).build()) {
            HttpResponse<String> resposta = cliente.send(requisicao, HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode() != 200) {
                return java.util.Optional.empty();
            }
            java.util.regex.Matcher m = ABA_DE_PAGINA.matcher(resposta.body());
            List<String> enderecos = new java.util.ArrayList<>();
            while (m.find()) {
                enderecos.add(m.group(1) == null ? "" : m.group(1));
            }
            return java.util.Optional.of(List.copyOf(enderecos));
        } catch (IOException e) {
            return java.util.Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return java.util.Optional.empty();
        }
    }

    public static boolean portaResponde(int porta, Duration timeout) {
        HttpClient cliente = HttpClient.newBuilder().connectTimeout(timeout).build();
        HttpRequest requisicao = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/json/version"))
                .timeout(timeout)
                .GET()
                .build();
        try {
            return cliente.send(requisicao, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public static boolean aguardarPorta(int porta, Duration total) {
        long limite = System.nanoTime() + total.toNanos();
        while (System.nanoTime() < limite) {
            if (portaResponde(porta, Duration.ofMillis(500))) {
                return true;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }
}
