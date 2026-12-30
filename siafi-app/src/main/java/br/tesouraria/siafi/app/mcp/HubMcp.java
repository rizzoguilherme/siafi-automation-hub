package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.app.dados.Armazenamento;
import br.tesouraria.siafi.app.dados.SqliteDatabase;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.SessaoSiafi;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.fluxo.Resumo;

import java.io.IOException;
import java.io.PrintStream;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Entrada do servidor MCP do Hub (ver docs/mcp.md). Fala pela entrada e saída padrão e usa o Chrome já aberto e logado
 * pelo usuário. Sem argumentos só consulta; {@code --preencher} oferece também a preencher_liquidacao.
 */
public final class HubMcp {
    private HubMcp() {}

    public static void main(String[] args) throws IOException {
        PrintStream protocolo = System.out;
        System.setOut(System.err); // a saída padrão é só do protocolo: qualquer outro texto iria estragar as mensagens
        AtomicBoolean semBanco = new AtomicBoolean();
        Armazenamento dados = Armazenamento.abrir(SqliteDatabase.caminhoPadrao(), aviso -> semBanco.set(true));
        FerramentasSiafi ferramentas = new FerramentasSiafi((permissoes, acao) -> {
            try (SessaoSiafi sessao = SessaoSiafi.abrir(ChromeLauncher.PORTA_PADRAO, Duration.ofSeconds(15), permissoes)) {
                return acao.apply(sessao.navegador());
            }
        }, new HistoricoLocal(dados, semBanco), Arrays.asList(args).contains("--preencher"), LocalDate::now);
        new ServidorMcp(ferramentas.todas(), FerramentasSiafi.INSTRUCOES,
                e -> LogErros.padrao().registrar("MCP_ERRO_INESPERADO", e)).atender(System.in, protocolo);
        dados.close();
    }

    /** Usa os dados locais na thread deles. {@code semBanco} só é lido lá, depois da tentativa de abrir. */
    private record HistoricoLocal(Armazenamento dados, AtomicBoolean semBanco) implements FerramentasSiafi.Historico {
        @Override public Optional<String> alertaDeOptante(Resumo r) {
            return naThread(() -> dados.alertaDeClassificacao(r.leitura().ug(), r.pedido().ne().formatado(), r.pedido().cnpj(),
                    false));
        }

        @Override public List<String> notasJaLancadas(Resumo r) {
            return naThread(() -> dados.nfsJaLancadas(r.pedido().cnpj(), r.pedido().nfs()).stream()
                    .map(DhLancadaRepository.NfJaLancada::aviso).toList());
        }

        @Override public void registrarPreenchida(Resumo r) {
            String favorecido = r.leitura().documentoFavorecido();
            naThread(() -> dados.registrarPreenchida(r.pedido(), favorecido.isBlank() ? null : favorecido, r.leitura().ug(),
                    r.tipo()));
        }

        private <T> T naThread(Supplier<T> tarefa) {
            return CompletableFuture.supplyAsync(() -> {
                if (semBanco.get()) {
                    throw new IllegalStateException("Dados locais indisponíveis.");
                }
                return tarefa.get();
            }, dados.executor()).join();
        }
    }
}
