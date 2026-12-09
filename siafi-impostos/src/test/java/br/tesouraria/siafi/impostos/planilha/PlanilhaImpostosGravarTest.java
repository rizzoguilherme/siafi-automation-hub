package br.tesouraria.siafi.impostos.planilha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static br.tesouraria.siafi.impostos.planilha.ModeloPlanilha.CNPJ;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Espelha scripts/tests/conferencia_impostos/test_planilha_gravar.py. */
class PlanilhaImpostosGravarTest {
    private static final String VERDE = "FFC6EFCE";
    private static final String VERMELHO = "FFFFC7CE";
    private static final List<CodigoNP> CEDAE = List.of(
            new CodigoNP(492, "6190", 367165, "99000001000100"), new CodigoNP(492, "6190", 257586, "99000002000100"));

    @TempDir
    Path pasta;

    private Path modelo() throws IOException {
        return ModeloPlanilha.copia(pasta);
    }

    private static List<Resultado> resultados(Path modelo, Lancamento... lancamentos) {
        return PlanilhaImpostos.comparar(List.of(lancamentos), PlanilhaImpostos.ler(modelo)).resultados();
    }

    private static Sheet aba(Path arquivo) throws IOException {
        return ModeloPlanilha.abrir(arquivo).getSheetAt(0);
    }

    /** Célula pelo endereço A1 (colunas simples, sem criar). */
    private static Cell c(Sheet ws, String ref) {
        int col = ref.charAt(0) - 'A';
        int linha = Integer.parseInt(ref.substring(1)) - 1;
        var row = ws.getRow(linha);
        return row == null ? null : row.getCell(col);
    }

    private static Cell c(Sheet ws, int linha, int coluna) {
        var row = ws.getRow(linha - 1);
        return row == null ? null : row.getCell(coluna - 1);
    }

    private static Double num(Cell cel) {
        return cel == null || cel.getCellType() != CellType.NUMERIC ? null : cel.getNumericCellValue();
    }

    private static String texto(Cell cel) {
        return cel == null || cel.getCellType() != CellType.STRING ? null : cel.getStringCellValue();
    }

    private static String cor(Cell cel) {
        XSSFColor cor = ((XSSFCell) cel).getCellStyle().getFillForegroundColorColor() instanceof XSSFColor x ? x : null;
        return cor == null ? null : cor.getARGBHex();
    }

    private static int maxRow(Sheet ws) {
        return ws.getLastRowNum() + 1;
    }

    private static String sha(Path p) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));
    }

    @Test
    void pintaVerdeEVermelho() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(552, 2026, CNPJ, 8853, null), new Lancamento(550, 2026, CNPJ, 9999, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of()));
        assertEquals(VERDE, cor(c(ws, "A15")));
        assertEquals(VERMELHO, cor(c(ws, "A16")));
        assertTrue(texto(c(ws, "F16")).contains("valor"));
    }

    @Test
    void colunaGRecebeCodigoComoInteiro() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(552, 2026, CNPJ, 8853, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(552, "6190", 8853, CNPJ))));
        assertEquals("CÓDIGO DARF", texto(c(ws, "G1")));
        assertEquals(6190.0, num(c(ws, "G15")));
    }

    @Test
    void formulasSumifsEmKELEOriginaisPreservadas() throws IOException {
        Path m = modelo();
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, List.of(), List.of()));
        assertEquals("SUMIFS(E:E,A:A,$I2,G:G,K$1)", c(ws, "K2").getCellFormula());
        assertEquals("SUMIFS(E:E,A:A,$I4,G:G,L$1)", c(ws, "L4").getCellFormula());
        // fórmula de matriz do modelo continua matriz, com o mesmo texto
        assertTrue(((XSSFCell) c(ws, "J2")).isPartOfArrayFormulaGroup());
        assertEquals("SUM(SUMIF(A:A, 400, E:E))", c(ws, "J2").getCellFormula());
        assertEquals("SUM(J2:J4)", c(ws, "J5").getCellFormula());
    }

    @Test
    void codigoInediroCriaColuna() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(552, 2026, CNPJ, 8853, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(552, "1708", 8853, CNPJ))));
        assertEquals(1708.0, num(c(ws, "M1")));
        assertEquals("SUMIFS(E:E,A:A,$I2,G:G,M$1)", c(ws, "M2").getCellFormula());
        assertEquals("SUM(M2:M4)", c(ws, "M5").getCellFormula());
    }

    @Test
    void npComDoisCodigosCasaLinhasPorValor() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(564, 2026, CNPJ, 33498, null));
        var codigos = List.of(new CodigoNP(564, "6190", 11591, CNPJ), new CodigoNP(564, "6147", 21907, CNPJ));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, codigos));
        assertEquals(6147.0, num(c(ws, "G23")));
        assertEquals(6190.0, num(c(ws, "G24")));
        assertEquals(27, maxRow(ws));
    }

    @Test
    void npComUmValorEDoisCodigosDivideEmLinhaNovaNoFim() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(552, 2026, CNPJ, 8853, null));
        var codigos = List.of(new CodigoNP(552, "6190", 5000, CNPJ), new CodigoNP(552, "6147", 3853, CNPJ));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, codigos));
        assertEquals(50.0, num(c(ws, "E15")));
        assertEquals(6190.0, num(c(ws, "G15")));
        assertEquals("NP 552", texto(c(ws, "B28")));
        assertEquals(38.53, num(c(ws, "E28")));
        assertEquals(6147.0, num(c(ws, "G28")));
        assertEquals(400.0, num(c(ws, "A28")));
        assertEquals(11111111111111.0, num(c(ws, "C28")));
        assertEquals(400.0, num(c(ws, "I2")));
        assertEquals("SUM(J2:J4)", c(ws, "J5").getCellFormula()); // tabela lateral não deslocou
    }

    @Test
    void originalIntactoESaidaNaoSobrescreve() throws Exception {
        Path m = modelo();
        String antes = sha(m);
        Path primeira = PlanilhaImpostos.gravarConferido(m, List.of(), List.of());
        Path segunda = PlanilhaImpostos.gravarConferido(m, List.of(), List.of());
        assertEquals(antes, sha(m));
        assertTrue(primeira.getFileName().toString().endsWith(" - conferido.xlsx"));
        assertTrue(segunda.getFileName().toString().endsWith(" - conferido (2).xlsx"));
        assertTrue(PlanilhaImpostos.caminhoSaida(m).getFileName().toString().endsWith(" - conferido (3).xlsx"));
    }

    @Test
    void planilhaAbertaNoExcelPara() throws IOException {
        Path m = modelo();
        PlanilhaImpostos.Escritor bloqueado = (wb, destino) -> {
            throw new FileNotFoundException("(O processo não pode acessar o arquivo porque ele está sendo usado por outro processo)");
        };
        PlanilhaException erro = assertThrows(PlanilhaException.class,
                () -> PlanilhaImpostos.gravarConferido(m, List.of(), List.of(), List.of(), List.of(), List.of(), bloqueado));
        assertTrue(erro.getMessage().contains("feche a planilha"), erro.getMessage());
        assertTrue(erro.getMessage().contains("Excel"), erro.getMessage());
        assertEquals("Não consegui gravar: feche a planilha no Excel e tente de novo", erro.getMessage());
        assertFalse(Files.exists(PlanilhaImpostos.caminhoSaida(m).resolveSibling("DARF Limite de Saque (2) - conferido.xlsx")));
    }

    @Test
    void npVermelhaNaoTemValorSobrescritoNemLinhaNova() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(552, 2026, CNPJ, 9999, null)); // planilha tem 88,53
        var codigos = List.of(new CodigoNP(552, "6190", 5000, CNPJ), new CodigoNP(552, "6147", 3853, CNPJ));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, codigos));
        assertEquals(88.53, num(c(ws, "E15")));
        assertNull(num(c(ws, "G15")));
        assertEquals(27, maxRow(ws));
    }

    @Test
    void linhaDaPlanilhaSemLancamentoFicaAmarelaComObservacao() throws IOException {
        Path m = modelo();
        var sem = PlanilhaImpostos.linhasSemLancamento(List.of(), PlanilhaImpostos.ler(m));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, List.of(), List.of(), sem, List.of(), List.of()));
        assertEquals("FFFFEB9C", cor(c(ws, "A2")));
        assertTrue(texto(c(ws, "F2")).contains("GERCOMP"));
    }

    @Test
    void recolhedoresViramLinhasNovasEAContaVaiParaElas() throws IOException {
        Path m = modelo();
        var res = PlanilhaImpostos.comparar(List.of(new Lancamento(492, 2026, "", 624751, null)),
                PlanilhaImpostos.ler(m), null, Set.of(492)).resultados();
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(), List.of(), CEDAE, List.of()));
        assertEquals(29, maxRow(ws));
        Object[][] esperado = {{28, 99000001000100.0, 3671.65}, {29, 99000002000100.0, 2575.86}};
        for (Object[] e : esperado) {
            int linha = (Integer) e[0];
            assertEquals(499.0, num(c(ws, linha, 1)));
            assertEquals("NP 492", texto(c(ws, linha, 2)));
            assertEquals(e[1], num(c(ws, linha, 3)));
            assertEquals(e[2], num(c(ws, linha, 5)));
            assertEquals(6190.0, num(c(ws, linha, 7)));
            assertEquals(VERDE, cor(c(ws, linha, 1)));
        }
        assertEquals(6247.51, num(c(ws, "E4")));
        assertTrue(c(ws, "A4") == null || c(ws, "A4").getCellType() == CellType.BLANK);
        assertTrue(texto(c(ws, "F4")).contains("recolhedores"));
    }

    @Test
    void recolhedoresDeNpQueDivergeNaoCriamLinhas() throws IOException {
        Path m = modelo();
        var res = PlanilhaImpostos.comparar(List.of(new Lancamento(492, 2026, "", 1, null)),
                PlanilhaImpostos.ler(m), null, Set.of(492)).resultados();
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(), List.of(), CEDAE, List.of()));
        assertEquals(27, maxRow(ws));
        assertEquals(499.0, num(c(ws, "A4")));
        assertEquals(VERMELHO, cor(c(ws, "A4")));
    }

    @Test
    void npComDarEDarfSoALinhaDoDarfRecebeOCodigo() throws IOException {
        // NP 564: linha 23 (219,07) é o DAR, linha 24 (115,91) é o DARF
        Path m = modelo();
        var res = resultados(m, new Lancamento(564, 2026, CNPJ, 33498, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(564, "6190", 11591, CNPJ))));
        assertNull(num(c(ws, "G23")));
        assertEquals(6190.0, num(c(ws, "G24")));
    }

    @Test
    void umCodigoCobrindoASomaDasLinhasVaiParaTodas() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(564, 2026, CNPJ, 33498, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(564, "6190", 33498, CNPJ))));
        assertEquals(6190.0, num(c(ws, "G23")));
        assertEquals(6190.0, num(c(ws, "G24")));
    }

    @Test
    void codigoQueNaoCasaComNenhumaLinhaFicaVermelhoESemCodigo() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(564, 2026, CNPJ, 33498, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(564, "6190", 99999, CNPJ))));
        assertNull(num(c(ws, "G23")));
        assertNull(num(c(ws, "G24")));
        assertEquals(VERMELHO, cor(c(ws, "A24")));
        assertTrue(texto(c(ws, "F24")).contains("6190"));
    }

    @Test
    void npVermelhaComVariasLinhasNaoRecebeCodigo() throws IOException {
        Path m = modelo();
        var res = resultados(m, new Lancamento(564, 2026, CNPJ, 1, null));
        Sheet ws = aba(PlanilhaImpostos.gravarConferido(m, res, List.of(new CodigoNP(564, "6190", 11591, CNPJ))));
        assertNull(num(c(ws, "G23")));
        assertNull(num(c(ws, "G24")));
    }

    // ---- aba Reinf (conferir.py passa os registros; sem teste Python direto) ----

    @Test
    void abaReinfTemOCabecalhoEUmaLinhaPorPagamentoComTextoEFormato() throws IOException {
        Path m = modelo();
        var reg = new RegistroReinf(552, "11111111111111", "17001", "05/10/2026", "OBS FICTICIA", 8853, 133, "teste");
        XSSFWorkbook wb = ModeloPlanilha.abrir(PlanilhaImpostos.gravarConferido(m, List.of(), List.of(), List.of(), List.of(), List.of(reg)));
        Sheet r = wb.getSheet("Reinf");
        assertEquals(List.of("NP", "CNPJ", "Natureza de rendimento", "Data de emissão", "Observação", "Base de cálculo", "Total recolhido", "Nome"),
                PlanilhaImpostos.CABECALHO_REINF);
        for (int i = 0; i < 8; i++) {
            assertEquals(PlanilhaImpostos.CABECALHO_REINF.get(i), texto(c(r, 1, i + 1)));
        }
        assertEquals(552.0, num(c(r, 2, 1)));
        assertEquals("11111111111111", texto(c(r, 2, 2)));
        assertEquals("17001", texto(c(r, 2, 3)));
        assertEquals("05/10/2026", texto(c(r, 2, 4)));
        assertEquals("OBS FICTICIA", texto(c(r, 2, 5)));
        assertEquals(88.53, num(c(r, 2, 6)));
        assertEquals(1.33, num(c(r, 2, 7)));
        assertEquals("teste", texto(c(r, 2, 8)));
        assertEquals("@", c(r, 2, 2).getCellStyle().getDataFormatString());
        assertEquals("#,##0.00", c(r, 2, 6).getCellStyle().getDataFormatString());
        assertEquals(1, wb.getNumberOfSheets() - 1);
    }

    @Test
    void semRegistrosNaoCriaAbaReinf() throws IOException {
        Path m = modelo();
        XSSFWorkbook wb = ModeloPlanilha.abrir(PlanilhaImpostos.gravarConferido(m, List.of(), List.of()));
        assertNull(wb.getSheet("Reinf"));
    }

    @Test
    void abaReinfJaExistenteDaErro() throws IOException {
        Path m = modelo();
        try (XSSFWorkbook wb = ModeloPlanilha.abrir(m)) {
            wb.createSheet("Reinf");
            try (var out = Files.newOutputStream(m)) {
                wb.write(out);
            }
        }
        var reg = new RegistroReinf(552, CNPJ, "17001", "05/10/2026", "O", 1, 1, "");
        PlanilhaException erro = assertThrows(PlanilhaException.class,
                () -> PlanilhaImpostos.gravarConferido(m, List.of(), List.of(), List.of(), List.of(), List.of(reg)));
        assertEquals("A planilha já tem uma aba chamada Reinf. Renomeie ou apague essa aba e rode de novo.", erro.getMessage());
    }
}
