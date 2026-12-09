package br.tesouraria.siafi.impostos.planilha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static br.tesouraria.siafi.impostos.planilha.ModeloPlanilha.CNPJ;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Espelha scripts/tests/conferencia_impostos/test_planilha_comparar.py. */
class PlanilhaImpostosCompararTest {
    @TempDir
    Path pasta;

    private List<LinhaImposto> modelo() {
        return PlanilhaImpostos.ler(ModeloPlanilha.original());
    }

    @Test
    void lerModelo() {
        List<LinhaImposto> linhas = modelo();
        assertEquals(26, linhas.size());
        assertEquals(490, linhas.get(0).np());
        assertEquals(CNPJ, linhas.get(0).cnpj());
        assertEquals(83788, linhas.get(0).valorCentavos());
    }

    @Test
    void np552Confere() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(552, 2026, CNPJ, 8853, null)), modelo()).resultados().get(0);
        assertTrue(r.confere());
        assertEquals(List.of(15), r.linhas());
    }

    @Test
    void np564SomaDuasLinhas() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(564, 2026, CNPJ, 33498, null)), modelo()).resultados().get(0);
        assertTrue(r.confere());
        assertEquals(List.of(23, 24), r.linhas());
    }

    @Test
    void valorDiferenteMotivo() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(552, 2026, CNPJ, 8854, null)), modelo()).resultados().get(0);
        assertFalse(r.confere());
        assertTrue(r.motivo().contains("valor"));
    }

    @Test
    void cnpjDiferenteMotivo() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(552, 2026, "99000001000100", 8853, null)), modelo()).resultados().get(0);
        assertFalse(r.confere());
        assertTrue(r.motivo().contains("CNPJ"));
    }

    @Test
    void npAusenteNaPlanilha() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(999, 2026, CNPJ, 100, null)), modelo()).resultados().get(0);
        assertFalse(r.confere());
        assertEquals(List.of(), r.linhas());
        assertTrue(r.motivo().contains("ausente"));
    }

    @Test
    void npDeOutroAnoNaoCasaComAPlanilha() {
        Resultado r = PlanilhaImpostos.comparar(List.of(new Lancamento(552, 2027, CNPJ, 8853, null)), modelo(), Set.of(2026), Set.of())
                .resultados().get(0);
        assertFalse(r.confere());
        assertTrue(r.motivo().contains("ano"));
        assertEquals("NP de outro ano (2027)", r.motivo());
    }

    @Test
    void linhaFlESinalizadaNaoComparada() {
        Comparacao c = PlanilhaImpostos.comparar(List.of(), modelo());
        assertEquals(List.of(6), c.linhasNaoNp().stream().map(LinhaImposto::linha).toList());
    }

    @Test
    void normalizarCnpj() {
        assertEquals(CNPJ, PlanilhaImpostos.normalizarCnpj(11111111111111.0));
        assertEquals(CNPJ, PlanilhaImpostos.normalizarCnpj("11.111.111/1111-11"));
        assertEquals(CNPJ, PlanilhaImpostos.normalizarCnpj("11111111111111"));
        assertEquals("00000000000123", PlanilhaImpostos.normalizarCnpj(123.0));
        assertEquals("00000000000000", PlanilhaImpostos.normalizarCnpj(null));
    }

    @Test
    void numeroNp() {
        assertEquals(552, PlanilhaImpostos.numeroNp("160777/2026NP000552"));
        assertEquals(552, PlanilhaImpostos.numeroNp("NP 552"));
        assertThrows(IllegalArgumentException.class, () -> PlanilhaImpostos.numeroNp("FL"));
    }

    @Test
    void valorEmTextoBrEAceito() throws IOException {
        Path arq = ModeloPlanilha.copia(pasta);
        ModeloPlanilha.editar(arq, ws -> ws.getRow(1).getCell(4).setCellValue("837,88"));
        assertEquals(83788, PlanilhaImpostos.ler(arq).get(0).valorCentavos());
    }

    @Test
    void valorComFormulaParaComErroClaro() throws IOException {
        Path arq = ModeloPlanilha.copia(pasta);
        ModeloPlanilha.editar(arq, ws -> ws.getRow(2).getCell(4).setCellFormula("100+200"));
        PlanilhaException erro = assertThrows(PlanilhaException.class, () -> PlanilhaImpostos.ler(arq));
        assertTrue(erro.getMessage().contains("linha 3"), erro.getMessage());
        assertEquals("O valor da linha 3 é uma fórmula. Troque por um número e rode de novo.", erro.getMessage());
    }

    @Test
    void linhasDaPlanilhaQueOGercompNaoTrouxe() {
        List<LinhaImposto> sem = PlanilhaImpostos.linhasSemLancamento(List.of(new Lancamento(552, 2026, CNPJ, 8853, null)), modelo());
        Set<Integer> nps = sem.stream().map(LinhaImposto::np).collect(Collectors.toSet());
        assertTrue(nps.contains(490));
        assertFalse(nps.contains(552));
        assertFalse(nps.contains(null));
    }

    @Test
    void npComVariosRecolhedoresComparaSoASoma() {
        List<LinhaImposto> linhas = modelo();
        Resultado ok = PlanilhaImpostos.comparar(List.of(new Lancamento(492, 2026, "", 624751, null)), linhas, null, Set.of(492))
                .resultados().get(0);
        assertTrue(ok.confere());
        assertEquals(List.of(4), ok.linhas());
        Resultado ruim = PlanilhaImpostos.comparar(List.of(new Lancamento(492, 2026, "", 624750, null)), linhas, null, Set.of(492))
                .resultados().get(0);
        assertFalse(ruim.confere());
        assertTrue(ruim.motivo().contains("valor"));
    }

    // ---- extras do brief ----

    @Test
    void colunaFaltandoDizQual() throws IOException {
        Path arq = ModeloPlanilha.copia(pasta);
        ModeloPlanilha.editar(arq, ws -> ws.getRow(0).getCell(2).setCellValue("DOCUMENTO FISCAL"));
        PlanilhaException erro = assertThrows(PlanilhaException.class, () -> PlanilhaImpostos.ler(arq));
        assertTrue(erro.getMessage().contains("CNPJ"), erro.getMessage());
        assertTrue(erro.getMessage().contains("coluna C"), erro.getMessage());
    }

    @Test
    void colunaDeValorFaltandoDizQual() throws IOException {
        Path arq = ModeloPlanilha.copia(pasta);
        ModeloPlanilha.editar(arq, ws -> ws.getRow(0).removeCell(ws.getRow(0).getCell(4)));
        PlanilhaException erro = assertThrows(PlanilhaException.class, () -> PlanilhaImpostos.ler(arq));
        assertTrue(erro.getMessage().contains("VALOR"), erro.getMessage());
    }

    @Test
    void arquivoQueNaoAbreDizParaFecharOExcel() {
        PlanilhaException erro = assertThrows(PlanilhaException.class, () -> PlanilhaImpostos.ler(pasta.resolve("nao-existe.xlsx")));
        assertTrue(erro.getMessage().contains("Excel"), erro.getMessage());
    }
}
