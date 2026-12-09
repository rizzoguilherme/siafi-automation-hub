package br.tesouraria.siafi.app.dados;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmazenamentoTest {
    @TempDir Path dir;

    /** Roda na thread de armazenamento e espera, como o coordenador faz. */
    private static void aguardar(Armazenamento a) throws Exception {
        CompletableFuture<Void> f = new CompletableFuture<>();
        a.executor().execute(() -> f.complete(null));
        f.get(10, TimeUnit.SECONDS);
    }

    @Test
    void guardaELembraPelaThreadDeArmazenamento() throws Exception {
        List<String> avisos = new CopyOnWriteArrayList<>();
        Armazenamento a = Armazenamento.abrir(dir.resolve("dados.db"), avisos::add);
        CompletableFuture<Optional<String>> lido = new CompletableFuture<>();
        a.executor().execute(() -> {
            a.salvarApelido("11222333000181", "ACME");
            lido.complete(a.apelido("11222333000181"));
        });
        assertEquals(Optional.of("ACME"), lido.get(10, TimeUnit.SECONDS));
        assertEquals(List.of(), avisos);
        a.close();
    }

    @Test
    void bancoIlegivelViraSemBancoAvisaUmaVezESeguePedindoNada() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        Files.writeString(arquivo, "lixo que não é um banco sqlite, com tamanho suficiente para falhar ao abrir");
        List<String> avisos = new CopyOnWriteArrayList<>();
        Armazenamento a = Armazenamento.abrir(arquivo, avisos::add);
        aguardar(a);
        CompletableFuture<Optional<String>> lido = new CompletableFuture<>();
        a.executor().execute(() -> {
            a.salvarApelido("11222333000181", "ACME");
            lido.complete(a.apelido("11222333000181"));
        });
        assertEquals(Optional.empty(), lido.get(10, TimeUnit.SECONDS));
        assertEquals(1, avisos.size(), avisos.toString());
        assertTrue(avisos.get(0).contains("continua funcionando"), avisos.get(0));
        assertTrue(Files.readString(arquivo).startsWith("lixo"), "o arquivo ilegível não pode ser alterado");
        a.close();
    }

    @Test
    void dhsLancadasPassamPelaThreadDeArmazenamentoESobrevivemAReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        var pedido = new br.tesouraria.siafi.dh.PedidoDh(new br.tesouraria.siafi.core.texto.NumeroNE(2026, 333), "2026NP000100",
                "11222333000181", "ACME", "DESCRICAO", "17",
                List.of(new br.tesouraria.siafi.dh.NotaFiscal("5070", java.time.LocalDate.of(2026, 10, 1),
                        new java.math.BigDecimal("100.00"))),
                java.time.LocalDate.of(2026, 10, 20), java.time.LocalDate.of(2026, 10, 12));
        Armazenamento a = Armazenamento.abrir(arquivo, m -> { });
        CompletableFuture<Integer> gravou = new CompletableFuture<>();
        a.executor().execute(() -> {
            a.registrarPreenchida(pedido);
            gravou.complete(a.listar().size());
        });
        assertEquals(1, gravou.get(10, TimeUnit.SECONDS));
        a.close();

        Armazenamento b = Armazenamento.abrir(arquivo, m -> { });
        CompletableFuture<Integer> relido = new CompletableFuture<>();
        b.executor().execute(() -> relido.complete(
                b.nfsJaLancadas("11222333000181", pedido.nfs()).size()));
        assertEquals(1, relido.get(10, TimeUnit.SECONDS));
        b.close();
    }
}
