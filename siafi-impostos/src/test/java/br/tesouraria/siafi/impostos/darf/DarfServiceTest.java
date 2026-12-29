package br.tesouraria.siafi.impostos.darf;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.NpCondh;
import br.tesouraria.siafi.core.telas.PredocDarfPage;
import br.tesouraria.siafi.core.telas.PredocDarfPage.PredocLido;

class DarfServiceTest {
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 14);
    private static final String CNPJ = "11222333000181";

    @TempDir Path tmp;
    final List<String> chamadas = new ArrayList<>();
    final List<String> textos = new ArrayList<>();
    final List<String> passos = new ArrayList<>();
    final List<Integer> copiados = new ArrayList<>();
    final List<Integer> anosCopiados = new ArrayList<>();
    final List<Integer> anos = new ArrayList<>();
    List<Boolean> respostas = new ArrayList<>(List.of(true));
    List<NpCondh> origens = List.of(new NpCondh(300, 2026, 5000, 1, 0));
    int situacoes = 1;
    Long totalPso = null;
    boolean itemOk = true;
    long valorDoc = 302010;
    RuntimeException erroAoAbrir = null;
    PredocLido ultimoPredoc;
    boolean ultimoPredocAdulterado;
    int itensConfirmados = 0;

    final DarfService.Dialogo dialogo = new DarfService.Dialogo() {
        public void avisar(String t) { textos.add(t); }
        public void esperarUsuario(String t) { textos.add(t); }
        public boolean confirmar(String t) { textos.add(t); return respostas.remove(0); }
        @Override public void passo(String id, String detalhe) { passos.add(id); }
        @Override public void antesDeTocarNoSiafi() { chamadas.add("antesDeTocarNoSiafi"); }
    };

    final DarfService.Telas telas = new DarfService.Telas() {
        public List<NpCondh> npsDoCredor(String c, int ano) { chamadas.add("nps"); anos.add(ano); return origens; }
        public void abrirIncdhLimpo() { chamadas.add("abrirIncdhLimpo"); if (erroAoAbrir != null) throw erroAoAbrir; }
        public void copiarDe(int ano, int n) { chamadas.add("copiarDe"); copiados.add(n); anosCopiados.add(ano); }
        public void conferirSemLinhaDeOrigem() { chamadas.add("semLinha"); }
        public void preencherBasicos(String o, LocalDate v, LocalDate a, LocalDate e, String d, long c) {
            chamadas.add("basicos");
        }
        public long lerValorDocumento() { chamadas.add("valorDoc"); return valorDoc; }
        public void abrirAbaPso() { chamadas.add("abaPso"); }
        public int contarSituacoes() { chamadas.add("contar"); return situacoes; }
        public void limparTela() { chamadas.add("limpar"); }
        public void informarSituacao() { chamadas.add("situacao"); }
        public void incluirItem(int i, String c, long v) { chamadas.add("incluir" + i); }
        public boolean itemConfere(int i, String c, long v) { itensConfirmados++; chamadas.add("confere"); return itemOk; }
        public String formaDaArea() { return "FORMA 9999"; }
        public long lerTotalPso() {
            chamadas.add("total");
            if (totalPso != null) return totalPso;
            return new long[] {0, 100010, 300030, 300360, 300800, 301350, 302010}[itensConfirmados];
        }
        public void abrirAbaPagamento() { chamadas.add("abaPag"); }
        public String lerUgEmitente() { chamadas.add("ug"); return "160777"; }
        public List<String> preencherDadosPagamento(String ug, long v, LocalDate venc) {
            chamadas.add("pagamento"); return List.of();
        }
        public void abrirPredoc() { chamadas.add("abrirPredoc"); }
        public void preencherPredoc(String o, LocalDate p, String d, List<String> b) {
            chamadas.add("preencherPredoc");
            ultimoPredoc = new PredocLido(o + (ultimoPredocAdulterado ? "X" : ""), p, PredocDarfPage.RECURSO, d, b);
        }
        public PredocLido lerPredoc() { chamadas.add("lerPredoc"); return ultimoPredoc; }
        public void confirmarPredoc() { chamadas.add("confirmarPredoc"); }
    };

    private Path pdf(Map<String, Object> sobrescritas) throws IOException {
        return GuiaFicticia.gravar(tmp.resolve("guia.pdf"), sobrescritas);
    }

    @BeforeEach
    void limpar() { chamadas.clear(); ultimoPredocAdulterado = false; }

    @Test
    void fluxoFelizNaOrdemDoSpec() throws IOException {
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo);
        List<String> esperado = new ArrayList<>(List.of("antesDeTocarNoSiafi", "nps", "abrirIncdhLimpo", "copiarDe", "semLinha", "basicos",
                "valorDoc", "abaPso", "contar", "limpar", "situacao"));
        for (int i = 0; i < 6; i++) esperado.addAll(List.of("incluir" + i, "confere", "total"));
        esperado.addAll(List.of("total", "abaPag", "ug", "pagamento", "abrirPredoc", "preencherPredoc", "lerPredoc", "confirmarPredoc"));
        assertEquals(esperado, chamadas);
        assertEquals(List.of(300), copiados);
    }

    @Test
    void preDocQueNaoBateNaoEConfirmado() throws IOException {
        ultimoPredocAdulterado = true;
        assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(chamadas.contains("lerPredoc"));
        assertFalse(chamadas.contains("confirmarPredoc"));
    }

    @Test
    void cnpjDiferentePAraAntesDeTocarNoSiafi() throws IOException {
        GuiaException.DeOutroCnpj e = assertThrows(GuiaException.DeOutroCnpj.class,
                () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, "99888777000166", dialogo));
        assertEquals(CNPJ, e.cnpjDaGuia());
        assertEquals(List.of(), chamadas);
        assertEquals(List.of(), textos);
    }

    /** Fase C: o gancho da troca de UG roda depois da conferência do PDF/CNPJ e antes de qualquer tela do SIAFI. */
    @Test
    void ganchoAntesDoSiafiRodaDepoisDaConferenciaEAntesDeQualquerTela() throws IOException {
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo);
        assertEquals("antesDeTocarNoSiafi", chamadas.get(0));
        assertEquals("nps", chamadas.get(1));
    }

    @Test
    void ganchoAntesDoSiafiNaoRodaSeOCnpjDaGuiaForOutro() throws IOException {
        assertThrows(GuiaException.DeOutroCnpj.class,
                () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, "99888777000166", dialogo));
        assertFalse(chamadas.contains("antesDeTocarNoSiafi"));
    }

    @Test
    void emitePassosNaOrdem() throws IOException {
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo);
        assertEquals(List.of("guia", "origem", "copiar", "basicos", "pso", "pagamento", "predoc", "registrar"), passos);
    }

    @Test
    void cnpjDiferenteNaoEmiteNenhumPassoAlemDeGuia() throws IOException {
        assertThrows(GuiaException.DeOutroCnpj.class,
                () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, "99888777000166", dialogo));
        assertTrue(passos.isEmpty() || passos.equals(List.of("guia")), passos.toString());
    }

    @Test
    void cnpjIgualSegue() throws IOException {
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo);
        assertEquals("nps", chamadas.get(1)); // depois do gancho da troca de UG
    }

    @Test
    void usuarioRecusaAOrigemEUsaAProxima() throws IOException {
        origens = List.of(new NpCondh(300, 2026, 5000, 1, 0), new NpCondh(250, 2026, 4000, 1, 1));
        respostas = new ArrayList<>(List.of(false, true));
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo);
        assertEquals(List.of(250), copiados);
    }

    @Test
    void copiaComOAnoDaNpEscolhida() throws IOException {
        origens = List.of(new NpCondh(300, 2026, 5000, 1, 0)); // em janeiro a origem ainda é do exercício anterior
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2027, CNPJ, dialogo);
        assertEquals(List.of(300), copiados);
        assertEquals(List.of(2026), anosCopiados);
    }

    @Test
    void todasAsOrigensRecusadasParam() throws IOException {
        respostas = new ArrayList<>(List.of(false));
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("Nenhuma NP"));
        assertFalse(chamadas.contains("abrirIncdhLimpo"));
    }

    @Test
    void copiaComMaisDeUmaSituacaoParaAntesDeLimparATela() throws IOException {
        situacoes = 2;
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("trouxe 2 situações"));
        assertFalse(chamadas.contains("limpar"));
    }

    @Test
    void totalDoPsoDiferenteParaAntesDoPagamento() throws IOException {
        totalPso = 1L;
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("total do Principal Sem Orçamento"));
        assertFalse(chamadas.contains("abaPag"));
    }

    @Test
    void itemQueNaoConfereParaComAForma() throws IOException {
        itemOk = false;
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("item 1") && p.respostaSiafi().contains("FORMA 9999"));
        assertEquals(1, chamadas.stream().filter(c -> c.startsWith("incluir")).count());
    }

    @Test
    void valorDoDocumentoDiferenteParaAntesDoPso() throws IOException {
        valorDoc = 5;
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("Valor do Documento"));
        assertFalse(chamadas.contains("abaPso"));
    }

    @Test
    void rascunhoAbertoNoInicioParaComOrientacao() throws IOException {
        erroAoAbrir = new ParadaNoSiafiException("incdh", "Já existe um rascunho aberto. Descarte-o à mão no SIAFI (Descartar)");
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> DarfService.executar(telas, pdf(Map.of()), HOJE, 2026, CNPJ, dialogo));
        assertTrue(p.respostaSiafi().contains("Descarte"));
        assertFalse(chamadas.contains("copiarDe"));
    }

    @Test
    void pdfRuimParaAntesDeTocarNoSiafi() throws IOException {
        Path ruim = pdf(Map.of("total", "3.020,11"));
        GuiaException e = assertThrows(GuiaException.class, () -> DarfService.executar(telas, ruim, HOJE, 2026, CNPJ, dialogo));
        assertTrue(e.getMessage().contains("soma dos códigos"));
        assertTrue(chamadas.isEmpty());
    }

    @Test
    void anoDeOrigemPodeSerOAnterior() throws IOException {
        DarfService.executar(telas, pdf(Map.of()), HOJE, 2025, CNPJ, dialogo);
        assertEquals(List.of(2025), anos);
    }

    @Test
    void resumoFinalMostraDocNTotalCodigosEVencimento() throws IOException {
        String texto = DarfService.resumoFinal(GuiaPdf.ler(pdf(Map.of()), HOJE));
        for (String t : List.of("07991234500000012", "3.020,10", "6147 R$ 1.000,10", "8739 R$ 6,60", "20/10/2026")) {
            assertTrue(texto.contains(t), t);
        }
    }

    @Test
    void nuncaChamaVerificarConsistenciaNemRegistrar() throws IOException {
        Path fonte = Path.of("src/main/java/br/tesouraria/siafi/impostos/darf");
        if (!Files.isDirectory(fonte)) fonte = Path.of("siafi-impostos").resolve(fonte);
        try (Stream<Path> s = Files.walk(fonte)) {
            for (Path f : s.filter(p -> p.toString().endsWith(".java")).toList()) {
                String codigo = Files.readString(f).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
                for (String proibido : List.of("btnVerificarConsistencia", "btnRegistrar", "painel_cancelar",
                        "btnConfirmarTrocaTipoDARF")) {
                    assertFalse(codigo.contains(proibido), f + " " + proibido);
                }
            }
        }
    }
}
