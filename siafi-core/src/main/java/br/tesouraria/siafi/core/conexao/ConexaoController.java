package br.tesouraria.siafi.core.conexao;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;

public final class ConexaoController {
    public static final String URL_LOGIN = "https://siafi.tesouro.gov.br/senha/public/pages/security/login.jsf";
    public static final Duration LIMITE_PADRAO = Duration.ofSeconds(20);
    static final String MARCADOR = PastaLocal.NOME + ".pid";

    public record Mensagem(boolean ok, String texto) {}

    private final List<Path> candidatosChrome;
    private final int porta;
    private final Path perfil;
    private final LogErros log;
    private final IntFunction<ResultadoConexao> leitor;
    private final Duration limite;

    public ConexaoController(List<Path> candidatosChrome, int porta, Path perfil, LogErros log) {
        this(candidatosChrome, porta, perfil, log, SiafiConnection::lerTitulo, LIMITE_PADRAO);
    }

    ConexaoController(List<Path> candidatosChrome, int porta, Path perfil, LogErros log,
                       IntFunction<ResultadoConexao> leitor, Duration limite) {
        this.candidatosChrome = candidatosChrome;
        this.porta = porta;
        this.perfil = perfil;
        this.log = log;
        this.leitor = leitor;
        this.limite = limite;
    }

    public Mensagem abrirChrome() {
        Optional<Path> exe = ChromeLocator.localizar(candidatosChrome);
        if (exe.isEmpty()) {
            log.registrar("CHROME_NAO_ENCONTRADO", null);
            return new Mensagem(false, "Chrome não encontrado. Instale o Google Chrome e tente de novo.");
        }
        if (ChromeLauncher.portaResponde(porta, Duration.ofSeconds(1))) {
            if (!portaEhDoChromeDaFerramenta()) {
                return portaDeOutroPrograma();
            }
            if (ChromeLauncher.abasDePagina(porta, Duration.ofSeconds(2)).orElse(1) == 0) {
                return reabrirJanela(exe.get());
            }
            return new Mensagem(true,
                    "O Chrome da ferramenta já está aberto. Faça login com o token A3 e abra o SIAFI.");
        }
        try {
            Process processo = ChromeLauncher.iniciar(
                    ChromeLauncher.montarComando(exe.get(), porta, perfil, List.of(URL_LOGIN)));
            gravarMarcador(processo.pid());
        } catch (IOException e) {
            log.registrar("CHROME_NAO_INICIOU", e);
            return new Mensagem(false, "Não foi possível abrir o Chrome.");
        }
        if (!ChromeLauncher.aguardarPorta(porta, Duration.ofSeconds(15))) {
            log.registrar("CHROME_SEM_DEPURACAO", null);
            return new Mensagem(false, "O Chrome abriu, mas não liberou a conexão da ferramenta. "
                    + "Feche as janelas do Chrome aberto pela ferramenta "
                    + "(não precisa fechar o seu Chrome normal) e tente de novo.");
        }
        return new Mensagem(true, "Chrome aberto. Faça login com o token A3, abra o SIAFI e clique em "
                + "\"Conectar\".");
    }

    /**
     * O Chrome da ferramenta segue vivo mas sem nenhuma janela (a janela foi fechada sem querer). Abrir o mesmo perfil
     * de novo entrega o pedido ao Chrome que já roda, que abre uma janela nova; nenhum segundo Chrome nasce.
     */
    private Mensagem reabrirJanela(Path exe) {
        try {
            ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, porta, perfil, List.of(URL_LOGIN)));
        } catch (IOException e) {
            log.registrar("CHROME_NAO_INICIOU", e);
            return new Mensagem(false, "Não foi possível abrir o Chrome.");
        }
        long fim = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < fim) {
            if (ChromeLauncher.abasDePagina(porta, Duration.ofSeconds(1)).orElse(0) > 0) {
                return new Mensagem(true, "O Chrome estava sem janela e foi reaberto. Faça login com o token A3, "
                        + "abra o SIAFI e clique em \"Conectar\".");
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        log.registrar("CHROME_SEM_JANELA", null);
        return new Mensagem(false, "O Chrome da ferramenta está sem janela e não abriu uma nova. Feche-o pelo "
                + "Gerenciador de Tarefas (chrome.exe do perfil da ferramenta) e clique em Abrir Chrome de novo.");
    }

    public Mensagem lerTitulo() {
        if (ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2)) && !portaEhDoChromeDaFerramenta()) {
            return portaDeOutroPrograma();
        }
        FutureTask<ResultadoConexao> tarefa = new FutureTask<>(() -> leitor.apply(porta));
        Thread thread = new Thread(tarefa, "leitura-titulo-siafi");
        thread.setDaemon(true);
        thread.start();
        ResultadoConexao resultado;
        try {
            resultado = tarefa.get(limite.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            tarefa.cancel(true);
            log.registrar("CONEXAO_TIMEOUT", null);
            return new Mensagem(false, "O Chrome não respondeu a tempo. Nada foi alterado.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            tarefa.cancel(true);
            log.registrar("CONEXAO_INTERROMPIDA", e);
            return new Mensagem(false, "A leitura foi interrompida. Nada foi alterado.");
        } catch (ExecutionException e) {
            log.registrar("CONEXAO_ERRO_INESPERADO", e.getCause() != null ? e.getCause() : e);
            return new Mensagem(false, "Erro inesperado ao ler o Chrome. Veja o log técnico.");
        }
        return switch (resultado) {
            case ResultadoConexao.Conectado c -> new Mensagem(true, "Conectado. Título da página: " + c.titulo());
            case ResultadoConexao.Falha f -> {
                log.registrar("CONEXAO_FALHA", f.causa());
                yield new Mensagem(false, f.motivo());
            }
        };
    }

    /** Como estão o Chrome da ferramenta e a página do SIAFI agora. Só olha: não abre, não conecta e não registra. */
    public EstadoDoChrome estado() {
        Optional<List<String>> enderecos = ChromeLauncher.enderecosDasAbas(porta, Duration.ofSeconds(1));
        if (enderecos.isEmpty()) {
            return EstadoDoChrome.FECHADO;
        }
        if (!portaEhDoChromeDaFerramenta()) {
            return new EstadoDoChrome(EstadoDoChrome.Chrome.PORTA_DE_OUTRO_PROGRAMA, EstadoDoChrome.Siafi.FECHADO);
        }
        return EstadoDoChrome.dasAbas(enderecos.get());
    }

    private Mensagem portaDeOutroPrograma() {
        log.registrar("PORTA_DE_OUTRO_PROGRAMA", null);
        return new Mensagem(false, "A porta " + porta + " está em uso por outro programa, "
                + "não pelo Chrome da ferramenta. Feche esse programa e tente de novo.");
    }

    /**
     * A porta é do Chrome da ferramenta se o DevToolsActivePort do perfil aponta para ela (o Chrome nem sempre
     * grava esse arquivo) ou se o marcador gravado por esta ferramenta ao abrir o Chrome ainda aponta para um
     * processo chrome.exe vivo, na mesma porta.
     */
    private boolean portaEhDoChromeDaFerramenta() {
        try {
            List<String> linhas = Files.readAllLines(perfil.resolve("DevToolsActivePort"));
            if (!linhas.isEmpty() && linhas.get(0).trim().equals(String.valueOf(porta))) {
                return true;
            }
        } catch (IOException | RuntimeException e) {
            // sem arquivo: segue para o marcador
        }
        return marcadorEhDeProcessoVivo(perfil, porta, "chrome");
    }

    static boolean marcadorEhDeProcessoVivo(Path perfil, int porta, String trechoDoExecutavel) {
        try {
            List<String> linhas = Files.readAllLines(perfil.resolve(MARCADOR));
            if (linhas.size() < 2 || !linhas.get(1).trim().equals(String.valueOf(porta))) {
                return false;
            }
            long pid = Long.parseLong(linhas.get(0).trim());
            return ProcessHandle.of(pid)
                    .filter(ProcessHandle::isAlive)
                    .flatMap(p -> p.info().command())
                    .map(comando -> comando.toLowerCase().contains(trechoDoExecutavel))
                    .orElse(false);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private void gravarMarcador(long pid) {
        try {
            Files.createDirectories(perfil);
            Files.writeString(perfil.resolve(MARCADOR), pid + "\n" + porta + "\n");
        } catch (IOException e) {
            log.registrar("MARCADOR_NAO_GRAVADO", e);
        }
    }
}
