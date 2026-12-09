package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService.Origem;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem.Decisao;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ConfirmadorOrigemFxTest {
    private final Origem origem = new Origem("2026NP000555", List.of("Aviso x"), false);

    private static AvisoPanel novoPainel() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(() -> {
            StackPane raiz = new StackPane();
            raiz.setPrefSize(600, 400);
            new Scene(raiz);
            return AvisoPanel.sobre(raiz);
        });
    }

    /** Roda a chamada numa thread à parte (a "thread do SIAFI") e espera o painel abrir. */
    private static <T> CompletableFuture<T> naThreadDoSiafi(AvisoPanel painel, Supplier<T> chamada) throws Exception {
        CompletableFuture<T> f = CompletableFuture.supplyAsync(chamada);
        long limite = System.currentTimeMillis() + 5000;
        while (!FxTeste.naThread(painel::aberto)) {
            assertTrue(System.currentTimeMillis() < limite, "o painel deveria abrir");
            Thread.sleep(20);
        }
        assertFalse(f.isDone(), "a thread do SIAFI deve ficar bloqueada até a resposta");
        return f;
    }

    private static void clicar(AvisoPanel painel, String texto) throws Exception {
        FxTeste.naThread(() -> {
            painel.botoes().stream().filter(b -> b.getText().equals(texto)).findFirst().orElseThrow().fire();
            return null;
        });
    }

    @Test
    void decidirBloqueiaAteAResposta() throws Exception {
        AvisoPanel painel = novoPainel();
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel);
        CompletableFuture<Decisao> f = naThreadDoSiafi(painel, () -> c.decidir(origem));
        clicar(painel, "Usar");
        assertEquals(Decisao.USAR, f.get(5, TimeUnit.SECONDS));
    }

    @Test
    void tentarAProximaECancelarMapeiam() throws Exception {
        AvisoPanel painel = novoPainel();
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel);
        CompletableFuture<Decisao> f = naThreadDoSiafi(painel, () -> c.decidir(origem));
        clicar(painel, "Tentar a próxima nota de pagamento");
        assertEquals(Decisao.PROXIMA, f.get(5, TimeUnit.SECONDS));
        CompletableFuture<Decisao> g = naThreadDoSiafi(painel, () -> c.decidir(origem));
        clicar(painel, "Cancelar");
        assertEquals(Decisao.CANCELAR, g.get(5, TimeUnit.SECONDS));
    }

    @Test
    void autorizarOutroCredorEConfirmarAvisoUsamSimNaoEContinuarCancelar() throws Exception {
        AvisoPanel painel = novoPainel();
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel);
        CompletableFuture<Boolean> a = naThreadDoSiafi(painel, () -> c.autorizarOutroCredor("sem origem no credor"));
        clicar(painel, "Sim");
        assertTrue(a.get(5, TimeUnit.SECONDS));
        CompletableFuture<Boolean> b = naThreadDoSiafi(painel, () -> c.confirmarAviso("Valor a liquidar zerado"));
        clicar(painel, "Continuar");
        assertTrue(b.get(5, TimeUnit.SECONDS));
    }

    @Test
    void fecharAJanelaComPerguntaAbertaRespondeCancelar() throws Exception {
        AvisoPanel painel = novoPainel();
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel);
        CompletableFuture<Decisao> d = naThreadDoSiafi(painel, () -> c.decidir(origem));
        FxTeste.naThread(() -> { painel.fecharComPadrao(); return null; });
        assertEquals(Decisao.CANCELAR, d.get(2, TimeUnit.SECONDS));
        CompletableFuture<Boolean> o = naThreadDoSiafi(painel, () -> c.autorizarOutroCredor("x"));
        FxTeste.naThread(() -> { painel.fecharComPadrao(); return null; });
        assertFalse(o.get(2, TimeUnit.SECONDS));
        CompletableFuture<Boolean> w = naThreadDoSiafi(painel, () -> c.confirmarAviso("x"));
        FxTeste.naThread(() -> { painel.fecharComPadrao(); return null; });
        assertFalse(w.get(2, TimeUnit.SECONDS));
    }

    @Test
    void semToolkitRespondeCancelar() throws Exception {
        AvisoPanel painel = novoPainel();
        Consumer<Runnable> semToolkit = r -> { throw new IllegalStateException("Toolkit not initialized"); };
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel, semToolkit);
        assertEquals(Decisao.CANCELAR, c.decidir(origem));
        assertFalse(c.autorizarOutroCredor("x"));
        assertFalse(c.confirmarAviso("x"));
    }

    /** Fase C: a troca de UG na Conferir é perguntada no painel, com "Não trocar" como padrão. */
    @Test
    void trocarAUgSoComSimDoUsuarioEPadraoENaoTrocar() throws Exception {
        AvisoPanel painel = novoPainel();
        ConfirmadorOrigemFx c = new ConfirmadorOrigemFx(painel);
        CompletableFuture<Boolean> a = naThreadDoSiafi(painel, () -> c.confirmarTrocaDeUg("160777", "167777"));
        clicar(painel, "Trocar a UG");
        assertTrue(a.get(5, TimeUnit.SECONDS));
        CompletableFuture<Boolean> n = naThreadDoSiafi(painel, () -> c.confirmarTrocaDeUg("160777", "167777"));
        clicar(painel, "Não trocar");
        assertFalse(n.get(5, TimeUnit.SECONDS));
        CompletableFuture<Boolean> f = naThreadDoSiafi(painel, () -> c.confirmarTrocaDeUg("160777", "167777"));
        FxTeste.naThread(() -> { painel.fecharComPadrao(); return null; });
        assertFalse(f.get(2, TimeUnit.SECONDS));
    }

    @Test
    void trocarAUgSemToolkitNaoTroca() throws Exception {
        AvisoPanel painel = novoPainel();
        Consumer<Runnable> semToolkit = r -> { throw new IllegalStateException("Toolkit not initialized"); };
        assertFalse(new ConfirmadorOrigemFx(painel, semToolkit).confirmarTrocaDeUg("160777", "167777"));
    }
}
