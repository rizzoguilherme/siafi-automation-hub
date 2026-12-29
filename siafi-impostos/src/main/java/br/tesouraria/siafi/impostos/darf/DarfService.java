package br.tesouraria.siafi.impostos.darf;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.NpCondh;
import br.tesouraria.siafi.core.telas.IncdhPage;
import br.tesouraria.siafi.core.telas.PredocDarfPage;
import br.tesouraria.siafi.core.telas.PredocDarfPage.PredocLido;
import br.tesouraria.siafi.core.telas.PrincipalSemOrcamentoPage;
import br.tesouraria.siafi.impostos.reinf.ReinfService;

/**
 * Cartão 4: inclui no incdh a NP de recolhimento da DARF a partir do PDF da guia e PARA depois de confirmar o
 * Pré-Doc. Verificar Consistência, Salvar Rascunho e Registrar são do usuário e não existem neste código. Mesma ordem
 * de {@code scripts/darf_impostos/preencher.py}.
 */
public final class DarfService {
    public static final String CREDOR_ORIGEM = "170010";
    private static final String TELA = "Impostos: guia → NP";

    private DarfService() { }

    /** Avisos, espera e a pergunta "usar esta NP como origem?". */
    public interface Dialogo extends ReinfService.Dialogo {
        boolean confirmar(String pergunta);

        /**
         * O PDF já passou na conferência (inclusive a do CNPJ da unidade) e o que vem a seguir toca no SIAFI: é o
         * momento de garantir a UG da unidade (Fase C). Por padrão não faz nada.
         */
        default void antesDeTocarNoSiafi() {}

        /** O PDF passou na conferência e nada foi aberto: hora de recusar uma guia repetida. Por padrão não faz nada. */
        default void antesDeUsarGuia(Guia guia) {}

        /** O Pré-Doc desta guia foi confirmado na tela (falta o usuário registrar). Por padrão não faz nada. */
        default void guiaPreenchida(Guia guia) {}
    }

    /** As telas do SIAFI que o fluxo usa; a real é {@link #real(Navegador)}, os testes usam fakes. */
    public interface Telas {
        List<NpCondh> npsDoCredor(String credor, int ano);

        void abrirIncdhLimpo();

        void copiarDe(int ano, int numero);

        void conferirSemLinhaDeOrigem();

        void preencherBasicos(String observacao, LocalDate vencimento, LocalDate ateste, LocalDate emissao,
                              String docN, long valorCentavos);

        long lerValorDocumento();

        void abrirAbaPso();

        int contarSituacoes();

        void limparTela();

        void informarSituacao();

        void incluirItem(int indice, String codigo, long valorCentavos);

        boolean itemConfere(int indice, String codigo, long valorCentavos);

        String formaDaArea();

        long lerTotalPso();

        void abrirAbaPagamento();

        String lerUgEmitente();

        List<String> preencherDadosPagamento(String ug, long valorCentavos, LocalDate vencimento);

        void abrirPredoc();

        void preencherPredoc(String observacao, LocalDate periodo, String docN, List<String> barras);

        PredocLido lerPredoc();
        /** O Confirmar do Pré-Doc; o Pré-Doc fecha, então nada dele é lido depois. */
        void confirmarPredoc();
    }

    public static Telas real(Navegador n) {
        IncdhPage incdh = new IncdhPage(n);
        PrincipalSemOrcamentoPage pso = new PrincipalSemOrcamentoPage(n);
        PredocDarfPage predoc = new PredocDarfPage(n);
        return new Telas() {
            public List<NpCondh> npsDoCredor(String credor, int ano) { return CondhReader.npsDoCredor(n, credor, ano); }
            public void abrirIncdhLimpo() { incdh.abrirIncdhLimpo(); }
            public void copiarDe(int ano, int numero) { incdh.copiarDe(ano, numero); }
            public void conferirSemLinhaDeOrigem() { incdh.conferirSemLinhaDeOrigem(); }
            public void preencherBasicos(String o, LocalDate v, LocalDate a, LocalDate e, String d, long c) {
                incdh.preencherBasicos(o, v, a, e, d, c);
            }
            public long lerValorDocumento() { return incdh.lerValorDocumento(); }
            public void abrirAbaPso() { pso.abrirAba(); }
            public int contarSituacoes() { return pso.contarSituacoes(); }
            public void limparTela() { pso.limparTela(); }
            public void informarSituacao() { pso.informarSituacao(); }
            public void incluirItem(int i, String c, long v) { pso.incluirItem(i, c, v); }
            public boolean itemConfere(int i, String c, long v) { return pso.itemConfere(i, c, v); }
            public String formaDaArea() { return pso.formaDaArea(); }
            public long lerTotalPso() { return pso.lerTotal(); }
            public void abrirAbaPagamento() { incdh.abrirAbaPagamento(); }
            public String lerUgEmitente() { return incdh.lerUgEmitente(); }
            public List<String> preencherDadosPagamento(String ug, long v, LocalDate venc) {
                return incdh.preencherDadosPagamento(ug, v, venc);
            }
            public void abrirPredoc() { predoc.abrir(); }
            public void preencherPredoc(String o, LocalDate p, String d, List<String> b) { predoc.preencher(o, p, d, b); }
            public PredocLido lerPredoc() { return predoc.ler(); }
            public void confirmarPredoc() { predoc.confirmar(); }
        };
    }

    public static String reais(long centavos) {
        String inteiro = String.format("%,d", centavos / 100).replace(',', '.');
        return inteiro + "," + String.format("%02d", centavos % 100);
    }

    /** Texto para o usuário conferir na tela (é o único lugar com DOC N, total e códigos; nunca vai para o log). */
    public static String resumoFinal(Guia guia) {
        StringBuilder codigos = new StringBuilder();
        for (CodigoDarf c : guia.codigos()) {
            if (codigos.length() > 0) codigos.append("; ");
            codigos.append(c.codigo()).append(" R$ ").append(reais(c.valorCentavos()));
        }
        return "Parei com o rascunho preenchido. Confira na tela do SIAFI e faça você mesmo Verificar Consistência e "
                + "Registrar.\n  DOC N: " + guia.docN() + "\n  Total: R$ " + reais(guia.totalCentavos())
                + "\n  Códigos: " + codigos + "\n  Vencimento: "
                + String.format("%02d/%02d/%d", guia.vencimento().getDayOfMonth(), guia.vencimento().getMonthValue(),
                        guia.vencimento().getYear());
    }

    private static void conferir(boolean condicao, String passo, String mensagem) {
        if (!condicao) throw new ParadaNoSiafiException(TELA + ", passo: " + passo, mensagem);
    }

    /** {@code anoOrigem}: ano das NPs do credor de origem (em janeiro, se ainda não há NP no ano novo, o anterior). */
    public static void executar(Telas telas, Path pdf, LocalDate hoje, int anoOrigem, String cnpjDaUnidade,
                                Dialogo dialogo) {
        dialogo.passo("guia", "");
        // O PDF é lido e conferido antes de tocar no SIAFI; GuiaException sobe como está.
        Guia guia = GuiaPdf.ler(pdf, hoje);
        // A guia de outra unidade para aqui, antes de qualquer tela do SIAFI.
        if (!guia.cnpj().equals(cnpjDaUnidade)) throw new GuiaException.DeOutroCnpj(guia.cnpj());
        String observacao = ObservacaoDarf.montar(guia);
        LocalDate periodo = ObservacaoDarf.periodoPredoc(guia);
        if (observacao.length() > PredocDarfPage.LIMITE_OBSERVACAO) {
            throw new GuiaException("a Observação tem " + observacao.length() + " caracteres e a do Pré-Doc aceita "
                    + PredocDarfPage.LIMITE_OBSERVACAO);
        }
        List<String> barras = GuiaPdf.camposBarras(guia);
        dialogo.avisar("PDF lido e conferido: " + guia.codigos().size() + " código(s), vencimento "
                + String.format("%02d/%02d/%d", guia.vencimento().getDayOfMonth(), guia.vencimento().getMonthValue(),
                        guia.vencimento().getYear()) + ".");
        dialogo.antesDeUsarGuia(guia);

        dialogo.passo("origem", "");
        dialogo.antesDeTocarNoSiafi(); // Fase C: garante a UG da unidade (com a confirmação do usuário)
        NpCondh origem = escolherOrigem(telas, anoOrigem, dialogo);

        dialogo.passo("copiar", "");
        telas.abrirIncdhLimpo();
        telas.copiarDe(origem.ano(), origem.numero());
        telas.conferirSemLinhaDeOrigem();
        dialogo.passo("basicos", "");
        telas.preencherBasicos(observacao, guia.vencimento(), hoje, guia.emissao(), guia.docN(), guia.totalCentavos());
        conferir(telas.lerValorDocumento() == guia.totalCentavos(), "conferir o Valor do Documento",
                "O Valor do Documento no SIAFI não bate com o Valor Total da guia");
        dialogo.avisar("Dados Básicos preenchidos e confirmados.");

        dialogo.passo("pso", "");
        telas.abrirAbaPso();
        int situacoes = telas.contarSituacoes();
        conferir(situacoes == 1, "conferir as situações copiadas", "A cópia trouxe " + situacoes
                + " situações no Principal Sem Orçamento; esperada 1. Nada foi alterado ali");
        telas.limparTela();
        telas.informarSituacao();
        long soma = 0;
        List<CodigoDarf> codigos = guia.codigos();
        for (int i = 0; i < codigos.size(); i++) {
            CodigoDarf c = codigos.get(i);
            telas.incluirItem(i, c.codigo(), c.valorCentavos());
            conferir(telas.itemConfere(i, c.codigo(), c.valorCentavos()), "conferir o item " + (i + 1),
                    "O item " + (i + 1) + " lido na tela não mostra o código " + c.codigo()
                            + " com o valor da guia. Forma do texto da área (dígitos como 9): " + telas.formaDaArea());
            soma += c.valorCentavos();
            conferir(telas.lerTotalPso() == soma, "conferir o total depois do item " + (i + 1),
                    "O total do Principal Sem Orçamento depois do item " + (i + 1)
                            + " não bate com a soma dos itens já confirmados");
        }
        conferir(telas.lerTotalPso() == guia.totalCentavos(), "conferir o total do Principal Sem Orçamento",
                "O total do Principal Sem Orçamento não bate com o Valor Total da guia");
        dialogo.avisar("Principal Sem Orçamento preenchido: situação PSO060 com " + codigos.size() + " item(ns).");

        dialogo.passo("pagamento", "");
        telas.abrirAbaPagamento();
        for (String aviso : telas.preencherDadosPagamento(telas.lerUgEmitente(), guia.totalCentavos(),
                guia.vencimento())) {
            dialogo.avisar("ATENÇÃO: " + aviso);
        }
        dialogo.avisar("Dados de Pagamento preenchidos e confirmados.");

        dialogo.passo("predoc", "");
        telas.abrirPredoc();
        telas.preencherPredoc(observacao, periodo, guia.docN(), barras);
        PredocLido lido = telas.lerPredoc();
        PredocLido esperado = new PredocLido(observacao, periodo, PredocDarfPage.RECURSO, guia.docN(), barras);
        conferir(esperado.equals(lido), "conferir o Pré-Doc", "O Pré-Doc lido de volta não bate com o que foi preenchido");
        telas.confirmarPredoc(); // o Pré-Doc fecha ao confirmar: a leitura de volta é feita antes
        dialogo.guiaPreenchida(guia);

        dialogo.passo("registrar", "");
        dialogo.avisar(resumoFinal(guia));
    }

    private static NpCondh escolherOrigem(Telas telas, int ano, Dialogo dialogo) {
        for (NpCondh np : telas.npsDoCredor(CREDOR_ORIGEM, ano)) {
            if (dialogo.confirmar(String.format("Origem: NP %dNP%06d, valor R$ %s. Usar esta NP como origem?",
                    np.ano(), np.numero(), reais(np.valorCentavos())))) {
                return np;
            }
        }
        throw new ParadaNoSiafiException(TELA + ", passo: escolher a NP de origem",
                "Nenhuma NP do credor de origem foi aceita");
    }
}
