package br.tesouraria.siafi.app.ui.impostos;

import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.impostos.ui.DialogoImpostos;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * O que os fluxos de impostos perguntam ao usuário, na caixa "Agora é com você" dentro do cartão. É chamado na thread
 * do SIAFI: registra o {@link Pedido}, avisa a tela para desenhar a caixa e espera a resposta aqui. Sem tela ligada,
 * falha ao avisar a tela ou thread interrompida respondem o botão que não faz nada (Cancelar, Não): nunca segue
 * sozinho. Nunca há dois pedidos vivos: um pedido novo responde o anterior com o botão padrão.
 */
public final class DialogoFx implements DialogoImpostos {
    /** A pergunta da vez: o texto, os botões em ordem e o índice do botão padrão (o que não faz nada). */
    public record Pedido(String texto, List<String> botoes, int padrao) {
        public Pedido {
            Objects.requireNonNull(texto);
            botoes = List.copyOf(botoes);
        }
    }

    private record Vivo(Pedido pedido, CompletableFuture<Integer> resposta) { }

    private Vivo vivo;
    private volatile Runnable aoPedir;

    /** Até {@link #aoPedir} ser ligado (a tela existir), toda pergunta responde o botão que não faz nada. */
    public DialogoFx() { }

    /** A tela liga aqui o redesenho (chamado em qualquer thread, quando um pedido aparece ou some). */
    public void aoPedir(Runnable redesenhar) { this.aoPedir = Objects.requireNonNull(redesenhar); }

    /** O pedido esperando resposta, se houver. */
    public synchronized Optional<Pedido> pedido() {
        return vivo == null ? Optional.empty() : Optional.of(vivo.pedido());
    }

    /** O usuário clicou no botão {@code indice} da caixa. Sem pedido vivo: nada. */
    public void responder(int indice) {
        Vivo v;
        synchronized (this) {
            v = vivo;
            vivo = null;
        }
        if (v != null) v.resposta().complete(indice);
    }

    @Override
    public void avisar(String texto) {
        // sem efeito aqui: a caixa mostra só o pedido; o plano e o histórico ficam no resumo do cartão
    }

    @Override
    public void esperarUsuario(String texto) {
        int escolha = perguntar(new Pedido(texto, List.of("Continuar", "Cancelar"), 1));
        if (escolha != 0) {
            throw new ParadaNoSiafiException("EFD-Reinf: o usuário cancelou. Confira no Reinf o que já foi enviado.", null);
        }
    }

    @Override
    public boolean confirmar(String pergunta) {
        return perguntar(new Pedido(pergunta, List.of("Sim", "Não"), 1)) == 0;
    }

    private int perguntar(Pedido pedido) {
        Runnable tela = this.aoPedir;
        if (tela == null) return pedido.padrao();
        Vivo novo = new Vivo(pedido, new CompletableFuture<>());
        Vivo anterior;
        synchronized (this) {
            anterior = vivo;
            vivo = novo;
        }
        if (anterior != null) anterior.resposta().complete(anterior.pedido().padrao());
        try {
            tela.run();
        } catch (RuntimeException semTela) {
            largar(novo);
            return pedido.padrao();
        }
        try {
            return novo.resposta().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return pedido.padrao();
        } catch (ExecutionException e) {
            return pedido.padrao();
        } finally {
            if (largar(novo)) redesenhar(tela);
        }
    }

    /** Tira o pedido da vez se ainda for este; diz se tirou. */
    private synchronized boolean largar(Vivo v) {
        if (vivo != v) return false;
        vivo = null;
        return true;
    }

    private static void redesenhar(Runnable tela) {
        try {
            tela.run();
        } catch (RuntimeException ignorada) {
            // sem tela: não há caixa a apagar
        }
    }
}
