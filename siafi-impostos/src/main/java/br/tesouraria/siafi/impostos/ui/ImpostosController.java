package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoIndisponivelException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;

/**
 * Lógica da tela Impostos, sem Swing: roda a ação de um cartão no ExecutorSiafi (thread única) e traduz o resultado
 * em {@link EstadoImpostos}. Nunca repete uma ação sozinho. Um cartão reaberto depois de uma parada é uma nova
 * execução pedida pelo usuário.
 */
public final class ImpostosController {
    public static final String NAO_IMPLEMENTADO = "ainda não implementado nesta etapa.";

    private final EstadoImpostos estado;
    private final Map<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
    private final ExecutorSiafi executor;
    private final BiConsumer<String, Throwable> log;
    private final Permissions permissoes;
    private final Map<Fase, Permissions> permissoesPorFase = new EnumMap<>(Fase.class);
    private volatile Runnable aoMudar = () -> { };
    /** Torna atômicos "checar ocupado e mudar" em aplicarDados e "checar e iniciar" em executar (nunca aninha a trava da outra unidade). */
    private final Object trava = new Object();
    private volatile BooleanSupplier outraOcupada = () -> false;
    /**
     * O cartão cuja ação está no executor, do iniciar ao fim (inclusive enquanto ela espera o usuário, com o cartão em
     * AGUARDANDO_USUARIO): a pergunta da ação aparece dentro dele e nenhum outro cartão inicia nesse meio tempo.
     */
    private volatile Fase emExecucao;
    /** "Retornar ao SIAFI" em curso (não é de nenhum cartão, mas segura tudo como uma execução). */
    private volatile boolean retornando;
    private volatile Function<Navegador, String> retornoAoSiafi = nav -> nav.fecharAbasAlheias().mensagem();

    public ImpostosController(EstadoImpostos estado, Map<Fase, AcaoFase> acoes, ExecutorSiafi executor) {
        this(estado, acoes, executor, null, (codigo, erro) -> { });
    }

    /** {@code permissoes}: o que os Impostos podem fazer no SIAFI; o executor abre a sessão com elas. */
    public ImpostosController(EstadoImpostos estado, Map<Fase, AcaoFase> acoes, ExecutorSiafi executor,
                               Permissions permissoes) {
        this(estado, acoes, executor, permissoes, (codigo, erro) -> { });
    }

    public ImpostosController(EstadoImpostos estado, Map<Fase, AcaoFase> acoes, ExecutorSiafi executor,
                               Permissions permissoes, LogErros log) {
        this(estado, acoes, executor, permissoes, log::registrar);
    }

    private ImpostosController(EstadoImpostos estado, Map<Fase, AcaoFase> acoes, ExecutorSiafi executor,
                                Permissions permissoes, BiConsumer<String, Throwable> log) {
        this.permissoes = permissoes;
        this.estado = Objects.requireNonNull(estado);
        this.acoes.putAll(acoes);
        this.executor = Objects.requireNonNull(executor);
        this.log = log;
        estado.aoAndar(() -> aoMudar.run());
    }

    /** Permissões próprias de um cartão (por exemplo, as da DARF no cartão 4); os demais usam as padrão do construtor. */
    public void permissoesDaFase(Fase fase, Permissions p) { permissoesPorFase.put(fase, Objects.requireNonNull(p)); }

    public EstadoImpostos estado() { return estado; }

    public Unidade unidade() { return estado.unidade(); }

    /** Resultado de {@link #aplicarDados}: se valeu e o aviso para mostrar ao usuário (vazio se não há). */
    public record ResultadoAplicar(boolean aplicado, String aviso) { }

    /**
     * Guarda CNPJ, UG e período desta unidade. Recusa se há execução em andamento (aqui ou na outra unidade). CNPJ ou
     * período diferentes zeram o progresso dos beneficiários (são outros pagamentos).
     */
    public ResultadoAplicar aplicarDados(DadosUnidade novos) {
        Objects.requireNonNull(novos);
        String aviso = "";
        synchronized (trava) {
            if (ocupado()) {
                return new ResultadoAplicar(false, "Há uma execução em andamento; espere terminar para mudar a unidade.");
            }
            boolean mudouProcesso = !estado.dados().mesmoProcessoQue(novos);
            estado.dados(novos);
            if (mudouProcesso) {
                estado.reiniciarBeneficiarios();
                aviso = "O progresso dos beneficiários desta unidade foi zerado: o CNPJ ou o período mudou.";
            }
        }
        aoMudar.run();
        return new ResultadoAplicar(true, aviso);
    }

    public static final String NOVO_SEM_DADOS = "Informe o CNPJ da unidade em Configurações e aplique o período antes de "
            + "abrir um novo pagamento.";

    /**
     * Abre outro pagamento (outra DARF) no mesmo mês: os 4 cartões recomeçam em branco e o que já foi declarado e
     * preenchido fica registrado. Devolve nulo se abriu, ou o motivo da recusa (e nada muda).
     */
    public String novoPagamento() {
        synchronized (trava) {
            if (ocupado()) return "Há uma execução em andamento; espere terminar.";
            if (!estado.dados().prontoParaReinf()) return NOVO_SEM_DADOS;
            if (estado.numeroPagamento() > 1 && !estado.pagamentoComecou()) {
                return "O " + estado.numeroPagamento() + "º pagamento já está aberto e ainda não começou.";
            }
            estado.novoPagamento();
        }
        aoMudar.run();
        return null;
    }

    /** Há um pagamento aberto por engano para desfazer: do segundo em diante e sem nada feito nele. */
    public boolean podeVoltarAoPagamentoAnterior() {
        return estado.numeroPagamento() > 1 && !estado.pagamentoComecou() && !ocupado();
    }

    /** Desfaz o último {@link #novoPagamento} se nada foi feito nele; senão não faz nada. */
    public void voltarAoPagamentoAnterior() {
        synchronized (trava) {
            if (!podeVoltarAoPagamentoAnterior()) return;
            estado.voltarAoPagamentoAnterior();
        }
        aoMudar.run();
    }

    /** Só uma execução por vez no total: a tela liga aqui a verificação da outra unidade. */
    public void ocupadoNaOutra(BooleanSupplier outra) { this.outraOcupada = Objects.requireNonNull(outra); }

    /** Chamado (em qualquer thread) toda vez que o estado de algum cartão muda; a tela redesenha na thread dela. */
    public void aoMudar(Runnable r) { this.aoMudar = Objects.requireNonNull(r); }

    public static String titulo(Fase f) {
        return switch (f) {
            case PLANILHA -> "1. Conferir a planilha";
            case REINF -> "2. EFD-Reinf";
            case DCTFWEB -> "3. DCTFWeb (feito por você)";
            case GUIA_NP -> "4. Pagamento da DARF";
        };
    }

    /** O botão do cartão vale sem outra execução em curso; fora de ordem a tela pede confirmação antes. */
    public boolean podeExecutar(Fase f) {
        return !ocupado();
    }

    /**
     * Por que iniciar este cartão agora é fora de ordem (para a tela perguntar "executar mesmo assim?"); vazio se o
     * cartão anterior está concluído.
     */
    public String motivoDeForaDeOrdem(Fase f) {
        if (estado.aberta(f)) return "";
        Fase anterior = Fase.values()[f.ordinal() - 1];
        int n = anterior.ordinal() + 1;
        return switch (estado.situacao(anterior)) {
            case AGUARDANDO_USUARIO -> anterior == Fase.PLANILHA
                    ? "O cartão 1 ficou aguardando você por NP divergente."
                    : "O cartão " + n + " ficou aguardando você.";
            case PAROU -> "O cartão " + n + " parou.";
            default -> "O cartão " + n + " não foi concluído nesta sessão.";
        };
    }

    /**
     * Aceita uma planilha "- conferido" do disco para o EFD-Reinf. Devolve nulo se aceitou, ou a mensagem do erro (e
     * nada muda). Planilha diferente da guardada zera o progresso dos beneficiários.
     */
    public String aceitarPlanilhaConferida(java.nio.file.Path p) {
        if (ocupado()) return "Há uma execução em andamento; espere terminar.";
        try {
            if (br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.lerAbaReinf(p).isEmpty()) {
                return "A aba Reinf está vazia: não há pagamentos a declarar nesta planilha.";
            }
        } catch (RuntimeException e) {
            return e.getMessage() == null ? "Não consegui ler a planilha." : e.getMessage();
        }
        if (!java.util.Optional.of(p).equals(estado.planilhaConferida())) {
            estado.planilhaConferida(p);
            estado.reiniciarBeneficiarios();
        }
        aoMudar.run();
        return null;
    }

    /** Guarda o PDF da guia informado direto no cartão 4 (sem ter feito o cartão 3 nesta sessão). */
    public void aceitarGuia(java.nio.file.Path pdf) {
        if (ocupado()) return;
        estado.guiaPdf(pdf);
        aoMudar.run();
    }

    public boolean ocupado() {
        return ocupadoAqui() || outraOcupada.getAsBoolean();
    }

    /** O cartão cuja ação está rodando agora (vazio se nenhuma). */
    public java.util.Optional<Fase> emExecucao() { return java.util.Optional.ofNullable(emExecucao); }

    boolean ocupadoAqui() {
        if (emExecucao != null || retornando) return true;
        for (Fase f : Fase.values()) {
            if (estado.situacao(f) == Situacao.EM_ANDAMENTO) return true;
        }
        return false;
    }

    /**
     * Roda a ação do cartão. Cartão fechado ou outra execução em curso: não faz nada. A mudança de estado para
     * EM_ANDAMENTO acontece antes de devolver, na thread de quem chamou.
     */
    public CompletableFuture<Void> executar(Fase fase, Entrada entrada) {
        synchronized (trava) {
            if (!podeExecutar(fase)) return CompletableFuture.completedFuture(null);
            if (estado.situacao(fase) == Situacao.CONCLUIDO) estado.refazer(fase);
            estado.iniciar(fase);
            emExecucao = fase;
        }
        aoMudar.run();
        AcaoFase acao = acoes.getOrDefault(fase, (e, in, nav) -> {
            throw new ParadaNoSiafiException(titulo(fase) + ": " + NAO_IMPLEMENTADO, null);
        });
        return executor.<Void>executar(permissoesPorFase.getOrDefault(fase, permissoes), navegador -> {
            rodar(fase, acao, entrada, navegador);
            return null;
        }).exceptionally(erro -> {
            // a tarefa nem chegou a rodar (por exemplo, o Chrome não está aberto)
            emExecucao = null;
            Throwable causa = erro.getCause() != null ? erro.getCause() : erro;
            if (causa instanceof SessaoIndisponivelException s) {
                estado.parou(fase, titulo(fase), "Conexão com o Chrome", s.getMessage());
            } else {
                log.accept("ERRO_INESPERADO_IMPOSTOS", causa);
                estado.parou(fase, titulo(fase), "Erro inesperado (" + causa.getClass().getSimpleName() + ")",
                        "Veja o log técnico.");
            }
            aoMudar.run();
            return null;
        });
    }

    /**
     * Como {@link #executar}, mas continua de onde parou: a planilha retoma do arquivo de progresso; o Reinf segue na aba
     * do EFD-Reinf que já está aberta (sem passar pela Receita). Ocupado ou cartão fechado: nada.
     */
    public CompletableFuture<Void> continuar(Fase fase, Entrada entrada) {
        Entrada retomando = new Entrada(entrada.arquivo(), entrada.comecarNoBeneficiario(), entrada.diaVencimento(), true);
        return executar(fase, fase == Fase.REINF ? retomando.reaproveitandoAbaDoReinf() : retomando);
    }

    /** Apaga o arquivo de progresso da planilha para a próxima conferência começar do zero. Só com tudo livre. */
    public void recomecarDoZero(java.nio.file.Path planilha) {
        if (ocupado()) return;
        br.tesouraria.siafi.impostos.conferencia.ProgressoConferencia.apagar(planilha);
        estado.limparAndamentoPlanilha();
        estado.refazer(Fase.PLANILHA);
        aoMudar.run();
    }

    public static final String RETORNO_OCUPADO = "Há uma execução em andamento; espere terminar.";
    /** A sessão com o Chrome não abriu (Chrome fechado, porta sem resposta): nada foi tocado. */
    public static final String RETORNO_SEM_CHROME = "Não consegui falar com o Chrome da ferramenta; nada foi fechado.";

    /** Troca a operação do "Retornar ao SIAFI" (os testes usam uma falsa; a padrão é Navegador.fecharAbasAlheias). */
    public void retornoAoSiafi(Function<Navegador, String> operacao) {
        this.retornoAoSiafi = Objects.requireNonNull(operacao);
    }

    /**
     * "Retornar ao SIAFI" (cartão 4): fecha as outras abas do Chrome da ferramenta e traz a do SIAFI para a frente (sem
     * aba do SIAFI, deixa uma só e a leva ao endereço fixo de login; ver AbasAlheias), pelo executor e com as permissões do cartão 4. Recusa se há execução em andamento. Enquanto roda, nada mais
     * começa; não muda a situação nem os passos de nenhum cartão. Nunca completa com exceção: o erro vira mensagem.
     */
    public CompletableFuture<String> retornarAoSiafi() {
        synchronized (trava) {
            if (ocupado()) return CompletableFuture.completedFuture(RETORNO_OCUPADO);
            retornando = true;
        }
        aoMudar.run();
        Function<Navegador, String> operacao = retornoAoSiafi;
        CompletableFuture<String> tarefa;
        try {
            tarefa = executor.executar(permissoesPorFase.getOrDefault(Fase.GUIA_NP, permissoes), operacao);
        } catch (RuntimeException e) { // o executor já fechou (o app está saindo)
            tarefa = CompletableFuture.failedFuture(e);
        }
        return tarefa
                .handle((mensagem, erro) -> {
                    retornando = false;
                    String resposta = mensagem;
                    if (erro != null) {
                        Throwable causa = erro instanceof java.util.concurrent.CompletionException && erro.getCause() != null
                                ? erro.getCause() : erro;
                        log.accept("RETORNAR_SIAFI_FALHOU", causa);
                        resposta = causa instanceof br.tesouraria.siafi.core.navegacao.SessaoIndisponivelException
                                ? RETORNO_SEM_CHROME
                                : "Não consegui fechar as abas: " + causa.getClass().getSimpleName();
                    }
                    aoMudar.run();
                    return resposta;
                });
    }

    /** Pede para parar o cartão em andamento (a ação confere entre uma NP e outra). Sem efeito se ele não roda. */
    public void interromper(Fase f) {
        if (estado.situacao(f) != Situacao.EM_ANDAMENTO) return;
        estado.interromper();
        aoMudar.run();
    }

    /**
     * Cartão manual (DCTFWeb): não usa o Chrome nem o executor. Valida os passos e o PDF, grava no estado e conclui.
     * Entrada inválida: o estado não muda e a mensagem vai para quem chamou.
     */
    public void concluirManual(Fase fase, java.util.List<Boolean> marcados, java.nio.file.Path pdf) {
        if (fase != Fase.DCTFWEB || ocupado()) return;
        OrientacaoDctfweb.concluir(estado, marcados, pdf);
        aoMudar.run();
    }

    private void rodar(Fase fase, AcaoFase acao, Entrada entrada, Navegador navegador) {
        try {
            acao.executar(estado, entrada, navegador);
            if (estado.situacao(fase) == Situacao.EM_ANDAMENTO) estado.concluir(fase);
        } catch (ParadaNoSiafiException p) {
            log.accept("IMPOSTOS_PAROU", p);
            estado.parou(fase, titulo(fase), p.onde(), p.respostaSiafi() == null ? "" : p.respostaSiafi());
        } catch (RuntimeException | Error e) {
            log.accept("ERRO_INESPERADO_IMPOSTOS", e);
            estado.parou(fase, titulo(fase), "Erro inesperado (" + e.getClass().getSimpleName() + ")",
                    "Veja o log técnico.");
        } finally {
            emExecucao = null;
            aoMudar.run();
        }
    }

    /** Estado do cartão, "o que é seu agora" e, quando parou, tela, passo e o que o SIAFI respondeu. */
    public String textoDoCartao(Fase f) {
        StringBuilder t = new StringBuilder(rotulo(estado.situacao(f)));
        if (estado.desatualizada(f)) t.append(" (desatualizado: um cartão anterior foi refeito)");
        estado.oQueESeu(f).ifPresent(s -> t.append("\nAgora é seu: ").append(s));
        estado.resumo(f).ifPresent(r -> t.append("\n").append(r));
        estado.parada(f).ifPresent(p -> {
            t.append("\nTela: ").append(p.tela());
            t.append("\nPasso: ").append(p.passo());
            if (!p.mensagem().isBlank()) t.append("\nO SIAFI respondeu: ").append(p.mensagem());
        });
        if (!estado.aberta(f)) t.append("\nRecomendado: conclua o cartão anterior antes (ao iniciar, o app pede confirmação).");
        return t.toString();
    }

    /**
     * O texto do cartão na tela dos passos: a situação e o resumo (resultado, divergências, tempos). Sem "Agora é seu"
     * (o passo ESPERANDO_VOCE e a caixa do cartão dizem isso) e sem os detalhes técnicos da parada (Tela, Passo, o que
     * o SIAFI respondeu), que a tela mostra recolhidos. Sem passo ESPERANDO_VOCE, o que é do usuário vai junto da
     * situação; parada sem passo ERRO (parou antes do primeiro passo) traz o motivo.
     */
    public String textoResumido(Fase f) {
        StringBuilder t = new StringBuilder(textoSituacao(f));
        estado.resumo(f).ifPresent(r -> t.append("\n").append(r));
        String r = recomendacao(f);
        if (!r.isEmpty()) t.append("\n").append(r);
        return t.toString();
    }

    /** Só a linha de situação de {@link #textoResumido}: sem o resumo e sem a recomendação (a tela os põe à parte). */
    public String textoSituacao(Fase f) {
        java.util.List<Passo> passos = estado.passos(f);
        StringBuilder t = new StringBuilder(rotulo(estado.situacao(f)));
        if (estado.desatualizada(f)) t.append(" (desatualizado: um cartão anterior foi refeito)");
        boolean temSeu = passos.stream().anyMatch(p -> p.estado() == EstadoPasso.ESPERANDO_VOCE);
        if (!temSeu) estado.oQueESeu(f).ifPresent(s -> t.append(": ").append(s));
        boolean temErro = passos.stream().anyMatch(p -> p.estado() == EstadoPasso.ERRO);
        if (!temErro) estado.parada(f).ifPresent(p -> t.append(": ").append(p.passo()));
        return t.toString();
    }

    /** A recomendação de ordem (uma linha), ou vazio quando o cartão anterior já está concluído. */
    public String recomendacao(Fase f) {
        return estado.aberta(f) ? ""
                : "Recomendado: conclua o cartão anterior antes (ao iniciar, o app pede confirmação).";
    }

    public static String rotulo(Situacao s) {
        return switch (s) {
            case PENDENTE -> "Pendente";
            case EM_ANDAMENTO -> "Em andamento";
            case AGUARDANDO_USUARIO -> "Aguardando você";
            case PAROU -> "Parou";
            case CONCLUIDO -> "Concluído";
        };
    }
}
