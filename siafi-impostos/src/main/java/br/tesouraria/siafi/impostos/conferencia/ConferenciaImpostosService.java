package br.tesouraria.siafi.impostos.conferencia;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Deducao;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Predoc;
import br.tesouraria.siafi.core.telas.GercompPage;
import br.tesouraria.siafi.core.telas.GercompPage.Filtros;
import br.tesouraria.siafi.core.telas.GercompPage.LinhaGercomp;
import br.tesouraria.siafi.impostos.Periodos;
import br.tesouraria.siafi.impostos.planilha.CodigoNP;
import br.tesouraria.siafi.impostos.planilha.Comparacao;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;
import br.tesouraria.siafi.impostos.planilha.Lancamento;
import br.tesouraria.siafi.impostos.planilha.LinhaImposto;
import br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;
import br.tesouraria.siafi.impostos.planilha.Resultado;

/**
 * Confere o GERCOMP contra a planilha de impostos e grava a cópia "- conferido.xlsx" (com a aba Reinf). Só lê o SIAFI.
 * Espelha scripts/conferencia_impostos/conferir.py. A cópia só é gravada se tudo der certo.
 */
public final class ConferenciaImpostosService {
    private ConferenciaImpostosService() {}

    /** Ids dos passos do cartão 1 (os mesmos de {@code CatalogoDePassos}). */
    public static final String PASSO_LER = "ler";
    public static final String PASSO_GERCOMP = "gercomp";
    public static final String PASSO_NPS = "nps";
    public static final String PASSO_COMPARAR = "comparar";
    public static final String PASSO_GRAVAR = "gravar";

    /** A tela GERCOMP como a conferência a usa (a real é {@link GercompPage}; os testes injetam uma simulada). */
    public interface Gercomp {
        void irPara();
        void preencherFiltros(Filtros filtros);
        void pesquisar();
        List<LinhaGercomp> lerLinhas();
        void abrirNp(int indice, int np, int ano, int pagina);
    }

    /** O Documento Hábil como a conferência o usa (a real é {@link DocumentoHabilPage}). */
    public interface DocumentoHabil {
        String lerDataEmissao();
        void abrirAbaDeducao();
        List<Deducao> lerDeducoes();
        void abrirPredoc(int indice);
        Predoc lerPredoc();
        void fecharPredoc();
        void voltar();
    }

    /** O que a conferência encontrou. Os campos de NP são números de NP; {@code linhasNaoNp} são linhas da planilha. */
    public record Resumo(Path saida, int verdes, List<String> vermelhos, List<Integer> foraDaPlanilha,
                         List<Integer> linhasNaoNp, List<Integer> variosRecolhedores, List<Integer> deOutroAno,
                         List<Integer> naPlanilhaSemSiafi, List<Integer> dar, List<Integer> mistas, int reinf,
                         List<String> naturezasCorrigidas, List<Integer> semReinf) {}

    /** Com o Chrome de verdade: GERCOMP e Documento Hábil do {@link Navegador}, feriados da máquina e a data de hoje. */
    public static Resumo executar(Navegador navegador, Path planilha, int diaVencimento, Consumer<String> avisar) {
        return executar(navegador, planilha, diaVencimento, Andamento.deAvisos(avisar));
    }

    public static Resumo executar(Navegador navegador, Path planilha, int diaVencimento, Andamento andamento) {
        return executar(navegador, planilha, diaVencimento, andamento, false);
    }

    public static Resumo executar(Navegador navegador, Path planilha, int diaVencimento, Andamento andamento,
                                  boolean retomar) {
        GercompPage gercomp = new GercompPage(navegador);
        DocumentoHabilPage dh = new DocumentoHabilPage(navegador);
        // Continuar depois de um erro: se o GERCOMP já está na tela, o usuário pode ter acertado os filtros na mão. Aí a
        // ferramenta não abre o GERCOMP de novo nem mexe nos filtros: só clica em Pesquisar (e confere o resultado como
        // sempre). Sem o GERCOMP visível, segue o caminho normal.
        boolean filtrosDoUsuario = retomar && navegador.existe("gercomp.botao_pesquisar")
                && navegador.aguardarVisivel("gercomp.botao_pesquisar");
        if (filtrosDoUsuario) {
            andamento.aviso("Usei o GERCOMP como você deixou: os filtros não foram alterados, só cliquei em Pesquisar.");
        }
        return executar(new Gercomp() {
            public void irPara() { if (!filtrosDoUsuario) gercomp.irPara(); }
            public void preencherFiltros(Filtros f) { if (!filtrosDoUsuario) gercomp.preencherFiltros(f); }
            public void pesquisar() { gercomp.pesquisar(); }
            public List<LinhaGercomp> lerLinhas() { return gercomp.lerLinhas(); }
            public void abrirNp(int indice, int np, int ano, int pagina) { gercomp.abrirNp(indice, np, ano, pagina); }
        }, new DocumentoHabil() {
            public String lerDataEmissao() { return dh.lerDataEmissao(); }
            public void abrirAbaDeducao() { dh.abrirAbaDeducao(); }
            public List<Deducao> lerDeducoes() { return dh.lerDeducoes(); }
            public void abrirPredoc(int indice) { dh.abrirPredoc(indice); }
            public Predoc lerPredoc() { return dh.lerPredoc(); }
            public void fecharPredoc() { dh.fecharPredoc(); }
            public void voltar() { dh.voltar(); }
        }, planilha, diaVencimento, LocalDate.now(), Feriados.padrao(), andamento, retomar);
    }

    private record NpAno(int np, int ano) {}

    /** Nomes das etapas cronometradas de cada NP (aparecem no resumo de tempos). */
    public static final String ETAPA_ABRIR_NP = "abrir NP";
    public static final String ETAPA_DEDUCAO = "aba Dedução";
    public static final String ETAPA_PREDOC = "Pré-Doc";
    public static final String ETAPA_VOLTAR = "voltar";

    /** Grava a duração (ms) desde {@code desde} na etapa e devolve o instante atual, início da próxima. */
    private static long marcar(Map<String, Long> tempos, String etapa, java.util.function.LongSupplier relogioNs,
                               long desde) {
        long agora = relogioNs.getAsLong();
        tempos.merge(etapa, ms(agora - desde), Long::sum);
        return agora;
    }

    public static Resumo executar(Gercomp gercomp, DocumentoHabil dh, Path planilha, int diaVencimento,
                                  LocalDate hoje, Feriados feriados, Consumer<String> avisar) {
        return executar(gercomp, dh, planilha, diaVencimento, hoje, feriados, Andamento.deAvisos(avisar));
    }

    public static Resumo executar(Gercomp gercomp, DocumentoHabil dh, Path planilha, int diaVencimento,
                                  LocalDate hoje, Feriados feriados, Andamento andamento) {
        return executar(gercomp, dh, planilha, diaVencimento, hoje, feriados, andamento, false);
    }

    /**
     * Com {@code retomar}, aproveita as NPs já lidas guardadas no arquivo de progresso (se ainda valem para esta
     * planilha, dia e período) e só abre no SIAFI as que faltam. Sem {@code retomar}, apaga o progresso antigo e lê tudo.
     */
    public static Resumo executar(Gercomp gercomp, DocumentoHabil dh, Path planilha, int diaVencimento,
                                  LocalDate hoje, Feriados feriados, Andamento andamento, boolean retomar) {
        return executar(gercomp, dh, planilha, diaVencimento, hoje, feriados, andamento, retomar, System::nanoTime);
    }

    /** Como a anterior, com o relógio (em ns) injetável para os testes de tempo. */
    public static Resumo executar(Gercomp gercomp, DocumentoHabil dh, Path planilha, int diaVencimento,
                                  LocalDate hoje, Feriados feriados, Andamento andamento, boolean retomar,
                                  java.util.function.LongSupplier relogioNs) {
        if (diaVencimento < 20 || diaVencimento > 25) {
            throw new PlanilhaException("O dia de vencimento deve estar entre 20 e 25.");
        }
        if (planilha == null || !Files.isRegularFile(planilha)) {
            throw new PlanilhaException("Planilha não encontrada: " + planilha);
        }
        andamento.passo(PASSO_LER, "");
        Periodos.Periodo pagamento = Periodos.periodoDePagamento(hoje, feriados);
        Periodos.Periodo vencimento = Periodos.periodoDeVencimento(hoje, diaVencimento, feriados);
        List<LinhaImposto> linhasPlanilha = PlanilhaImpostos.ler(planilha);

        ProgressoConferencia.Chave chaveProgresso = new ProgressoConferencia.Chave(tamanho(planilha), diaVencimento,
                pagamento, vencimento);
        Map<NpAno, LeituraNp> guardadas = new HashMap<>();
        if (retomar) {
            ProgressoConferencia.Carga carga = ProgressoConferencia.ler(planilha, chaveProgresso);
            if (carga.descartado() != null) {
                andamento.aviso("Descartei o progresso anterior: " + carga.descartado());
            }
            for (LeituraNp l : carga.lidas()) guardadas.put(new NpAno(l.np(), l.ano()), l);
        } else {
            ProgressoConferencia.apagar(planilha);
        }

        conferirInterrupcao(andamento);
        andamento.passo(PASSO_GERCOMP, "");
        andamento.etapa("Abrindo o GERCOMP e pesquisando as deduções.");
        gercomp.irPara();
        gercomp.preencherFiltros(new Filtros("REALIZADO", "DEDUCAO", "FAVORECIDO_RECOLHEDOR",
                pagamento.de(), pagamento.ate(), vencimento.de(), vencimento.ate()));
        gercomp.pesquisar();
        andamento.etapa("Lendo o resultado do GERCOMP.");
        List<Lancamento> lidos = new ArrayList<>();
        for (LinhaGercomp l : gercomp.lerLinhas()) {
            lidos.add(new Lancamento(l.np(), l.ano(), l.cnpj(), l.valorCentavos(), null, l.pagina(), l.indice()));
        }

        // A mesma NP pode aparecer em mais de uma linha (um DARF por linha): soma e abre uma vez só.
        Map<NpAno, List<Lancamento>> porNp = new LinkedHashMap<>();
        for (Lancamento lan : lidos) {
            porNp.computeIfAbsent(new NpAno(lan.np(), lan.ano()), k -> new ArrayList<>()).add(lan);
        }
        andamento.total(porNp.size());

        // Em janeiro as NPs do mês anterior são do ano passado: aceita o ano de hoje e o do mês anterior.
        Set<Integer> anos = new java.util.HashSet<>(List.of(hoje.getYear(), hoje.withDayOfMonth(1).minusDays(1).getYear()));
        Map<Integer, String> nomeDaLinha = new HashMap<>();
        linhasPlanilha.forEach(l -> nomeDaLinha.put(l.linha(), l.nome()));

        List<CodigoNP> codigos = new ArrayList<>();
        List<CodigoNP> recolhedores = new ArrayList<>();
        List<Lancamento> lancamentos = new ArrayList<>();
        List<Integer> variosRecolhedores = new ArrayList<>();
        List<Integer> dar = new ArrayList<>();
        List<Integer> mistas = new ArrayList<>();
        Map<Integer, List<RegistroReinf>> reinfPorNp = new LinkedHashMap<>();
        List<String> naturezasCorrigidas = new ArrayList<>();
        List<LeituraNp> acumuladas = new ArrayList<>();
        boolean avisouProgresso = false;
        int n = 0;
        for (Map.Entry<NpAno, List<Lancamento>> e : porNp.entrySet()) {
            int np = e.getKey().np();
            n++;
            andamento.passo(PASSO_NPS, n + " de " + porNp.size());
            // Entre uma NP e outra o SIAFI está de volta à lista do GERCOMP e o progresso já foi gravado.
            conferirInterrupcao(andamento);
            LeituraNp leitura = guardadas.get(e.getKey());
            if (leitura != null && !leitura.impressao().equals(LeituraNp.impressaoDasLinhas(e.getValue()))) {
                // O GERCOMP de hoje mostra outras linhas para esta NP (a dedução foi corrigida): a leitura guardada
                // não vale. Lê de novo, como numa execução sem parada.
                andamento.aviso("NP " + np + ": o GERCOMP mudou desde a leitura anterior; li a NP de novo.");
                leitura = null;
            }
            if (leitura != null) {
                andamento.etapa("NP " + np + " já lida antes (" + n + " de " + porNp.size() + ").");
                acumuladas.add(leitura);
            } else {
                andamento.etapa("Lendo a nota de pagamento " + np + " (" + n + " de " + porNp.size() + ").");
                Map<String, Long> tempos = new LinkedHashMap<>();
                long t0 = relogioNs.getAsLong();
                leitura = lerNp(gercomp, dh, andamento, e.getKey(), e.getValue(), relogioNs, tempos);
                andamento.tempoNp(np, ms(relogioNs.getAsLong() - t0), tempos);
                acumuladas.add(leitura);
                try {
                    ProgressoConferencia.gravar(planilha, chaveProgresso, acumuladas);
                } catch (java.io.IOException | RuntimeException erro) {
                    if (!avisouProgresso) {
                        avisouProgresso = true;
                        andamento.aviso("Não consegui gravar o progresso (" + erro.getClass().getSimpleName()
                                + "); a conferência segue sem ele.");
                    }
                }
            }
            codigos.addAll(leitura.codigos());
            recolhedores.addAll(leitura.recolhedores());
            lancamentos.add(leitura.lancamento());
            if (leitura.variosRecolhedores()) variosRecolhedores.add(np);
            if (leitura.dar()) dar.add(np);
            if (leitura.mista()) mistas.add(np);
            if (!leitura.registros().isEmpty()) reinfPorNp.put(np, leitura.registros());
            naturezasCorrigidas.addAll(leitura.naturezasCorrigidas());
            andamento.npLida(situacaoDaNp(leitura, linhasPlanilha, nomeDaLinha, anos));
        }

        andamento.passo(PASSO_COMPARAR, "");
        Comparacao cmp = PlanilhaImpostos.comparar(lancamentos, linhasPlanilha, anos, Set.copyOf(variosRecolhedores));
        List<LinhaImposto> semSiafi = PlanilhaImpostos.linhasSemLancamento(lidos, linhasPlanilha);
        // Só as NPs que conferem com a planilha vão para a aba Reinf: o que diverge precisa de revisão antes de declarar.
        Set<Integer> confere = new java.util.HashSet<>();
        cmp.resultados().stream().filter(r -> r.confere()).forEach(r -> confere.add(r.lancamento().np()));
        Map<Integer, String> nomeDaNp = new HashMap<>();
        cmp.resultados().forEach(r -> nomeDaNp.put(r.lancamento().np(), r.linhas().stream()
                .map(nomeDaLinha::get).filter(s -> s != null && !s.isEmpty()).findFirst().orElse("")));
        List<RegistroReinf> reinf = new ArrayList<>();
        reinfPorNp.forEach((np, regs) -> {
            if (confere.contains(np)) regs.forEach(reg -> reinf.add(reg.comNome(nomeDaNp.getOrDefault(np, ""))));
        });
        List<Integer> semReinf = reinfPorNp.keySet().stream().filter(np -> !confere.contains(np)).sorted().toList();
        andamento.passo(PASSO_GRAVAR, "");
        andamento.etapa("Gravando a planilha conferida.");
        Path saida = PlanilhaImpostos.gravarConferido(planilha, cmp.resultados(), codigos, semSiafi, recolhedores, reinf);
        Resumo resumo = new Resumo(saida,
                (int) cmp.resultados().stream().filter(r -> r.confere()).count(),
                cmp.resultados().stream().filter(r -> !r.confere() && !r.linhas().isEmpty())
                        .map(r -> "NP " + r.lancamento().np() + ": " + r.motivo()).toList(),
                cmp.resultados().stream().filter(r -> !r.confere() && r.linhas().isEmpty() && !outroAno(r.motivo()))
                        .map(r -> r.lancamento().np()).toList(),
                cmp.linhasNaoNp().stream().map(LinhaImposto::linha).toList(),
                variosRecolhedores,
                cmp.resultados().stream().filter(r -> outroAno(r.motivo())).map(r -> r.lancamento().np()).toList(),
                semSiafi.stream().map(LinhaImposto::np).distinct().sorted(Comparator.naturalOrder()).toList(),
                dar, mistas, reinf.size(), naturezasCorrigidas, semReinf);
        ProgressoConferencia.apagar(planilha);
        return resumo;
    }

    private static long tamanho(Path planilha) {
        try {
            return Files.size(planilha);
        } catch (java.io.IOException e) {
            return -1;
        }
    }

    /** Situação ao vivo de uma NP: compara só ela com a planilha (a comparação é independente por NP). */
    private static Andamento.NpLida situacaoDaNp(LeituraNp l, List<LinhaImposto> linhasPlanilha,
                                                 Map<Integer, String> nomeDaLinha, Set<Integer> anos) {
        Set<Integer> varios = l.variosRecolhedores() ? Set.of(l.np()) : Set.of();
        Resultado r = PlanilhaImpostos.comparar(List.of(l.lancamento()), linhasPlanilha, anos, varios).resultados().get(0);
        String favorecido = r.linhas().stream().map(nomeDaLinha::get)
                .filter(s -> s != null && !s.isEmpty()).findFirst().orElse("");
        Andamento.NpLida.Situacao situacao = r.confere() ? Andamento.NpLida.Situacao.CONFERE
                : outroAno(r.motivo()) ? Andamento.NpLida.Situacao.OUTRO_ANO : Andamento.NpLida.Situacao.DIVERGE;
        return new Andamento.NpLida(l.np(), l.ano(), favorecido, l.lancamento().valorCentavos(), situacao, r.motivo());
    }

    private static void conferirInterrupcao(Andamento andamento) {
        if (andamento.interrompido()) {
            throw new ParadaNoSiafiException("Planilha: interrompido por você; o progresso foi guardado e dá para continuar", null);
        }
    }

    /** Abre a NP, lê as deduções e os Pré-Docs e volta. Não escreve nada no SIAFI. Grava em {@code tempos} os ms de cada etapa. */
    private static long ms(long ns) {
        return ns / 1_000_000L;
    }

    private static LeituraNp lerNp(Gercomp gercomp, DocumentoHabil dh, Andamento andamento, NpAno chave,
                                   List<Lancamento> itens, java.util.function.LongSupplier relogioNs,
                                   Map<String, Long> tempos) {
        int np = chave.np();
        int ano = chave.ano();
        Lancamento primeiro = itens.get(0);
        long t = relogioNs.getAsLong();
        gercomp.abrirNp(primeiro.indice(), np, ano, primeiro.pagina());
        t = marcar(tempos, ETAPA_ABRIR_NP, relogioNs, t);
        List<Deducao> deducoes;
        List<RegistroReinf> registros;
        try {
            String dataEmissao = dh.lerDataEmissao();
            andamento.etapa("Lendo as deduções da NP " + np + ".");
            dh.abrirAbaDeducao();
            deducoes = dh.lerDeducoes();
            t = marcar(tempos, ETAPA_DEDUCAO, relogioNs, t);
            registros = lerPredocs(dh, np, dataEmissao, deducoes);
            t = marcar(tempos, ETAPA_PREDOC, relogioNs, t);
        } catch (ParadaNoSiafiException erro) {
            if (erro.getMessage().contains("NP " + np)) throw erro;
            throw new ParadaNoSiafiException("NP " + np + ": " + erro.onde(), erro.respostaSiafi());
        }
        List<String> naturezasCorrigidas = new ArrayList<>();
        TreeSet<String> corrigidas = new TreeSet<>();
        for (Deducao d : deducoes) {
            if (d.naturezaOriginal() != null && !d.naturezaOriginal().isEmpty()) {
                corrigidas.add(d.naturezaOriginal() + "\u0000" + d.natureza());
            }
        }
        for (String par : corrigidas) {
            String[] p = par.split("\u0000", -1);
            naturezasCorrigidas.add("NP " + np + ": " + p[0] + " -> " + p[1]);
        }
        long antesDeVoltar = relogioNs.getAsLong();
        dh.voltar();
        marcar(tempos, ETAPA_VOLTAR, relogioNs, antesDeVoltar);

        // DAR (imposto municipal) não tem código de recolhimento: a NP é conferida pelo valor, mas não entra em coluna de código.
        List<Deducao> semCodigo = deducoes.stream().filter(d -> d.codigo() == null).toList();
        deducoes = deducoes.stream().filter(d -> d.codigo() != null).toList();
        boolean mista = false;
        boolean dar = false;
        if (!semCodigo.isEmpty() && !deducoes.isEmpty()) {
            // NP com um item de DAR (sem código) e outro de DARF: a planilha tem uma linha para cada item e o
            // código vai só para a linha do DARF (casada pelo valor).
            if (cnpjsDistintos(deducoes) > 1) {
                throw new ParadaNoSiafiException("Documento Hábil (ler a aba Dedução)", "A NP " + np
                        + " mistura DAR e DARF e ainda tem vários recolhedores; não sei como separar");
            }
            mista = true;
        } else if (!semCodigo.isEmpty()) {
            dar = true;
        }
        List<CodigoNP> codigos = new ArrayList<>();
        List<CodigoNP> recolhedores = new ArrayList<>();
        if (cnpjsDistintos(deducoes) > 1) {
            // Vários recolhedores (CEDAE): compara a SOMA dos recolhedores com o valor da NP na planilha
            // e cria uma linha por recolhedor.
            for (Deducao d : deducoes) recolhedores.add(new CodigoNP(np, d.codigo(), d.valorCentavos(), d.recolhedorCnpj()));
            Lancamento soma = new Lancamento(np, ano, "", deducoes.stream().mapToLong(Deducao::valorCentavos).sum(), null);
            return new LeituraNp(np, ano, soma, codigos, recolhedores, true, dar, mista, registros, naturezasCorrigidas,
                    LeituraNp.impressaoDasLinhas(itens));
        }
        Set<String> cnpjs = new TreeSet<>();
        for (Lancamento l : itens) cnpjs.add(l.cnpj());
        if (cnpjs.size() > 1) {
            throw new ParadaNoSiafiException("Documento Hábil (ler a aba Dedução)",
                    "O GERCOMP mostra mais de um recolhedor para a NP " + np + ", mas a aba Dedução não confirma");
        }
        for (Deducao d : deducoes) codigos.add(new CodigoNP(np, d.codigo(), d.valorCentavos(), d.recolhedorCnpj()));
        Lancamento lan = new Lancamento(np, ano, cnpjs.iterator().next(),
                itens.stream().mapToLong(Lancamento::valorCentavos).sum(), null);
        return new LeituraNp(np, ano, lan, codigos, recolhedores, false, dar, mista, registros, naturezasCorrigidas,
                LeituraNp.impressaoDasLinhas(itens));
    }

    private static boolean outroAno(String motivo) {
        return motivo != null && motivo.startsWith(PlanilhaImpostos.MOTIVO_OUTRO_ANO);
    }

    private static long cnpjsDistintos(List<Deducao> deducoes) {
        return deducoes.stream().map(Deducao::recolhedorCnpj).distinct().count();
    }

    /** Abre o Pré-Doc de cada dedução com Natureza de Rendimento (uma vez por dedução) e monta os registros do Reinf. */
    private static List<RegistroReinf> lerPredocs(DocumentoHabil dh, int np, String dataEmissao, List<Deducao> deducoes) {
        List<RegistroReinf> registros = new ArrayList<>();
        TreeSet<Integer> indices = new TreeSet<>();
        for (Deducao d : deducoes) {
            if (d.natureza() != null && !d.natureza().isEmpty()) indices.add(d.indice());
        }
        for (int indice : indices) {
            String natureza = deducoes.stream().filter(d -> d.indice() == indice).findFirst().orElseThrow().natureza();
            dh.abrirPredoc(indice);
            Predoc predoc = dh.lerPredoc();
            dh.fecharPredoc();
            predoc.linhas().forEach(l -> registros.add(new RegistroReinf(np, l.recolhedorCnpj(), natureza, dataEmissao,
                    predoc.observacao(), l.baseCentavos(), l.totalCentavos(), "")));
        }
        return registros;
    }

    /** Texto para a tela. Sem CNPJ, sem valores. */
    public static String formatarResumo(Resumo r) {
        List<String> t = new ArrayList<>();
        t.add("Conferência concluída.");
        t.add("Planilha gravada em: " + r.saida());
        t.add("NPs que conferem (verde): " + r.verdes());
        t.add("NPs que divergem (vermelho): " + r.vermelhos().size());
        r.vermelhos().forEach(v -> t.add("  - " + v));
        bloco(t, "NPs do GERCOMP fora da planilha", r.foraDaPlanilha());
        bloco(t, "NPs de DAR (sem código de recolhimento; conferidas só por NP, CNPJ e valor)", r.dar());
        bloco(t, "NPs com um item de DAR e outro de DARF (código só na linha do DARF)", r.mistas());
        bloco(t, "NPs de outro ano (não conferidas)", r.deOutroAno());
        bloco(t, "NPs com mais de um recolhedor (soma conferida, uma linha por recolhedor)", r.variosRecolhedores());
        bloco(t, "NPs da planilha que o GERCOMP não trouxe (amarelo)", r.naPlanilhaSemSiafi());
        t.add("Pagamentos gravados na aba Reinf: " + r.reinf());
        t.add("Naturezas de Rendimento que o SIAFI mostrou com um zero a mais (normalizadas; corrija no SIAFI se puder): "
                + r.naturezasCorrigidas().size());
        r.naturezasCorrigidas().forEach(s -> t.add("  - " + s));
        bloco(t, "NPs com Natureza de Rendimento que NÃO entraram na aba Reinf (divergem da planilha)", r.semReinf());
        t.add("Linhas da planilha que não são NP (não conferidas): " + r.linhasNaoNp().size());
        r.linhasNaoNp().forEach(l -> t.add("  - linha " + l));
        t.add("Confira os valores na tela preta do SIAFI.");
        return String.join("\n", t);
    }

    private static void bloco(List<String> t, String titulo, List<Integer> nps) {
        t.add(titulo + ": " + nps.size());
        nps.forEach(n -> t.add("  - NP " + n));
    }
}
