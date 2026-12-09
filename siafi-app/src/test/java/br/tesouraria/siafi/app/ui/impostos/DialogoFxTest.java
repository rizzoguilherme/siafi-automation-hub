package br.tesouraria.siafi.app.ui.impostos;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O diálogo não usa o toolkit: registra o pedido, a tela desenha a caixa no cartão e responde por aqui. */
class DialogoFxTest {
    private final AtomicInteger redesenhos = new AtomicInteger();

    private DialogoFx ligado() {
        DialogoFx d = new DialogoFx();
        d.aoPedir(redesenhos::incrementAndGet);
        return d;
    }

    private static DialogoFx.Pedido esperarPedido(DialogoFx d, String contendo) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            var p = d.pedido();
            if (p.isPresent() && p.get().texto().contains(contendo)) return p.get();
            Thread.sleep(25);
        }
        throw new AssertionError("o pedido não apareceu: " + contendo);
    }

    @Test
    void esperarUsuarioBloqueiaAteResponder() throws Exception {
        DialogoFx d = ligado();
        CompletableFuture<Void> fluxo = CompletableFuture.runAsync(() -> d.esperarUsuario("Envie o beneficiário 1."));
        DialogoFx.Pedido p = esperarPedido(d, "Envie o beneficiário 1.");
        assertEquals(List.of("Continuar", "Cancelar"), p.botoes());
        assertEquals(1, p.padrao());
        assertTrue(redesenhos.get() >= 1, "a tela foi avisada para desenhar a caixa");
        Thread.sleep(100);
        assertFalse(fluxo.isDone(), "o fluxo espera a resposta");
        d.responder(0);
        fluxo.get(5, TimeUnit.SECONDS);
        assertTrue(d.pedido().isEmpty(), "respondido, o pedido some");
    }

    @Test
    void responderCancelarLancaParouNoSiafi() throws Exception {
        DialogoFx d = ligado();
        CompletableFuture<Void> fluxo = CompletableFuture.runAsync(() -> d.esperarUsuario("De novo."));
        esperarPedido(d, "De novo.");
        d.responder(1);
        ExecutionException e = assertThrows(ExecutionException.class, () -> fluxo.get(5, TimeUnit.SECONDS));
        ParadaNoSiafiException parou = assertInstanceOf(ParadaNoSiafiException.class, e.getCause());
        assertTrue(parou.onde().contains("cancelou"));
        assertTrue(d.pedido().isEmpty());
    }

    @Test
    void semTelaLigadaRespondeOPadrao() {
        DialogoFx dialogo = new DialogoFx();
        assertFalse(dialogo.confirmar("Usar a NP?"));
        assertThrows(ParadaNoSiafiException.class, () -> dialogo.esperarUsuario("Envie."));
        // a tela que falha ao desenhar também não deixa o fluxo seguir sozinho nem preso
        DialogoFx quebrada = new DialogoFx();
        quebrada.aoPedir(() -> { throw new IllegalStateException("sem toolkit"); });
        assertFalse(quebrada.confirmar("Usar a NP?"));
        assertTrue(quebrada.pedido().isEmpty());
    }

    @Test
    void confirmarSimNao() throws Exception {
        DialogoFx d = ligado();
        CompletableFuture<Boolean> sim = CompletableFuture.supplyAsync(() -> d.confirmar("Usar a NP 123?"));
        DialogoFx.Pedido p = esperarPedido(d, "Usar a NP 123?");
        assertEquals(List.of("Sim", "Não"), p.botoes());
        assertEquals(1, p.padrao());
        d.responder(0);
        assertTrue(sim.get(5, TimeUnit.SECONDS));
        CompletableFuture<Boolean> nao = CompletableFuture.supplyAsync(() -> d.confirmar("Usar a NP 124?"));
        esperarPedido(d, "Usar a NP 124?");
        d.responder(1);
        assertFalse(nao.get(5, TimeUnit.SECONDS));
    }

    @Test
    void respostaNovaSubstituiPedidoAnterior() throws Exception {
        DialogoFx d = ligado();
        CompletableFuture<Boolean> primeiro = CompletableFuture.supplyAsync(() -> d.confirmar("Primeira?"));
        esperarPedido(d, "Primeira?");
        CompletableFuture<Boolean> segundo = CompletableFuture.supplyAsync(() -> d.confirmar("Segunda?"));
        esperarPedido(d, "Segunda?");
        // nunca dois pedidos vivos: o antigo recebe o botão padrão (Não) e o novo é o único na tela
        assertFalse(primeiro.get(5, TimeUnit.SECONDS));
        assertTrue(d.pedido().orElseThrow().texto().contains("Segunda?"));
        d.responder(0);
        assertTrue(segundo.get(5, TimeUnit.SECONDS));
        assertTrue(d.pedido().isEmpty());
    }

    @Test
    void aCaixaMostraSoOPedidoSemOsAvisosAcumulados() throws Exception {
        DialogoFx d = ligado();
        d.avisar("PLANO LONGO: período, beneficiários, naturezas.");
        CompletableFuture<Void> f = CompletableFuture.runAsync(() -> d.esperarUsuario("Confere? Clique em Continuar."));
        DialogoFx.Pedido p = esperarPedido(d, "Confere?");
        assertEquals("Confere? Clique em Continuar.", p.texto());
        d.responder(0);
        f.get(5, TimeUnit.SECONDS);
    }

    @Test
    void responderSemPedidoNaoFazNada() {
        DialogoFx d = ligado();
        d.responder(0);
        assertTrue(d.pedido().isEmpty());
    }
}
