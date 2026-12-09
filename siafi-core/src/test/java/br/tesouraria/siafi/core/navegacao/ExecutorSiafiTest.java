package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExecutorSiafiTest {
    private static final class SessaoFalsa implements ExecutorSiafi.Sessao {
        final AtomicBoolean viva = new AtomicBoolean(true);
        final AtomicBoolean fechada = new AtomicBoolean(false);

        @Override
        public Navegador navegador() {
            return null;
        }

        @Override
        public boolean viva() {
            return viva.get();
        }

        @Override
        public void close() {
            fechada.set(true);
        }
    }

    @Test
    void todasAsTarefasRodamNaMesmaThreadDoSiafi() throws Exception {
        try (ExecutorSiafi executor = new ExecutorSiafi(SessaoFalsa::new)) {
            List<String> threads = Collections.synchronizedList(new ArrayList<>());
            for (int i = 0; i < 5; i++) {
                executor.executar(n -> threads.add(Thread.currentThread().getName())).get(5, TimeUnit.SECONDS);
            }
            assertEquals(List.of("siafi", "siafi", "siafi", "siafi", "siafi"), threads);
        }
    }

    @Test
    void excecaoDaTarefaChegaAoChamadorSemDerrubarAThread() throws Exception {
        try (ExecutorSiafi executor = new ExecutorSiafi(SessaoFalsa::new)) {
            var falha = executor.<String>executar(n -> {
                throw new ParadaNoSiafiException("Tela inesperada.", "resposta do SIAFI");
            });
            ExecutionException e = assertThrows(ExecutionException.class, () -> falha.get(5, TimeUnit.SECONDS));
            ParadaNoSiafiException parou = assertInstanceOf(ParadaNoSiafiException.class, e.getCause());
            assertEquals("resposta do SIAFI", parou.respostaSiafi());
            assertEquals("depois", executor.executar(n -> "depois").get(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void sessaoCaidaEhReabertaAntesDaProximaTarefa() throws Exception {
        List<SessaoFalsa> abertas = new ArrayList<>();
        try (ExecutorSiafi executor = new ExecutorSiafi(() -> {
            SessaoFalsa s = new SessaoFalsa();
            abertas.add(s);
            return s;
        })) {
            executor.executar(n -> 1).get(5, TimeUnit.SECONDS);
            abertas.get(0).viva.set(false);
            executor.executar(n -> 2).get(5, TimeUnit.SECONDS);

            assertEquals(2, abertas.size());
            assertTrue(abertas.get(0).fechada.get(), "a sessão caída deve ser fechada");
        }
    }

    @Test
    void naoReabreSeASessaoContinuaViva() throws Exception {
        AtomicInteger aberturas = new AtomicInteger();
        try (ExecutorSiafi executor = new ExecutorSiafi(() -> {
            aberturas.incrementAndGet();
            return new SessaoFalsa();
        })) {
            executor.executar(n -> 1).get(5, TimeUnit.SECONDS);
            executor.executar(n -> 2).get(5, TimeUnit.SECONDS);
            assertEquals(1, aberturas.get());
        }
    }

    @Test
    void falhaAoAbrirASessaoChegaAoChamadorEAProximaTarefaTentaDeNovo() throws Exception {
        AtomicInteger tentativas = new AtomicInteger();
        try (ExecutorSiafi executor = new ExecutorSiafi(() -> {
            if (tentativas.incrementAndGet() == 1) {
                throw new ParadaNoSiafiException("O Chrome da ferramenta não está aberto.", null);
            }
            return new SessaoFalsa();
        })) {
            var primeira = executor.executar(n -> 1);
            ExecutionException e = assertThrows(ExecutionException.class, () -> primeira.get(5, TimeUnit.SECONDS));
            SessaoIndisponivelException indisponivel = assertInstanceOf(SessaoIndisponivelException.class, e.getCause());
            assertTrue(indisponivel.getMessage().contains("Chrome da ferramenta não está aberto"),
                    indisponivel.getMessage());
            assertEquals(2, executor.executar(n -> 2).get(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void fecharEncerraASessao() throws Exception {
        SessaoFalsa sessao = new SessaoFalsa();
        ExecutorSiafi executor = new ExecutorSiafi(() -> sessao);
        executor.executar(n -> 1).get(5, TimeUnit.SECONDS);
        executor.close();
        long fim = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!sessao.fechada.get() && System.nanoTime() < fim) {
            Thread.sleep(20);
        }
        assertTrue(sessao.fechada.get());
    }

    private static Permissions perm(String clique) {
        return new Permissions(java.util.Set.of(clique), java.util.Set.of(), java.util.Set.of(), java.util.Set.of(),
                java.util.Map.of(), java.util.Set.of(), java.util.Set.of());
    }

    @Test
    void permissoesDiferentesTrocamASessaoUmaDeCadaVezESemTrocaNaoReabre() throws Exception {
        Permissions dh = perm("a");
        Permissions impostos = perm("b");
        List<SessaoFalsa> abertas = new ArrayList<>();
        List<Permissions> pedidas = new ArrayList<>();
        try (ExecutorSiafi executor = new ExecutorSiafi(p -> {
            pedidas.add(p);
            SessaoFalsa s = new SessaoFalsa();
            abertas.add(s);
            return s;
        }, dh)) {
            executor.executar(n -> 1).get(5, TimeUnit.SECONDS);
            executor.executar(impostos, n -> 2).get(5, TimeUnit.SECONDS);
            executor.executar(impostos, n -> 3).get(5, TimeUnit.SECONDS);
            assertEquals(List.of(dh, impostos), pedidas);
            assertTrue(abertas.get(0).fechada.get(), "a sessão anterior fecha antes de abrir a outra");
            executor.executar(n -> 4).get(5, TimeUnit.SECONDS);
            assertEquals(List.of(dh, impostos, dh), pedidas);
            assertTrue(abertas.get(1).fechada.get());
        }
    }
}
