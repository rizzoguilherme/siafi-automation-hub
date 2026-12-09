package br.tesouraria.siafi.impostos.planilha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import br.tesouraria.siafi.core.telas.ReinfPage.Parte;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Beneficiario;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Config;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Natureza;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Pagamento;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Separacao;

/** Espelha scripts/tests/reinf_impostos/test_planilha.py. */
class PlanilhaReinfTest {
    private static final String A = "11111111000111";
    private static final String B = "22222222000122";
    private static final Map<String, List<String>> PALAVRAS = PlanilhaReinf.carregarConfig().palavras();

    @TempDir
    Path pasta;

    private static RegistroReinf reg(int np, String cnpj, String nat) {
        return reg(np, cnpj, nat, 1000, 15, "OBS", "");
    }

    private static RegistroReinf reg(int np, String cnpj, String nat, long base, long total, String obs, String nome) {
        return new RegistroReinf(np, cnpj, nat, "26/08/2026", obs, base, total, nome);
    }

    private Path planilha(RegistroReinf... registros) throws IOException {
        Path modelo = ModeloPlanilha.copia(pasta);
        return PlanilhaImpostos.gravarConferido(modelo, List.of(), List.of(), List.of(), List.of(), List.of(registros));
    }

    private static void editar(Path arquivo, java.util.function.Consumer<Sheet> alteracao) throws IOException {
        XSSFWorkbook wb;
        try (var in = Files.newInputStream(arquivo)) {
            wb = new XSSFWorkbook(in);
        }
        alteracao.accept(wb.getSheet("Reinf"));
        try (OutputStream out = Files.newOutputStream(arquivo)) {
            wb.write(out);
        }
        wb.close();
    }

    @Test
    void idaEVoltaComAAbaGravadaPeloConferir() throws IOException {
        var regs = List.of(reg(552, A, "17002", 87545, 5121, "OBS", ""), reg(553, A, "17099"));
        assertEquals(regs, PlanilhaReinf.lerAbaReinf(planilha(regs.toArray(new RegistroReinf[0]))));
    }

    @Test
    void cnpjComZerosAEsquerdaSobrevive() throws IOException {
        var lidos = PlanilhaReinf.lerAbaReinf(planilha(reg(1, "00123456000199", "17002")));
        assertEquals("00123456000199", lidos.get(0).cnpj());
    }

    @Test
    void agrupaPorCnpjENaturezaNaOrdemDeChegada() {
        var regs = List.of(reg(1, A, "17002"), reg(2, B, "17002"), reg(3, A, "17099"),
                reg(4, A, "17002", 500, 7, "OBS", ""));
        List<Beneficiario> grupos = PlanilhaReinf.agrupar(regs);
        assertEquals(List.of(A, B), grupos.stream().map(Beneficiario::cnpj).toList());
        Natureza primeira = grupos.get(0).naturezas().get(0);
        assertEquals("17002", primeira.codigo());
        assertEquals(List.of(1, 4), primeira.pagamentos().stream().map(Pagamento::np).toList());
        assertEquals("17099", grupos.get(0).naturezas().get(1).codigo());
        assertEquals(1500, primeira.baseCentavos());
        assertEquals(22, primeira.retencaoCentavos());
    }

    @Test
    void semAbaReinfPara() throws IOException {
        Path caminho = ModeloPlanilha.copia(pasta);
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.lerAbaReinf(caminho));
        assertTrue(e.getMessage().contains("conferido"), e.getMessage());
    }

    @Test
    void cabecalhoAlteradoPara() throws IOException {
        Path caminho = planilha(reg(1, A, "17002"));
        editar(caminho, aba -> aba.getRow(0).getCell(2).setCellValue("Outro"));
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.lerAbaReinf(caminho));
        assertTrue(e.getMessage().contains("cabeçalho"), e.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"2,ABC,natureza", "1,123,CNPJ", "4,,observação", "3,2026-08-26,data", "5,abc,valor"})
    void linhaInvalidaPara(int coluna, String valor, String trecho) throws IOException {
        Path caminho = planilha(reg(1, A, "17002"));
        editar(caminho, aba -> {
            Row linha = aba.getRow(1);
            if (valor == null || valor.isEmpty()) {
                linha.removeCell(linha.getCell(coluna));
            } else {
                linha.getCell(coluna).setCellValue(valor);
            }
        });
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.lerAbaReinf(caminho));
        assertTrue(e.getMessage().contains(trecho), e.getMessage());
    }

    @Test
    void abaVaziaPara() throws IOException {
        Path caminho = planilha(reg(1, A, "17002"));
        editar(caminho, aba -> aba.removeRow(aba.getRow(1)));
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.lerAbaReinf(caminho));
        assertTrue(e.getMessage().contains("nenhuma linha"), e.getMessage());
    }

    @Test
    void configPadraoSeparaOsCorreiosPeloNomeETemPalavrasDos4Impostos() {
        Config c = PlanilhaReinf.carregarConfig();
        assertEquals(List.of("CORREIOS"), c.separacao().nomes());
        assertEquals(Set.of("IR", "CSLL", "COFINS", "PIS"), c.palavras().keySet());
    }

    @Test
    void separacaoPorNomeAchaCorreiosEIgnoraOutros() {
        var sep = new Separacao(Set.of(), List.of("CORREIOS"));
        assertTrue(sep.vale(A, "EMPRESA BRASILEIRA DE CORREIOS E TELÉGRAFOS"));
        assertTrue(sep.vale(A, "ect - correios"));
        assertFalse(sep.vale(A, "LIGHT SERVICOS DE ELETRICIDADE"));
        assertFalse(sep.vale(A, "ANTICORREIOSA LTDA"));
        assertFalse(sep.vale(A, ""));
    }

    @Test
    void separacaoPorCnpjContinuaValendo() {
        var sep = new Separacao(Set.of(A), List.of());
        assertTrue(sep.vale(A, "QUALQUER"));
        assertFalse(sep.vale(B, "QUALQUER"));
    }

    @Test
    void nomeVaiEVoltaPelaAbaReinf() throws IOException {
        var lidos = PlanilhaReinf.lerAbaReinf(planilha(reg(1, A, "17002", 1000, 15, "OBS", "EMPRESA BRASILEIRA DE CORREIOS")));
        assertEquals("EMPRESA BRASILEIRA DE CORREIOS", lidos.get(0).nome());
    }

    @Test
    void agrupaCorreiosSoPeloNomeSemListaDeCnpj() {
        Config cfg = PlanilhaReinf.carregarConfig();
        var regs = List.of(reg(1, A, "17006", 1000, 15, "CSLL", "EMPRESA BRASILEIRA DE CORREIOS"),
                reg(2, B, "17002", 1000, 15, "x", "OUTRA LTDA"));
        var grupos = PlanilhaReinf.agrupar(regs, cfg.separacao(), cfg.palavras());
        assertEquals("CSLL", grupos.get(0).naturezas().get(0).pagamentos().get(0).imposto());
        assertEquals(null, grupos.get(1).naturezas().get(0).pagamentos().get(0).imposto());
    }

    @ParameterizedTest
    @CsvSource({"RETENCAO DE IRRF s/ servicos,IR", "Retenção da CSLL,CSLL", "COFINS retida,COFINS", "PIS/PASEP,PIS",
            "imposto de renda,IR"})
    void classificaOImpostoPelaObservacao(String obs, String imposto) {
        assertEquals(imposto, PlanilhaReinf.classificarImposto(1, obs, PALAVRAS));
    }

    // nenhum, dois, e "IR" dentro de palavra não conta
    @ParameterizedTest
    @ValueSource(strings = {"SEM IMPOSTO NENHUM", "IRRF E CSLL", "ESPIRITO"})
    void observacaoQueNaoCitaExatamenteUmImpostoPara(String obs) {
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.classificarImposto(5, obs, PALAVRAS));
        assertTrue(e.getMessage().contains("exatamente um imposto"), e.getMessage());
    }

    @Test
    void soQuemEstaNaListaSeparaPorImposto() {
        var sep = new Separacao(Set.of(A), List.of());
        var regs = List.of(reg(1, A, "17006", 1000, 15, "IRRF", ""), reg(1, A, "17006", 1000, 15, "CSLL", ""),
                reg(2, B, "17002", 1000, 15, "IRRF", ""));
        var grupos = PlanilhaReinf.agrupar(regs, sep, PALAVRAS);
        assertEquals(List.of("IR", "CSLL"), grupos.get(0).naturezas().get(0).pagamentos().stream().map(Pagamento::imposto).toList());
        assertEquals(null, grupos.get(1).naturezas().get(0).pagamentos().get(0).imposto()); // B não está na lista: agregada
        assertEquals(List.of("NP 2"), PlanilhaReinf.avisosDeImpostos(regs, sep, PALAVRAS)); // avisa o esquecimento
    }

    @Test
    void mesmaNpViraUmQuadroComVariosParesEOBrutoEABaseUmaVez() {
        var sep = new Separacao(Set.of(A), List.of());
        var regs = List.of(reg(7, A, "17006", 100000, 100, "CSLL", ""), reg(7, A, "17006", 100000, 65, "PIS/PASEP", ""),
                reg(7, A, "17006", 100000, 300, "COFINS", ""));
        var natureza = PlanilhaReinf.agrupar(regs, sep, PALAVRAS).get(0).naturezas().get(0);
        var quadros = natureza.detalhamentos();
        assertEquals(1, quadros.size());
        assertEquals(List.of(new Parte("CSLL", 100000, 100), new Parte("PIS", 100000, 65), new Parte("COFINS", 100000, 300)),
                quadros.get(0).partes());
        assertEquals(100000, quadros.get(0).brutoCentavos());
        assertEquals("CSLL / PIS/PASEP / COFINS", quadros.get(0).observacao());
    }

    @Test
    void basesDiferentesNaMesmaNpENaturezaParam() {
        var sep = new Separacao(Set.of(A), List.of());
        var regs = List.of(reg(7, A, "17006", 100000, 100, "CSLL", ""), reg(7, A, "17006", 90000, 65, "PIS", ""));
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.agrupar(regs, sep, PALAVRAS));
        assertTrue(e.getMessage().contains("bases de cálculo diferentes"), e.getMessage());
    }

    @Test
    void npsDiferentesOuAgregadaContinuamUmQuadroPorPagamento() {
        var sep = new Separacao(Set.of(A), List.of());
        var regs = List.of(reg(7, A, "17006", 1000, 15, "IRRF", ""), reg(8, A, "17006", 1000, 15, "IRRF", ""));
        assertEquals(2, PlanilhaReinf.agrupar(regs, sep, PALAVRAS).get(0).naturezas().get(0).detalhamentos().size());
        var regs2 = List.of(reg(7, B, "17002", 1000, 15, "x", ""), reg(7, B, "17002", 1000, 15, "y", ""));
        assertEquals(2, PlanilhaReinf.agrupar(regs2).get(0).naturezas().get(0).detalhamentos().size());
    }

    @Test
    void mesmoImpostoDuasVezesNaMesmaNpENaturezaPara() {
        var sep = new Separacao(Set.of(A), List.of());
        var regs = List.of(reg(7, A, "17006", 1000, 15, "IRRF", ""), reg(7, A, "17006", 1000, 15, "IR retido", ""));
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> PlanilhaReinf.agrupar(regs, sep, PALAVRAS));
        assertTrue(e.getMessage().contains("duas vezes"), e.getMessage());
    }
}
