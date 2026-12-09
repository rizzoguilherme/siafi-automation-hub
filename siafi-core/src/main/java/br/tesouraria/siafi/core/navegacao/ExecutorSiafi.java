package br.tesouraria.siafi.core.navegacao;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.navegacao.SessaoSiafi;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Uma única thread que guarda a sessão do SIAFI e executa todas as chamadas a ele. O Playwright não é thread-safe:
 * a janela entrega a tarefa aqui e recebe o resultado depois, nunca toca o navegador na thread de Swing. Antes de
 * cada tarefa a sessão é conferida e reaberta se caiu.
 */
public final class ExecutorSiafi implements AutoCloseable {
    public static final String NOME_DA_THREAD = "siafi";

    /** A sessão com o Chrome da ferramenta. {@code viva()} é uma checagem barata, feita antes de cada tarefa. */
    public interface Sessao extends AutoCloseable {
        Navegador navegador();

        boolean viva();

        @Override
        void close();
    }

    private final Function<Permissions, Sessao> abridor;
    private final Permissions permissoesPadrao;
    private final ExecutorService thread = Executors.newSingleThreadExecutor(tarefa -> {
        Thread t = new Thread(tarefa, NOME_DA_THREAD);
        t.setDaemon(true);
        return t;
    });
    /** Só são lidos e escritos dentro da thread do SIAFI. */
    private Sessao sessao;
    private Permissions permissoesDaSessao;

    /** Uma única automação: a sessão é aberta sempre com as mesmas permissões (nulas para o abridor). */
    public ExecutorSiafi(Supplier<Sessao> abridor) {
        this(permissoes -> abridor.get(), null);
    }

    /**
     * Várias automações no mesmo Chrome: cada tarefa diz com que permissões quer rodar ({@link #executar(Permissions,
     * Function)}) e, sem dizer, vale {@code permissoesPadrao}. Se as permissões pedidas forem outras, a sessão
     * anterior é fechada antes de abrir a nova: nunca há duas conexões ao Chrome ao mesmo tempo.
     */
    public ExecutorSiafi(Function<Permissions, Sessao> abridor, Permissions permissoesPadrao) {
        this.abridor = abridor;
        this.permissoesPadrao = permissoesPadrao;
    }

    /** Uma exceção da tarefa (inclusive ParadaNoSiafiException) completa o futuro excepcionalmente; a thread segue viva. */
    public <T> CompletableFuture<T> executar(Function<Navegador, T> tarefa) {
        return executar(null, tarefa);
    }

    /** Como {@link #executar(Function)}, com as permissões da automação que pede (nulo = as padrão do executor). */
    public <T> CompletableFuture<T> executar(Permissions permissoes, Function<Navegador, T> tarefa) {
        Permissions pedidas = permissoes != null ? permissoes : permissoesPadrao;
        return CompletableFuture.supplyAsync(() -> tarefa.apply(sessaoViva(pedidas).navegador()), thread);
    }

    private Sessao sessaoViva(Permissions pedidas) {
        if (sessao != null && !sessao.viva()) {
            fecharSilencioso();
        }
        if (sessao != null && !java.util.Objects.equals(permissoesDaSessao, pedidas)) {
            fecharSilencioso();
        }
        if (sessao == null) {
            try {
                sessao = abridor.apply(pedidas);
                permissoesDaSessao = pedidas;
            } catch (ParadaNoSiafiException e) {
                throw new SessaoIndisponivelException(e.onde(), e);
            }
        }
        return sessao;
    }

    private void fecharSilencioso() {
        try {
            sessao.close();
        } catch (RuntimeException e) {
            // a sessão já estava morta: o que importa é descartá-la
        }
        sessao = null;
        permissoesDaSessao = null;
    }

    @Override
    public void close() {
        if (thread.isShutdown()) {
            return; // fechar duas vezes (a Liquidação e o fim do app) é inofensivo
        }
        thread.submit(() -> {
            if (sessao != null) {
                fecharSilencioso();
            }
        });
        thread.shutdown();
    }

    /** Abre a sessão real com o Chrome da ferramenta (para se o Chrome não estiver aberto). */
    public static Sessao sessaoReal(int porta, Duration limite, Permissions permissoes) {
        SessaoSiafi real = SessaoSiafi.abrir(porta, limite, permissoes);
        return new Sessao() {
            @Override
            public Navegador navegador() {
                return real.navegador();
            }

            @Override
            public boolean viva() {
                return real.conectada();
            }

            @Override
            public void close() {
                real.close();
            }
        };
    }
}
