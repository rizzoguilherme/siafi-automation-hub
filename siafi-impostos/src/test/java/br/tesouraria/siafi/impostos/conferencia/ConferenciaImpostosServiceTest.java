package br.tesouraria.siafi.impostos.conferencia;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.function.IntFunction;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Deducao;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Predoc;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.PredocLinha;
import br.tesouraria.siafi.core.telas.GercompPage.Filtros;
import br.tesouraria.siafi.core.telas.GercompPage.LinhaGercomp;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;

/** Espelha scripts/tests/conferencia_impostos/test_conferir.py, com telas simuladas por interfaces. */
class ConferenciaImpostosServiceTest {
    private static final String CNPJ = "11111111111111";
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 9);
    private static Feriados feriados;

    @TempDir Path pasta;
    private Path modelo;
    private Siafi siafi;
    private final List<String> avisos = new ArrayList<>();

    @BeforeAll
    static void carregarFeriados() throws IOException {
        feriados = Feriados.padrao(Files.createTempDirectory("feriados"));
    }

    @BeforeEach
    void preparar() throws IOException {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        Path original = null;
        while (dir != null && original == null) {
            Path c = dir.resolve("docs/modelo-planilha/DARF Limite de Saque (2).xlsx");
            if (Files.isRegularFile(c)) original = c;
            dir = dir.getParent();
        }
        assertNotNull(original);
        modelo = pasta.resolve(original.getFileName());
        Files.copy(original, modelo);
        siafi = new Siafi();
    }

    /** As duas telas do SIAFI simuladas; grava as chamadas na ordem em que acontecem. */
    static class Siafi implements ConferenciaImpostosService.Gercomp, ConferenciaImpostosService.DocumentoHabil {
        final List<String> chamadas = new ArrayList<>();
        List<LinhaGercomp> lancamentos = List.of();
        final Map<Integer, List<Deducao>> deducoes = new HashMap<>();
        final Map<Integer, Predoc> predocs = new HashMap<>();
        Filtros filtros;
        int ultimoAbrir = -1;
        int ultimoPredoc = -1;
        IntFunction<List<Deducao>> leitorDeducoes = i -> deducoes.get(i);
        java.util.function.Consumer<String> aoChamar = c -> { };

        public void irPara() { chamadas.add("ir"); }
        public void preencherFiltros(Filtros f) { filtros = f; }
        public void pesquisar() { chamadas.add("pesquisar"); }
        public List<LinhaGercomp> lerLinhas() { return lancamentos; }
        public void abrirNp(int indice, int np, int ano, int pagina) {
            ultimoAbrir = indice;
            aoChamar.accept("abrir");
            chamadas.add("abrir " + indice + " " + pagina);
        }
        public void voltar() { aoChamar.accept("voltar"); chamadas.add("voltar"); }
        public void abrirAbaDeducao() { aoChamar.accept("aba"); chamadas.add("aba"); }
        public String lerDataEmissao() { return "26/08/2026"; }
        public List<Deducao> lerDeducoes() { return leitorDeducoes.apply(ultimoAbrir); }
        public void abrirPredoc(int indice) { ultimoPredoc = indice; chamadas.add("predoc " + indice); }
        public Predoc lerPredoc() { return predocs.get(ultimoPredoc); }
        public void fecharPredoc() { chamadas.add("fechar_predoc"); }

        List<String> abertas() { return chamadas.stream().filter(c -> c.startsWith("abrir ")).toList(); }
    }

    private static LinhaGercomp lan(int np, int ano, String cnpj, long valor, int pagina, int indice) {
        return new LinhaGercomp(np, ano, cnpj, valor, pagina, indice);
    }

    private static LinhaGercomp lan(int np, int ano, String cnpj, long valor, int indice) {
        return lan(np, ano, cnpj, valor, 1, indice);
    }

    private ConferenciaImpostosService.Resumo rodar() { return rodar(HOJE); }

    private ConferenciaImpostosService.Resumo rodar(LocalDate hoje) {
        return ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, hoje, feriados, avisos::add);
    }

    // --- planilha lida/escrita

    private static Sheet aba(Path arquivo, String nome) throws IOException {
        try (var in = Files.newInputStream(arquivo)) {
            XSSFWorkbook wb = new XSSFWorkbook(in);
            return nome == null ? wb.getSheetAt(0) : wb.getSheet(nome);
        }
    }

    private static Cell c(Sheet ws, String ref) {
        int col = ref.charAt(0) - 'A';
        Row row = ws.getRow(Integer.parseInt(ref.substring(1)) - 1);
        return row == null ? null : row.getCell(col);
    }

    private static Double num(Cell cel) {
        return cel == null || cel.getCellType() != CellType.NUMERIC ? null : cel.getNumericCellValue();
    }

    private static String txt(Cell cel) {
        return cel == null || cel.getCellType() != CellType.STRING ? null : cel.getStringCellValue();
    }

    private static String cor(Cell cel) {
        return ((XSSFCell) cel).getCellStyle().getFillForegroundColorColor() instanceof XSSFColor x ? x.getARGBHex() : null;
    }

    private static String sha(Path p) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
    }

    private boolean haConferido() throws IOException {
        try (Stream<Path> s = Files.list(pasta)) {
            return s.anyMatch(p -> p.getFileName().toString().contains("conferido"));
        }
    }

    // --- andamento

    private static final class Gravador implements Andamento {
        final List<String> eventos = new ArrayList<>();
        final List<NpLida> lidas = new ArrayList<>();
        final List<String> passos = new ArrayList<>();
        @Override public void passo(String id, String detalhe) { passos.add(detalhe.isEmpty() ? id : id + "(" + detalhe + ")"); }
        public void etapa(String texto) { eventos.add("etapa:" + texto); }
        public void aviso(String texto) { eventos.add("aviso:" + texto); }
        public void total(int nps) { eventos.add("total:" + nps); }
        public void npLida(NpLida lida) { eventos.add("np:" + lida.np()); lidas.add(lida); }
    }

    @Test
    void emiteEtapaTotalENpLidaNaOrdem() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1), lan(553, 2027, CNPJ, 5, 2));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        siafi.deducoes.put(2, List.of(new Deducao("6190", CNPJ, 5)));
        var g = new Gravador();
        ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, g);
        var ordem = g.eventos;
        assertTrue(ordem.get(0).startsWith("etapa:"), ordem.toString());
        int iTotal = ordem.indexOf("total:3");
        assertTrue(iTotal > 0, ordem.toString());
        assertTrue(ordem.indexOf("etapa:Lendo o resultado do GERCOMP.") < iTotal, ordem.toString());
        assertEquals(List.of(552, 999, 553), g.lidas.stream().map(Andamento.NpLida::np).toList());
        assertTrue(ordem.indexOf("np:552") > iTotal);
        var a = g.lidas.get(0);
        assertEquals(Andamento.NpLida.Situacao.CONFERE, a.situacao());
        assertEquals(2026, a.ano());
        assertEquals(8853, a.valorCentavos());
        assertFalse(a.favorecido().isEmpty());
        var b = g.lidas.get(1);
        assertEquals(Andamento.NpLida.Situacao.DIVERGE, b.situacao());
        assertEquals("NP ausente na planilha", b.motivo());
        assertEquals("", b.favorecido());
        assertEquals(Andamento.NpLida.Situacao.OUTRO_ANO, g.lidas.get(2).situacao());
    }

    @Test
    void emiteOsPassosNaOrdem() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        var g = new Gravador();
        ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, g);
        assertEquals(List.of("ler", "gercomp", "nps(1 de 2)", "nps(2 de 2)", "comparar", "gravar"), g.passos);
    }

    @Test
    void andamentoNaoMudaOResumoNemAPlanilha() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        var r1 = ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, Andamento.NENHUM);
        var r2 = ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, new Gravador());
        assertEquals(r1.verdes(), r2.verdes());
        assertEquals(r1.vermelhos(), r2.vermelhos());
        assertEquals(r1.foraDaPlanilha(), r2.foraDaPlanilha());
        assertEquals(r1.reinf(), r2.reinf());
        assertEquals(ConferenciaImpostosService.formatarResumo(r1).replaceAll("(?m)^Planilha gravada em: .*$", ""),
                ConferenciaImpostosService.formatarResumo(r2).replaceAll("(?m)^Planilha gravada em: .*$", ""));
        assertEquals(6190.0, num(c(aba(r1.saida(), null), "G15")));
        assertEquals(6190.0, num(c(aba(r2.saida(), null), "G15")));
    }

    @Test
    void avisosAntigosContinuamFuncionando() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        rodar();
        assertTrue(avisos.contains("Lendo a nota de pagamento 552 (1 de 1)."), avisos.toString());
        assertTrue(avisos.contains("Abrindo o GERCOMP e pesquisando as deduções."), avisos.toString());
    }

    // --- os casos do Python

    @Test
    void executarFeliz() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        String antes = sha(modelo);
        var r = rodar();
        assertTrue(r.saida().getFileName().toString().endsWith(" - conferido.xlsx") && Files.exists(r.saida()));
        assertEquals(1, r.verdes());
        assertEquals(List.of(999), r.foraDaPlanilha());
        assertEquals(List.of(6), r.linhasNaoNp());
        assertEquals(6190.0, num(c(aba(r.saida(), null), "G15")));
        assertEquals(antes, sha(modelo));
        assertEquals(List.of("ir", "pesquisar"), siafi.chamadas.subList(0, 2));
        assertEquals(List.of("abrir 0 1", "abrir 1 1"), siafi.abertas());
        assertEquals(LocalDate.of(2027, 11, 30), siafi.filtros.pagamentoAte());
        assertEquals(LocalDate.of(2026, 10, 22), siafi.filtros.vencimentoAte());
        assertEquals(LocalDate.of(2026, 9, 1), siafi.filtros.pagamentoDe());
        assertEquals("REALIZADO", siafi.filtros.status());
        assertEquals("DEDUCAO", siafi.filtros.tipoCompromisso());
        assertEquals("FAVORECIDO_RECOLHEDOR", siafi.filtros.agrupamento());
    }

    @Test
    void npRepetidaNoGercompSomaEAbreUmaVezSo() {
        siafi.lancamentos = List.of(lan(564, 2026, CNPJ, 21907, 0), lan(564, 2026, CNPJ, 11591, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6147", CNPJ, 21907), new Deducao("6190", CNPJ, 11591)));
        var r = rodar();
        assertEquals(1, r.verdes());
        assertEquals(List.of(), r.vermelhos());
        assertEquals(List.of("abrir 0 1"), siafi.abertas());
    }

    @Test
    void divergenciaViraVermelhaEEntraNoResumo() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 9999, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 9999)));
        var r = rodar();
        assertEquals(0, r.verdes());
        assertEquals(List.of("NP 552: valor diferente"), r.vermelhos());
    }

    @Test
    void npDeOutroAnoAparecesSeparadaDeAusente() {
        siafi.lancamentos = List.of(lan(552, 2027, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        var r = rodar();
        assertEquals(List.of(552), r.deOutroAno());
        assertEquals(List.of(), r.foraDaPlanilha());
    }

    @Test
    void paraSemGravarQuandoGercompFalha() throws Exception {
        siafi = new Siafi() {
            @Override public List<LinhaGercomp> lerLinhas() { throw new ParadaNoSiafiException("GERCOMP (ler resultados): sem linhas", null); }
        };
        assertThrows(ParadaNoSiafiException.class, this::rodar);
        assertFalse(haConferido());
    }

    @Test
    void paraNoMeioDasNpsNaoGrava() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(550, 2026, CNPJ, 3859, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.leitorDeducoes = i -> {
            if (i == 1) throw new ParadaNoSiafiException("Documento Hábil (ler a aba Dedução): sem dados", null);
            return siafi.deducoes.get(i);
        };
        assertThrows(ParadaNoSiafiException.class, this::rodar);
        assertFalse(haConferido());
    }

    @Test
    void resumoNaoContemCnpjNemValores() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        // a linha do caminho da planilha vem da pasta temporária (que tem dígitos); o resto não pode ter CNPJ nem valor
        String texto = ConferenciaImpostosService.formatarResumo(rodar()).replaceAll("(?m)^Planilha gravada em: .*$", "");
        assertFalse(java.util.regex.Pattern.compile("\\d{14}").matcher(texto).find());
        assertFalse(java.util.regex.Pattern.compile("\\d+,\\d{2}").matcher(texto).find());
        assertTrue(texto.contains("999"));
    }

    @Test
    void diaForaDoIntervaloEhRecusadoAntesDeTudo() {
        var e = assertThrows(PlanilhaException.class,
                () -> ConferenciaImpostosService.executar(siafi, siafi, modelo, 30, HOJE, feriados, avisos::add));
        assertEquals("O dia de vencimento deve estar entre 20 e 25.", e.getMessage());
        assertEquals(List.of(), siafi.chamadas);
    }

    @Test
    void planilhaInexistenteEhRecusadaAntesDeTudo(@TempDir Path outra) {
        var e = assertThrows(PlanilhaException.class, () -> ConferenciaImpostosService.executar(siafi, siafi,
                outra.resolve("nao-existe.xlsx"), 22, HOJE, feriados, avisos::add));
        assertTrue(e.getMessage().startsWith("Planilha não encontrada: "), e.getMessage());
        assertEquals(List.of(), siafi.chamadas);
    }

    @Test
    void emJaneiroAceitaNpsDoAnoAnterior() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        var r = rodar(LocalDate.of(2027, 1, 15));
        assertEquals(1, r.verdes());
        assertEquals(List.of(), r.deOutroAno());
    }

    private void cedae(long a, long b) {
        siafi.lancamentos = List.of(lan(492, 2026, "99000001000100", a, 0), lan(492, 2026, "99000002000100", b, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", "99000001000100", a), new Deducao("6190", "99000002000100", b)));
    }

    @Test
    void npComDoisRecolhedoresSomaECriaDuasLinhas() throws Exception {
        cedae(367165, 257586);
        var r = rodar();
        assertEquals(List.of(492), r.variosRecolhedores());
        assertEquals(1, r.verdes());
        assertEquals(List.of(), r.vermelhos());
        assertEquals(List.of("abrir 0 1"), siafi.abertas());
        Sheet ws = aba(r.saida(), null);
        assertEquals(99000001000100.0, num(c(ws, "C28")));
        assertEquals(3671.65, num(c(ws, "E28")));
        assertEquals(6190.0, num(c(ws, "G28")));
        assertEquals(99000002000100.0, num(c(ws, "C29")));
        assertEquals(2575.86, num(c(ws, "E29")));
        assertEquals(6190.0, num(c(ws, "G29")));
        assertEquals(6247.51, num(c(ws, "E4")));
    }

    @Test
    void npComDoisRecolhedoresCujaSomaDivergeFicaVermelha() throws Exception {
        cedae(367165, 257585);
        var r = rodar();
        assertEquals(0, r.verdes());
        assertEquals(List.of("NP 492: valor diferente"), r.vermelhos());
        assertEquals(27, aba(r.saida(), null).getLastRowNum() + 1);
    }

    @Test
    void gercompComDoisCnpjsMasDeducaoComUmPara() {
        siafi.lancamentos = List.of(lan(492, 2026, "99000001000100", 367165, 0), lan(492, 2026, "99000002000100", 257586, 1));
        siafi.deducoes.put(0, List.of(new Deducao("6190", "99000001000100", 624751)));
        assertThrows(ParadaNoSiafiException.class, this::rodar);
    }

    @Test
    void navegaParaAPaginaDaNp() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 2, 3));
        siafi.deducoes.put(3, List.of(new Deducao("6190", CNPJ, 8853)));
        rodar();
        assertEquals(List.of("abrir 3 2"), siafi.abertas());
    }

    @Test
    void planilhaComNpQueOGercompNaoTrouxe() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        var r = rodar();
        assertTrue(r.naPlanilhaSemSiafi().contains(490));
        assertFalse(r.naPlanilhaSemSiafi().contains(552));
        Sheet ws = aba(r.saida(), null);
        assertEquals("FFFFEB9C", cor(c(ws, "A2")));
        assertTrue(txt(c(ws, "F2")).contains("GERCOMP"));
    }

    @Test
    void abreAAbaDeducaoDepoisDaNpEAntesDeLer() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        rodar();
        List<String> ordem = siafi.chamadas.stream().filter(c -> !c.equals("ir") && !c.equals("pesquisar")).toList();
        assertEquals(List.of("abrir 0 1", "aba", "voltar"), ordem);
    }

    @Test
    void npDeDarEConferidaMasNaoEntraEmCodigo() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao(null, CNPJ, 8853)));
        var r = rodar();
        assertEquals(1, r.verdes());
        assertEquals(List.of(552), r.dar());
        Sheet ws = aba(r.saida(), null);
        assertTrue(c(ws, "G15") == null || c(ws, "G15").getCellType() == CellType.BLANK);
        assertEquals("FFC6EFCE", cor(c(ws, "A15")));
    }

    @Test
    void npQueMisturaDarEDarfSoGravaCodigoNaLinhaDoDarf() throws Exception {
        siafi.lancamentos = List.of(lan(564, 2026, CNPJ, 21907, 0), lan(564, 2026, CNPJ, 11591, 0));
        siafi.deducoes.put(0, List.of(new Deducao(null, CNPJ, 21907), new Deducao("6190", CNPJ, 11591)));
        var r = rodar();
        assertEquals(1, r.verdes());
        assertEquals(List.of(564), r.mistas());
        assertEquals(List.of(), r.dar());
        Sheet ws = aba(r.saida(), null);
        assertTrue(c(ws, "G23") == null || c(ws, "G23").getCellType() == CellType.BLANK);
        assertEquals(6190.0, num(c(ws, "G24")));
    }

    @Test
    void npMistaComVariosRecolhedoresPara() {
        siafi.lancamentos = List.of(lan(564, 2026, "99000001000100", 21907, 0), lan(564, 2026, "99000002000100", 11591, 1));
        siafi.deducoes.put(0, List.of(new Deducao(null, "99000001000100", 21907),
                new Deducao("6190", "99000001000100", 5000), new Deducao("6190", "99000002000100", 6591)));
        var e = assertThrows(ParadaNoSiafiException.class, this::rodar);
        assertTrue(e.getMessage().contains("DAR"), e.getMessage());
    }

    @Test
    void resumoListaAsNpsDeDar() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao(null, CNPJ, 8853)));
        assertTrue(ConferenciaImpostosService.formatarResumo(rodar()).contains("DAR"));
    }

    @Test
    void reinfLeUmPredocPorNaturezaEGravaAAba() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853, "17002", 0)));
        siafi.predocs.put(0, new Predoc("DESCRICAO DA NE", List.of(new PredocLinha(CNPJ, 175000, 8853))));
        var r = rodar();
        assertEquals(List.of("predoc 0", "fechar_predoc"),
                siafi.chamadas.stream().filter(c -> c.equals("fechar_predoc") || c.startsWith("predoc")).toList());
        assertTrue(siafi.chamadas.indexOf("fechar_predoc") < siafi.chamadas.indexOf("voltar"));
        Sheet ws = aba(r.saida(), "Reinf");
        assertEquals("NP", txt(ws.getRow(0).getCell(0)));
        assertEquals("CNPJ", txt(ws.getRow(0).getCell(1)));
        assertEquals("Natureza de rendimento", txt(ws.getRow(0).getCell(2)));
        Row l2 = ws.getRow(1);
        assertEquals(552.0, num(l2.getCell(0)));
        assertEquals(CNPJ, txt(l2.getCell(1)));
        assertEquals("17002", txt(l2.getCell(2)));
        assertEquals("26/08/2026", txt(l2.getCell(3)));
        assertEquals("DESCRICAO DA NE", txt(l2.getCell(4)));
        assertEquals(1750.0, num(l2.getCell(5)));
        assertEquals(88.53, num(l2.getCell(6)));
        assertEquals("teste", txt(l2.getCell(7)));
        assertEquals(1, r.reinf());
        assertEquals(List.of(), r.semReinf());
        assertTrue(ConferenciaImpostosService.formatarResumo(r).contains("Pagamentos gravados na aba Reinf: 1"));
    }

    @Test
    void reinfDuasNaturezasNaMesmaNpGeramDoisPreDocs() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 5000, "17099", 0), new Deducao("6147", CNPJ, 3853, "17002", 1)));
        siafi.predocs.put(0, new Predoc("A", List.of(new PredocLinha(CNPJ, 100000, 5000))));
        siafi.predocs.put(1, new Predoc("B", List.of(new PredocLinha(CNPJ, 80000, 3853))));
        var r = rodar();
        Sheet ws = aba(r.saida(), "Reinf");
        assertEquals("17099", txt(ws.getRow(1).getCell(2)));
        assertEquals("A", txt(ws.getRow(1).getCell(4)));
        assertEquals("17002", txt(ws.getRow(2).getCell(2)));
        assertEquals("B", txt(ws.getRow(2).getCell(4)));
    }

    @Test
    void divergenciaNaoEntraNaAbaReinf() throws Exception {
        // Review Focus 3: NP que não bate com a planilha não vai para a declaração e é listada.
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 1, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 1, "17002", 0)));
        siafi.predocs.put(0, new Predoc("A", List.of(new PredocLinha(CNPJ, 10, 1))));
        var r = rodar();
        assertNull(aba(r.saida(), "Reinf"));
        assertEquals(0, r.reinf());
        assertEquals(List.of(552), r.semReinf());
        String texto = ConferenciaImpostosService.formatarResumo(r);
        assertTrue(texto.contains("NÃO entraram na aba Reinf (divergem da planilha): 1"), texto);
        assertTrue(texto.contains("  - NP 552"));
    }

    @Test
    void reinfErroNoPredocNaoGravaPlanilha() throws Exception {
        siafi = new Siafi() {
            @Override public void abrirPredoc(int indice) {
                throw new ParadaNoSiafiException("Documento Hábil (abrir o Pré-Doc): sem botão", null);
            }
        };
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853, "17002", 0)));
        assertThrows(ParadaNoSiafiException.class, this::rodar);
        assertFalse(haConferido());
    }

    @Test
    void reinfAbaJaExistentePara() throws Exception {
        try (var in = Files.newInputStream(modelo)) {
            XSSFWorkbook wb = new XSSFWorkbook(in);
            wb.createSheet("Reinf");
            try (var out = Files.newOutputStream(modelo)) { wb.write(out); }
        }
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853, "17002", 0)));
        siafi.predocs.put(0, new Predoc("A", List.of(new PredocLinha(CNPJ, 10, 8853))));
        var e = assertThrows(PlanilhaException.class, this::rodar);
        assertTrue(e.getMessage().contains("Reinf"), e.getMessage());
    }

    @Test
    void erroNaLeituraDaNpDizQualNp() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.leitorDeducoes = i -> {
            throw new ParadaNoSiafiException("Documento Hábil (ler a aba Dedução): A Natureza está em formato inesperado: 'X'", null);
        };
        var e = assertThrows(ParadaNoSiafiException.class, this::rodar);
        assertTrue(e.getMessage().matches("(?s).*NP 552: .*A Natureza .* 'X'.*"), e.getMessage());
    }

    @Test
    void naturezaCorrigidaApareceNoResumoEAAbaUsaANormalizada() throws Exception {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853, "17002", 0, "170002")));
        siafi.predocs.put(0, new Predoc("A", List.of(new PredocLinha(CNPJ, 175000, 8853))));
        var r = rodar();
        assertEquals(List.of("NP 552: 170002 -> 17002"), r.naturezasCorrigidas());
        assertEquals("17002", txt(aba(r.saida(), "Reinf").getRow(1).getCell(2)));
        assertTrue(ConferenciaImpostosService.formatarResumo(r).contains("NP 552: 170002 -> 17002"));
    }

    @Test
    void avisaOAndamentoSemDadosSensiveis() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        rodar();
        assertFalse(avisos.isEmpty());
        for (String a : avisos) {
            assertFalse(java.util.regex.Pattern.compile("\\d{14}").matcher(a).find(), a);
        }
    }

    // --- retomada

    private void tresNps() {
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(999, 2026, CNPJ, 100, 1), lan(553, 2026, CNPJ, 5, 2));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 8853)));
        siafi.deducoes.put(1, List.of(new Deducao("6190", CNPJ, 100)));
        siafi.deducoes.put(2, List.of(new Deducao("6190", CNPJ, 5)));
    }

    private void falharNoIndice(int indice) {
        siafi.leitorDeducoes = i -> {
            if (i == indice) throw new ParadaNoSiafiException("Documento Hábil (ler a aba Dedução): sem dados", null);
            return siafi.deducoes.get(i);
        };
    }

    private ConferenciaImpostosService.Resumo rodar(Andamento a, boolean retomar) {
        return ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, a, retomar);
    }

    private static String conteudo(Path arquivo) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (var in = Files.newInputStream(arquivo); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            for (Sheet ws : wb) {
                sb.append('#').append(ws.getSheetName()).append('\n');
                for (Row row : ws) {
                    for (Cell cel : row) {
                        sb.append(cel.getAddress()).append('=').append(switch (cel.getCellType()) {
                            case NUMERIC -> String.valueOf(cel.getNumericCellValue());
                            case STRING -> cel.getStringCellValue();
                            default -> cel.getCellType().toString();
                        }).append(';');
                    }
                    sb.append('\n');
                }
            }
        }
        return sb.toString();
    }

    private static String textoSemCaminho(ConferenciaImpostosService.Resumo r) {
        return ConferenciaImpostosService.formatarResumo(r).replaceAll("(?m)^Planilha gravada em: .*$", "");
    }

    @Test
    void retomadaLeSoAsNpsQueFaltamEDaOMesmoResumo(@TempDir Path outra) throws Exception {
        tresNps();
        // execução de referência, sem parada, numa pasta à parte
        Path modeloOutra = outra.resolve(modelo.getFileName());
        Files.copy(modelo, modeloOutra);
        var referencia = ConferenciaImpostosService.executar(siafi, siafi, modeloOutra, 22, HOJE, feriados, Andamento.NENHUM, false);
        siafi.chamadas.clear();

        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        assertEquals(2, ProgressoConferencia.quantasLidas(modelo));
        siafi.chamadas.clear();

        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        var g = new Gravador();
        var r = rodar(g, true);
        assertEquals(List.of("abrir 2 1"), siafi.abertas());
        assertEquals(List.of(552, 999, 553), g.lidas.stream().map(Andamento.NpLida::np).toList());
        assertEquals(textoSemCaminho(referencia), textoSemCaminho(r));
        assertEquals(conteudo(referencia.saida()), conteudo(r.saida()));
        assertFalse(ProgressoConferencia.existe(modelo));
    }

    @Test
    void retomadaTambemEmitePassos() {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        var g = new Gravador();
        rodar(g, true);
        assertEquals(List.of("ler", "gercomp", "nps(1 de 3)", "nps(2 de 3)", "nps(3 de 3)", "comparar", "gravar"),
                g.passos);
    }

    private static final class Cronometrado implements Andamento {
        final List<Integer> nps = new ArrayList<>();
        final List<Long> duracoes = new ArrayList<>();
        final List<Map<String, Long>> etapas = new ArrayList<>();
        public void etapa(String texto) { }
        public void total(int n) { }
        public void npLida(NpLida lida) { }
        @Override public void tempoNp(int np, long duracaoMs, Map<String, Long> msPorEtapa) {
            nps.add(np);
            duracoes.add(duracaoMs);
            etapas.add(msPorEtapa);
        }
    }

    @Test
    void emiteTempoPorNpComRelogioInjetado() {
        tresNps();
        long[] ns = {0};
        siafi.aoChamar = c -> ns[0] += switch (c) {
            case "abrir" -> 6_000_000_000L;
            case "aba" -> 2_000_000_000L;
            case "voltar" -> 2_000_000_000L;
            default -> 0L;
        };
        var a = new Cronometrado();
        ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, a, false, () -> ns[0]);
        assertEquals(List.of(552, 999, 553), a.nps);
        assertEquals(List.of(10_000L, 10_000L, 10_000L), a.duracoes);
        assertEquals(6_000L, a.etapas.get(0).get(ConferenciaImpostosService.ETAPA_ABRIR_NP));
        assertEquals(2_000L, a.etapas.get(0).get(ConferenciaImpostosService.ETAPA_DEDUCAO));
        assertEquals(2_000L, a.etapas.get(0).get(ConferenciaImpostosService.ETAPA_VOLTAR));
        assertTrue(a.etapas.get(0).containsKey(ConferenciaImpostosService.ETAPA_PREDOC));
    }

    @Test
    void npReaproveitadaDaRetomadaNaoEmiteTempo() {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        var a = new Cronometrado();
        ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, HOJE, feriados, a, true);
        assertEquals(List.of(553), a.nps, "só a NP lida de fato no SIAFI");
    }

    private static final class Interrompivel implements Andamento {
        volatile boolean ligada;
        public void etapa(String texto) { }
        public void total(int nps) { }
        public void npLida(NpLida lida) { }
        @Override public boolean interrompido() { return ligada; }
    }

    @Test
    void interrompidoNoMeioDeUmaNpTerminaAnpEGravaOProgresso() {
        tresNps();
        var andamento = new Interrompivel();
        siafi.leitorDeducoes = i -> {
            if (i == 1) andamento.ligada = true; // o usuário clica Interromper durante a leitura da NP 2
            return siafi.deducoes.get(i);
        };
        ParadaNoSiafiException parou = assertThrows(ParadaNoSiafiException.class, () -> rodar(andamento, false));
        assertTrue(parou.onde().contains("interrompido por você"), parou.onde());
        assertEquals(List.of("abrir 0 1", "abrir 1 1"), siafi.abertas());
        assertEquals("voltar", siafi.chamadas.get(siafi.chamadas.size() - 1), "o SIAFI voltou à lista");
        assertEquals(2, ProgressoConferencia.quantasLidas(modelo));
    }

    @Test
    void retomarDepoisDeInterrompidoDaOMesmoResumoDeUmaExecucaoLimpa(@TempDir Path outra) throws Exception {
        tresNps();
        Path modeloOutra = outra.resolve(modelo.getFileName());
        Files.copy(modelo, modeloOutra);
        var referencia = ConferenciaImpostosService.executar(siafi, siafi, modeloOutra, 22, HOJE, feriados, Andamento.NENHUM, false);
        siafi.chamadas.clear();
        var andamento = new Interrompivel();
        siafi.leitorDeducoes = i -> {
            if (i == 0) andamento.ligada = true;
            return siafi.deducoes.get(i);
        };
        assertThrows(ParadaNoSiafiException.class, () -> rodar(andamento, false));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        siafi.chamadas.clear();
        var r = rodar(Andamento.NENHUM, true);
        assertEquals(List.of("abrir 1 1", "abrir 2 1"), siafi.abertas());
        assertEquals(textoSemCaminho(referencia), textoSemCaminho(r));
        assertEquals(conteudo(referencia.saida()), conteudo(r.saida()));
    }

    @Test
    void semRetomarApagaOProgressoAntigoELeTudo() throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        assertEquals(2, ProgressoConferencia.quantasLidas(modelo));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        siafi.chamadas.clear();
        rodar(Andamento.NENHUM, false);
        assertEquals(List.of("abrir 0 1", "abrir 1 1", "abrir 2 1"), siafi.abertas());
        assertFalse(ProgressoConferencia.existe(modelo));
    }

    @Test
    void retomarComPeriodoDiferenteDescartaELeTudo() throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        siafi.chamadas.clear();
        var g = new Gravador();
        ConferenciaImpostosService.executar(siafi, siafi, modelo, 22, LocalDate.of(2026, 11, 9), feriados, g, true);
        assertEquals(List.of("abrir 0 1", "abrir 1 1", "abrir 2 1"), siafi.abertas());
        assertTrue(g.eventos.stream().anyMatch(e -> e.startsWith("aviso:Descartei o progresso anterior: ")), g.eventos.toString());
    }

    @Test
    void npDoProgressoForaDoGercompEIgnorada() throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        // agora o GERCOMP não traz mais a NP 999
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(553, 2026, CNPJ, 5, 2));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        siafi.chamadas.clear();
        var g = new Gravador();
        var r = rodar(g, true);
        assertEquals(List.of("abrir 2 1"), siafi.abertas());
        assertEquals(List.of(552, 553), g.lidas.stream().map(Andamento.NpLida::np).toList());
        assertFalse(r.foraDaPlanilha().contains(999));
        assertFalse(conteudo(r.saida()).contains("999.0"));
    }

    @Test
    void falhaAoGravarProgressoNaoDerrubaAConferencia() throws Exception {
        tresNps();
        Path bloqueio = ProgressoConferencia.caminho(modelo);
        Files.createDirectory(bloqueio);
        Files.writeString(bloqueio.resolve("x"), "x");
        var g = new Gravador();
        var r = rodar(g, false);
        assertTrue(Files.exists(r.saida()));
        assertEquals(1, g.eventos.stream().filter(e -> e.startsWith("aviso:Não consegui gravar o progresso")).count(),
                g.eventos.toString());
    }

    @Test
    void sucessoApagaOProgresso() {
        tresNps();
        rodar(Andamento.NENHUM, false);
        assertFalse(ProgressoConferencia.existe(modelo));
    }

    @Test
    void paradaDeixaOProgressoComAsNpsJaLidas() {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        assertEquals(2, ProgressoConferencia.quantasLidas(modelo));
    }

    @Test
    void retomadaComValorDaNpMudadoNoGercompLeDeNovoEDaOMesmoResultadoDaExecucaoLimpa(@TempDir Path outra) throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        // a dedução da NP 552 foi corrigida antes de continuar: o GERCOMP agora mostra outro valor
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 9000, 0), lan(999, 2026, CNPJ, 100, 1), lan(553, 2026, CNPJ, 5, 2));
        siafi.deducoes.put(0, List.of(new Deducao("6190", CNPJ, 9000)));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        Path modeloOutra = outra.resolve(modelo.getFileName());
        Files.copy(modelo, modeloOutra);
        var referencia = ConferenciaImpostosService.executar(siafi, siafi, modeloOutra, 22, HOJE, feriados, Andamento.NENHUM, false);
        siafi.chamadas.clear();

        var g = new Gravador();
        var r = rodar(g, true);
        assertEquals(List.of("abrir 0 1", "abrir 2 1"), siafi.abertas(), "a NP 552 mudou: reabre; a 999 não");
        assertTrue(g.eventos.stream().anyMatch(e -> e.startsWith("aviso:") && e.contains("552")), g.eventos.toString());
        assertEquals(textoSemCaminho(referencia), textoSemCaminho(r));
        assertEquals(conteudo(referencia.saida()), conteudo(r.saida()));
    }

    @Test
    void retomadaComNovaLinhaDeOutroCnpjNoGercompPararIgualAExecucaoLimpa() throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        // o GERCOMP da NP 552 ganhou uma segunda linha, de outro CNPJ, que a aba Dedução não confirma
        siafi.lancamentos = List.of(lan(552, 2026, CNPJ, 8853, 0), lan(552, 2026, "22222222222222", 10, 3),
                lan(999, 2026, CNPJ, 100, 1), lan(553, 2026, CNPJ, 5, 2));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        var limpa = assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        siafi.chamadas.clear();
        var retomada = assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, true));
        assertEquals(limpa.getMessage(), retomada.getMessage());
        assertTrue(retomada.getMessage().contains("NP 552"));
    }

    @Test
    void retomadaSemMudancaNoGercompContinuaReaproveitandoAsLeituras() throws Exception {
        tresNps();
        falharNoIndice(2);
        assertThrows(ParadaNoSiafiException.class, () -> rodar(Andamento.NENHUM, false));
        siafi.leitorDeducoes = i -> siafi.deducoes.get(i);
        siafi.chamadas.clear();
        var g = new Gravador();
        rodar(g, true);
        assertEquals(List.of("abrir 2 1"), siafi.abertas());
        assertTrue(g.eventos.stream().noneMatch(e -> e.startsWith("aviso:")), g.eventos.toString());
    }
}
