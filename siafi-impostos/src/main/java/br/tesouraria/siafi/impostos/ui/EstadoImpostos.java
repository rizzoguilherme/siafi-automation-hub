package br.tesouraria.siafi.impostos.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.LongSupplier;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.RegistroDoMes;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.conferencia.Andamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

/**
 * Estado em memória dos 4 cartões e dos dados compartilhados entre eles. Todos os métodos são
 * sincronizados: a thread do executor escreve e a thread do Swing lê. Os valores devolvidos são
 * imutáveis. A mensagem de parada é guardada como veio; filtrar dados sensíveis é da camada de log.
 */
public final class EstadoImpostos {
    private final Map<Fase, Situacao> situacoes = new EnumMap<>(Fase.class);
    private final Map<Fase, Boolean> desatualizadas = new EnumMap<>(Fase.class);
    private final Map<Fase, Parada> paradas = new EnumMap<>(Fase.class);
    private final Map<Fase, String> oQueESeu = new EnumMap<>(Fase.class);
    private final Map<Fase, String> resumos = new EnumMap<>(Fase.class);
    private final Map<Fase, List<Passo>> passos = new EnumMap<>(Fase.class);
    private Path planilhaConferida;
    private final Unidade unidade;
    private DadosUnidade dados = DadosUnidade.VAZIO;
    private Integer beneficiarioAtual;
    private Integer proximoBeneficiario;
    private Path guiaPdf;
    private final Path pastaDoRegistro;
    private RegistroDoMes registro = RegistroDoMes.emMemoria();
    private int geracao;
    private String andEtapa = "";
    private int andTotal;
    private final List<Andamento.NpLida> andLidas = new ArrayList<>();
    private final List<String> andAvisos = new ArrayList<>();
    private long andUltimoMs;
    private int andLidasNaExecucao;
    private long andSomaMs;
    private final Map<String, Long> andSomaPorEtapa = new java.util.LinkedHashMap<>();
    private volatile Runnable gancho = () -> { };
    private volatile boolean interrompida;

    /** Sem argumento vale a Matriz. */
    public EstadoImpostos() {
        this(Unidade.MATRIZ);
    }

    /** Um estado por unidade: planilha, guia e beneficiários de uma não aparecem na outra. */
    public EstadoImpostos(Unidade unidade) {
        this(unidade, null);
    }

    /** {@code pastaDoRegistro}: onde guardar o {@link RegistroDoMes} da unidade; nula, ele vale só nesta sessão. */
    public EstadoImpostos(Unidade unidade, Path pastaDoRegistro) {
        this.unidade = Objects.requireNonNull(unidade);
        this.pastaDoRegistro = pastaDoRegistro;
        for (Fase f : Fase.values()) {
            situacoes.put(f, Situacao.PENDENTE);
            desatualizadas.put(f, false);
            passos.put(f, new ArrayList<>(CatalogoDePassos.de(f)));
        }
    }

    public synchronized Situacao situacao(Fase f) { return situacoes.get(f); }

    /** "Aberto" é o recomendado: o primeiro sempre; os demais quando o anterior está concluído. Não impede iniciar. */
    public synchronized boolean aberta(Fase f) {
        int i = f.ordinal();
        return i == 0 || situacoes.get(Fase.values()[i - 1]) == Situacao.CONCLUIDO;
    }

    /** Concluída, mas uma fase anterior foi refeita depois: o resultado pode estar velho. */
    public synchronized boolean desatualizada(Fase f) { return desatualizadas.get(f); }

    /**
     * A etapa em que o usuário está: a que roda; senão a última já mexida que não terminou (parou ou espera o
     * usuário); com ela concluída, a primeira que ficou desatualizada ou a seguinte. Tudo concluído: a última.
     */
    public synchronized Fase etapaAtual() {
        Fase ultima = null;
        for (Fase f : Fase.values()) {
            if (situacoes.get(f) == Situacao.EM_ANDAMENTO) return f;
            if (situacoes.get(f) != Situacao.PENDENTE) ultima = f;
        }
        if (ultima == null) return Fase.PLANILHA;
        if (situacoes.get(ultima) != Situacao.CONCLUIDO) return ultima;
        if (desatualizadas.containsValue(true)) {
            for (Fase f : Fase.values()) {
                if (situacoes.get(f) != Situacao.CONCLUIDO || desatualizadas.get(f)) return f;
            }
        }
        return Fase.values()[Math.min(ultima.ordinal() + 1, Fase.values().length - 1)];
    }

    public synchronized void iniciar(Fase f) {
        // Fora de ordem é permitido: quem decide (e pede a confirmação do usuário) é o controlador com a tela.
        mudar(f, Situacao.EM_ANDAMENTO);
        resumos.remove(f);
        passos.put(f, new ArrayList<>(CatalogoDePassos.de(f)));
        if (f == Fase.PLANILHA) {
            // ao retomar, a ação recebe as NPs antigas de volta pelos eventos npLida: zerar é seguro
            limparAndamentoPlanilha();
        }
    }

    /** O usuário pediu para parar a conferência; ela confere isto entre uma NP e outra. */
    public void interromper() { interrompida = true; }

    public boolean interrompida() { return interrompida; }

    /** Zera tudo o que a tela mostra do cartão 1 (etapa, total, NPs lidas, avisos) e a bandeira de interrupção. */
    public synchronized void limparAndamentoPlanilha() {
        andEtapa = "";
        andTotal = 0;
        andLidas.clear();
        andAvisos.clear();
        andUltimoMs = 0;
        andLidasNaExecucao = 0;
        andSomaMs = 0;
        andSomaPorEtapa.clear();
        interrompida = false;
    }

    /**
     * Resumo dos tempos das NPs lidas no SIAFI nesta execução (as reaproveitadas da retomada não contam), só para a
     * tela: tempo total, média por NP e as 3 etapas mais lentas (média por NP). Vazio se nenhuma foi lida.
     */
    public synchronized String resumoDeTempos() {
        if (andLidasNaExecucao == 0) return "";
        long media = andSomaMs / andLidasNaExecucao;
        List<Map.Entry<String, Long>> etapas = new ArrayList<>(andSomaPorEtapa.entrySet());
        etapas.sort((a, b) -> Long.compare(b.getValue(), a.getValue())); // estável: empate mantém a ordem de leitura
        StringBuilder lentas = new StringBuilder();
        for (int i = 0; i < Math.min(3, etapas.size()); i++) {
            if (i > 0) lentas.append(", ");
            lentas.append(etapas.get(i).getKey()).append(' ')
                    .append(TempoTexto.duracao(etapas.get(i).getValue() / andLidasNaExecucao));
        }
        return "Tempo: " + TempoTexto.duracao(andSomaMs) + " no total; média " + TempoTexto.duracao(media)
                + " por NP; mais lentas: " + lentas;
    }

    /**
     * O cartão passa a esperar o usuário. O trabalho da ferramenta que ainda estava EM_CURSO neste cartão acabou
     * (por exemplo, a conferência terminou e restou só o aviso de divergência): vira OK. Os passos que esperam o
     * usuário (ESPERANDO_VOCE) ficam como estão.
     */
    public void aguardarUsuario(Fase f, String oQueESeu) {
        Objects.requireNonNull(oQueESeu);
        synchronized (this) {
            mudar(f, Situacao.AGUARDANDO_USUARIO);
            this.oQueESeu.put(f, oQueESeu);
            List<Passo> lista = passos.get(f);
            for (int i = 0; i < lista.size(); i++) {
                if (lista.get(i).estado() == EstadoPasso.EM_CURSO) {
                    lista.set(i, lista.get(i).com(EstadoPasso.OK, lista.get(i).detalhe()));
                }
            }
        }
        gancho.run();
    }

    /**
     * O usuário respondeu e o fluxo segue: o cartão volta a EM_ANDAMENTO SEM apagar os passos nem o resumo (ao contrário
     * de {@link #iniciar}, que recomeça o cartão). Quem chama marca o passo seguinte com {@link #avancarPara}.
     */
    public void retomar(Fase f) {
        synchronized (this) {
            mudar(f, Situacao.EM_ANDAMENTO);
        }
        gancho.run();
    }

    public synchronized void parou(Fase f, String tela, String passo, String mensagem) {
        if (passo == null) passo = ""; // passo nulo não pode esconder o motivo real da parada
        mudar(f, Situacao.PAROU);
        paradas.put(f, new Parada(tela, passo, mensagem));
        // o passo que estava rodando (ou esperando o usuário) é onde parou; o motivo é o passo da parada
        List<Passo> lista = passos.get(f);
        for (int i = 0; i < lista.size(); i++) {
            EstadoPasso e = lista.get(i).estado();
            if (e == EstadoPasso.EM_CURSO || e == EstadoPasso.ESPERANDO_VOCE) {
                lista.set(i, lista.get(i).com(EstadoPasso.ERRO, passo));
                break;
            }
        }
    }

    public synchronized void concluir(Fase f) {
        mudar(f, Situacao.CONCLUIDO);
        desatualizadas.put(f, false);
        concluirNaLista(f);
    }

    /**
     * Volta o cartão a PENDENTE, com os passos do catálogo. Fases seguintes já concluídas continuam concluídas, só
     * marcadas como desatualizadas. Dados compartilhados e o progresso dos beneficiários não são apagados.
     */
    public synchronized void refazer(Fase f) {
        mudar(f, Situacao.PENDENTE);
        resumos.remove(f);
        // cartão pendente não mostra passos (OK/ERRO) de uma execução anterior
        passos.put(f, new ArrayList<>(CatalogoDePassos.de(f)));
        for (Fase seguinte : Fase.values()) {
            if (seguinte.ordinal() > f.ordinal() && situacoes.get(seguinte) == Situacao.CONCLUIDO) {
                desatualizadas.put(seguinte, true);
            }
        }
    }

    private void mudar(Fase f, Situacao nova) {
        situacoes.put(f, nova);
        paradas.remove(f);
        oQueESeu.remove(f);
    }

    // Passos do cartão (o fluxo marca; a tela só lê). Cada evento chama o gancho, fora do bloqueio.

    /** Cópia imutável dos passos do cartão, na ordem. */
    public synchronized List<Passo> passos(Fase f) { return List.copyOf(passos.get(f)); }

    /** Muda o estado e o detalhe de um passo. Id desconhecido: nada muda. */
    public void passo(Fase f, String id, EstadoPasso estado, String detalhe) {
        Objects.requireNonNull(estado);
        Objects.requireNonNull(detalhe);
        synchronized (this) {
            List<Passo> lista = passos.get(f);
            int i = indice(lista, id);
            if (i < 0) return;
            lista.set(i, lista.get(i).com(estado, detalhe));
        }
        gancho.run();
    }

    /** Os passos anteriores a {@code id} que ainda não terminaram viram OK; {@code id} vira EM_CURSO. */
    public void avancarPara(Fase f, String id, String detalhe) {
        Objects.requireNonNull(detalhe);
        synchronized (this) {
            List<Passo> lista = passos.get(f);
            int alvo = indice(lista, id);
            if (alvo < 0) return;
            for (int i = 0; i < alvo; i++) {
                EstadoPasso e = lista.get(i).estado();
                if (e == EstadoPasso.PENDENTE || e == EstadoPasso.EM_CURSO || e == EstadoPasso.ESPERANDO_VOCE) {
                    lista.set(i, lista.get(i).com(EstadoPasso.OK, lista.get(i).detalhe()));
                }
            }
            lista.set(alvo, lista.get(alvo).com(EstadoPasso.EM_CURSO, detalhe));
        }
        gancho.run();
    }

    /** De {@code deId} em diante volta a PENDENTE com o detalhe vazio (a cada beneficiário do Reinf). */
    public void reiniciarPassos(Fase f, String deId) {
        synchronized (this) {
            List<Passo> lista = passos.get(f);
            int de = indice(lista, deId);
            if (de < 0) return;
            for (int i = de; i < lista.size(); i++) lista.set(i, lista.get(i).com(EstadoPasso.PENDENTE, ""));
        }
        gancho.run();
    }

    /** Tudo que não deu erro vira OK. */
    public void concluirPassos(Fase f) {
        synchronized (this) {
            concluirNaLista(f);
        }
        gancho.run();
    }

    private void concluirNaLista(Fase f) {
        List<Passo> lista = passos.get(f);
        for (int i = 0; i < lista.size(); i++) {
            if (lista.get(i).estado() != EstadoPasso.ERRO) {
                lista.set(i, lista.get(i).com(EstadoPasso.OK, lista.get(i).detalhe()));
            }
        }
    }

    private static int indice(List<Passo> lista, String id) {
        for (int i = 0; i < lista.size(); i++) if (lista.get(i).id().equals(id)) return i;
        return -1;
    }

    public synchronized Optional<Parada> parada(Fase f) { return Optional.ofNullable(paradas.get(f)); }

    public synchronized Optional<String> oQueESeu(Fase f) { return Optional.ofNullable(oQueESeu.get(f)); }

    /** Texto de resultado do cartão (por exemplo, o resumo da conferência), mostrado enquanto ele não é refeito. */
    public synchronized Optional<String> resumo(Fase f) { return Optional.ofNullable(resumos.get(f)); }
    public synchronized void resumo(Fase f, String texto) { resumos.put(f, Objects.requireNonNull(texto)); }

    // Andamento do cartão 1 (conferência da planilha)

    /**
     * Foto imutável do andamento: etapa atual, total de NPs, NPs já lidas, hora (ms) do último evento e os avisos
     * pontuais (progresso descartado, falha ao gravar o progresso), que ficam até o cartão ser refeito.
     */
    public record AndamentoPlanilha(String etapa, int total, List<Andamento.NpLida> lidas, long ultimoEventoMs,
                                    List<String> avisos, int lidasNaExecucao, long somaMs) { }

    /** Vazio (etapa "", total 0) até o primeiro evento; sobrevive a uma parada, zera em {@code iniciar(PLANILHA)}. */
    public synchronized AndamentoPlanilha andamentoPlanilha() {
        return new AndamentoPlanilha(andEtapa, andTotal, List.copyOf(andLidas), andUltimoMs, List.copyOf(andAvisos),
                andLidasNaExecucao, andSomaMs);
    }

    /** Liga o gancho chamado a cada evento de andamento (pode ser em outra thread); o controlador liga em aoMudar. */
    public void aoAndar(Runnable gancho) { this.gancho = Objects.requireNonNull(gancho); }

    /** Grava os eventos da conferência neste estado e chama o gancho. */
    public Andamento andamentoDaPlanilha(LongSupplier agoraMs) {
        Objects.requireNonNull(agoraMs);
        return new Andamento() {
            @Override public boolean interrompido() { return interrompida; }
            @Override public void etapa(String texto) {
                gravar(() -> andEtapa = texto, agoraMs);
            }
            @Override public void aviso(String texto) {
                gravar(() -> { andAvisos.add(texto); andEtapa = texto; }, agoraMs);
            }
            @Override public void total(int nps) {
                gravar(() -> andTotal = nps, agoraMs);
            }
            @Override public void passo(String id, String detalhe) {
                avancarPara(Fase.PLANILHA, id, detalhe);
            }
            @Override public void tempoNp(int np, long duracaoMs, Map<String, Long> msPorEtapa) {
                gravar(() -> {
                    andLidasNaExecucao++;
                    andSomaMs += duracaoMs;
                    msPorEtapa.forEach((etapa, ms) -> andSomaPorEtapa.merge(etapa, ms, Long::sum));
                }, agoraMs);
            }
            @Override public void npLida(NpLida lida) {
                gravar(() -> andLidas.add(lida), agoraMs);
            }
        };
    }

    private void gravar(Runnable alteracao, LongSupplier agoraMs) {
        synchronized (this) {
            alteracao.run();
            andUltimoMs = agoraMs.getAsLong();
        }
        gancho.run(); // fora do bloqueio: a tela pode ler o estado
    }

    // Dados compartilhados

    public synchronized Optional<Path> planilhaConferida() { return Optional.ofNullable(planilhaConferida); }
    public synchronized void planilhaConferida(Path p) { this.planilhaConferida = p; }

    public Unidade unidade() { return unidade; }

    /** CNPJ, UG e período desta unidade (nunca nulo; campos vazios se não preenchidos). */
    public synchronized DadosUnidade dados() { return dados; }
    /** CNPJ ou período diferentes trazem o registro de pagamentos daquele mês. */
    public synchronized void dados(DadosUnidade d) {
        boolean outroProcesso = !dados.mesmoProcessoQue(Objects.requireNonNull(d));
        this.dados = d;
        if (outroProcesso) registro = RegistroDoMes.abrir(pastaDoRegistro, unidade, d);
    }

    // Mais de um pagamento (DARF) no mesmo mês

    /** Número do pagamento em curso no mês (1 no primeiro). */
    public synchronized int numeroPagamento() { return registro.numero(); }

    /** Sobe a cada troca de pagamento: a tela compara para saber quando limpar os campos dela. */
    public synchronized int geracao() { return geracao; }

    /** Algo já foi feito no pagamento em curso, nesta sessão ou numa anterior. */
    public synchronized boolean pagamentoComecou() {
        return registro.temAlgoNoAtual() || planilhaConferida != null || guiaPdf != null
                || situacoes.values().stream().anyMatch(s -> s != Situacao.PENDENTE);
    }

    /** Começa outro pagamento do mesmo mês: cartões, planilha e guia em branco; os dados da unidade e o registro ficam. */
    public synchronized void novoPagamento() {
        registro.novoPagamento();
        limparCartoes();
    }

    /** Volta ao pagamento anterior quando o em curso foi aberto por engano (nada feito nele). */
    public synchronized void voltarAoPagamentoAnterior() {
        registro.voltarAoAnterior();
        limparCartoes();
    }

    private void limparCartoes() {
        geracao++;
        for (Fase f : Fase.values()) {
            mudar(f, Situacao.PENDENTE);
            desatualizadas.put(f, false);
            resumos.remove(f);
            passos.put(f, new ArrayList<>(CatalogoDePassos.de(f)));
        }
        planilhaConferida = null;
        guiaPdf = null;
        reiniciarBeneficiarios();
        limparAndamentoPlanilha();
    }

    /** Uma linha por pagamento anterior do mês, sem CNPJ nem valor. */
    public synchronized List<String> pagamentosAnteriores() { return registro.resumoDosAnteriores(); }

    /** O registro do mês não pôde ser lido ou guardado; vazio se está tudo certo. */
    public synchronized String avisoDoRegistro() { return registro.aviso(); }

    /** Em qual pagamento do mês esta guia já foi preenchida no SIAFI; vazio se em nenhum. */
    public synchronized OptionalInt pagamentoDaGuia(String docN) { return registro.pagamentoDaGuia(docN); }

    public synchronized void guiaPreenchida(String docN) { registro.guiaPreenchida(docN); }

    public synchronized void declaradas(List<RegistroReinf> linhas) { registro.declaradas(linhas); }

    /** A linha foi declarada num pagamento anterior do mês (o em curso não conta: a retomada dele não muda de lista). */
    public synchronized boolean declaradaAntes(RegistroReinf linha) {
        return registro.pagamentoDaLinha(linha).orElse(registro.numero()) < registro.numero();
    }

    public synchronized boolean beneficiarioDeclaradoAntes(String cnpj) {
        return registro.pagamentoDoBeneficiario(cnpj).orElse(registro.numero()) < registro.numero();
    }

    /** O beneficiário já foi enviado no pagamento em curso. */
    public synchronized boolean beneficiarioDeclaradoNoAtual(String cnpj) {
        return registro.pagamentoDoBeneficiario(cnpj).orElse(0) == registro.numero();
    }

    public synchronized boolean temDeclaradoAntes() { return registro.temDeclaradoAntes(); }

    /** Período (MM/AAAA) dos dados da unidade; vazio se em branco. */
    public synchronized Optional<String> periodo() {
        return dados.periodo().isBlank() ? Optional.empty() : Optional.of(dados.periodo());
    }

    /** CNPJ da unidade (só números), para o Reinf; vazio se em branco. */
    public synchronized Optional<String> cnpjBatalhao() {
        return dados.cnpj().isBlank() ? Optional.empty() : Optional.of(dados.cnpj());
    }

    public synchronized Optional<Path> guiaPdf() { return Optional.ofNullable(guiaPdf); }
    public synchronized void guiaPdf(Path p) { this.guiaPdf = p; }

    public synchronized OptionalInt beneficiarioAtual() {
        return beneficiarioAtual == null ? OptionalInt.empty() : OptionalInt.of(beneficiarioAtual);
    }

    /** Primeiro beneficiário ainda não enviado (base 1); vazio se nenhum foi concluído ou iniciado. */
    public synchronized OptionalInt proximoBeneficiario() {
        return proximoBeneficiario == null ? OptionalInt.empty() : OptionalInt.of(proximoBeneficiario);
    }

    public synchronized void iniciarBeneficiario(int n) {
        beneficiarioAtual = n;
        if (proximoBeneficiario == null || n > proximoBeneficiario) proximoBeneficiario = n;
    }

    public synchronized void concluirBeneficiario(int n) {
        beneficiarioAtual = null;
        if (proximoBeneficiario == null || n + 1 > proximoBeneficiario) proximoBeneficiario = n + 1;
    }

    /** Esquece o progresso do Reinf: a planilha mudou, os beneficiários são outros. */
    public synchronized void reiniciarBeneficiarios() {
        beneficiarioAtual = null;
        proximoBeneficiario = null;
    }
}
