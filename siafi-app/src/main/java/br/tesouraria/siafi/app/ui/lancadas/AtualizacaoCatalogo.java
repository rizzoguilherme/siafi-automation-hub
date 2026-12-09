package br.tesouraria.siafi.app.ui.lancadas;

import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.GarantirUg;
import br.tesouraria.siafi.core.telas.UgReader;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.catalogo.CatalogoNpService;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * "Atualizar catálogo de NPs", sem toolkit: para cada unidade (Matriz e Secundária, com a UG definida na tela dos
 * Impostos) garante a UG do SIAFI, só com o Sim do usuário, e roda a varredura do catálogo. Uma unidade cuja troca o
 * usuário recusa é pulada; qualquer outra parada encerra tudo, sem tentar de novo, e fica em {@link #parada()} (unidade,
 * página, NPs guardadas) para o usuário {@linkplain #continuar continuar dali}. Roda no executor do SIAFI, então
 * nunca ao mesmo tempo que a Liquidação ou os Impostos.
 */
public final class AtualizacaoCatalogo {
    /** Uma unidade a varrer. {@code ug} vazia = a UG em que o SIAFI está (sem troca). */
    public record Alvo(String nome, String ug) {}

    /** O usuário autoriza trocar a UG do SIAFI para varrer a unidade? */
    @FunctionalInterface
    public interface Perguntas {
        boolean trocarUg(String unidade, String ugAtual, String ugDesejada);
    }

    /** A varredura de uma UG (a real é {@link CatalogoNpService#varrer}; os testes trocam). */
    @FunctionalInterface
    public interface Varredura {
        CatalogoNpService.Resultado varrer(Navegador navegador, String ug, boolean relerTodas, int paginaInicial,
                                           CatalogoNpService.Progresso progresso, Consumer<String> andamento,
                                           BooleanSupplier interromper);
    }

    /**
     * Onde a última atualização parou por erro (SIAFI, rede, sessão): a unidade, a página e quantas NPs daquela unidade
     * já ficaram guardadas. {@link #continuar} segue dali, sem refazer o que já está no catálogo.
     */
    public record Parada(List<Alvo> alvos, boolean relerTodas, int alvo, int pagina, int paginas, int guardadas,
                         String ultimaGuardada, String resumoAntes) {
        public String unidade() {
            return alvos.get(alvo).nome();
        }
    }

    /** Garante a UG (a real é {@link GarantirUg}); os testes trocam. */
    @FunctionalInterface
    public interface Ug {
        void garantir(Navegador navegador, String ug, GarantirUg.ConfirmacaoDeUg confirmacao);
    }

    private final ExecutorSiafi executor;
    private final Varredura varredura;
    private final Ug ug;
    private final AtomicBoolean interromper = new AtomicBoolean();
    private volatile Parada parada;

    public AtualizacaoCatalogo(ExecutorSiafi executor, NpCatalogoRepository catalogo) {
        this(executor, (nav, u, reler, pagina, progresso, andamento, parar) -> CatalogoNpService.varrer(nav, u,
                catalogo, reler, pagina, progresso, andamento, parar, Clock.systemDefaultZone()),
                (nav, u, c) -> new GarantirUg(nav).garantir(u, c));
    }

    AtualizacaoCatalogo(ExecutorSiafi executor, Varredura varredura, Ug ug) {
        this.executor = executor;
        this.varredura = varredura;
        this.ug = ug;
    }

    /** Pede para parar entre uma NP e outra; o que já foi lido fica no catálogo. */
    public void interromper() {
        interromper.set(true);
    }

    /** Onde a última atualização parou por erro, se parou. */
    public Optional<Parada> parada() {
        return Optional.ofNullable(parada);
    }

    /** O futuro traz o resumo, uma linha por unidade; falha com a parada se o SIAFI respondeu com erro. */
    public CompletableFuture<String> atualizar(List<Alvo> alvos, boolean relerTodas, Perguntas perguntas,
                                               Consumer<String> andamento) {
        interromper.set(false);
        parada = null;
        return executor.executar(DhPermissions.padrao(),
                nav -> rodar(nav, List.copyOf(alvos), relerTodas, 0, 1, 0, "", perguntas, andamento));
    }

    /** Segue da unidade e da página em que a última atualização parou. Só com o clique do usuário. */
    public CompletableFuture<String> continuar(Perguntas perguntas, Consumer<String> andamento) {
        Parada p = parada;
        if (p == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Não há atualização parada para continuar."));
        }
        interromper.set(false);
        return executor.executar(DhPermissions.padrao(), nav -> retomar(nav, p, perguntas, andamento));
    }

    String retomar(Navegador navegador, Parada p, Perguntas perguntas, Consumer<String> andamento) {
        parada = null;
        return rodar(navegador, p.alvos(), p.relerTodas(), p.alvo(), p.pagina(), p.guardadas(), p.resumoAntes(),
                perguntas, andamento);
    }

    String rodar(Navegador navegador, List<Alvo> alvos, boolean relerTodas, Perguntas perguntas,
                 Consumer<String> andamento) {
        parada = null;
        return rodar(navegador, List.copyOf(alvos), relerTodas, 0, 1, 0, "", perguntas, andamento);
    }

    String rodar(Navegador navegador, List<Alvo> alvos, boolean relerTodas, int primeiroAlvo, int paginaInicial,
                 int guardadasAntes, String resumoAntes, Perguntas perguntas, Consumer<String> andamento) {
        StringBuilder resumo = new StringBuilder(resumoAntes);
        for (int a = primeiroAlvo; a < alvos.size(); a++) {
            Alvo alvo = alvos.get(a);
            boolean retomada = a == primeiroAlvo;
            int pagina = retomada ? paginaInicial : 1;
            int jaGuardadas = retomada ? guardadasAntes : 0;
            CatalogoNpService.Progresso progresso = new CatalogoNpService.Progresso();
            if (interromper.get()) {
                resumo.append(alvo.nome()).append(": não varrida (interrompida por você).\n");
                continue;
            }
            try {
                String ugDaVarredura = alvo.ug().strip();
                if (ugDaVarredura.isEmpty()) {
                    ugDaVarredura = UgReader.lerLogada(navegador).orElseThrow(() -> new ParadaNoSiafiException(
                            "Não consegui ler a UG no cabeçalho do SIAFI; o catálogo não foi atualizado.", null));
                } else {
                    andamento.accept(alvo.nome() + ": conferindo a UG do SIAFI...");
                    boolean[] recusou = {false};
                    try {
                        ug.garantir(navegador, ugDaVarredura, (atual, desejada) -> {
                            boolean sim = perguntas.trocarUg(alvo.nome(), atual, desejada);
                            recusou[0] = !sim;
                            return sim;
                        });
                    } catch (ParadaNoSiafiException e) {
                        if (recusou[0]) {
                            resumo.append(alvo.nome()).append(": pulada (você não trocou a UG do SIAFI).\n");
                            continue;
                        }
                        throw e;
                    }
                }
                CatalogoNpService.Resultado r = varredura.varrer(navegador, ugDaVarredura, relerTodas, pagina, progresso,
                        texto -> andamento.accept(alvo.nome() + ": " + texto), interromper::get);
                resumo.append(alvo.nome()).append(": ").append(jaGuardadas + r.lidas()).append(" NP(s) lida(s), ")
                        .append(r.jaConhecidas()).append(" já conhecida(s), de ").append(r.nps())
                        .append(retomada && pagina > 1 ? " NP(s) a partir da página " + pagina : " NP(s) do ano")
                        .append(r.interrompida() ? " (interrompida por você)" : "").append(".\n");
            } catch (RuntimeException e) {
                parada = new Parada(alvos, relerTodas, a, progresso.pagina() > 0 ? progresso.pagina() : pagina,
                        progresso.paginas(), jaGuardadas + progresso.guardadas(), progresso.ultimaGuardada(),
                        resumo.toString());
                throw e;
            }
        }
        return resumo.toString().strip();
    }
}
