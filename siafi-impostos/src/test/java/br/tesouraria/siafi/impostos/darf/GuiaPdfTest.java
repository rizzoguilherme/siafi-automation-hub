package br.tesouraria.siafi.impostos.darf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static br.tesouraria.siafi.impostos.darf.GuiaFicticia.BLOCOS;
import static br.tesouraria.siafi.impostos.darf.GuiaFicticia.DOC_N;
import static br.tesouraria.siafi.impostos.darf.GuiaFicticia.DVS;

/**
 * Espelha scripts/tests/darf_impostos/test_guia_pdf.py. Cada expectativa roda nos dois layouts de
 * {@link GuiaFicticia}: "pypdf" (ordem do laboratório) e "tabela" (como o PDFBox ordena a capa por posição).
 */
class GuiaPdfTest {
    static final LocalDate HOJE = LocalDate.of(2026, 10, 14);

    @TempDir
    Path tmp;

    private Path pdf(String layout, Map<String, Object> sobrescritas) throws IOException {
        Map<String, Object> d = new HashMap<>(sobrescritas);
        d.put("layout", layout);
        return GuiaFicticia.gravar(tmp.resolve("guia.pdf"), d);
    }

    private static Map<String, Object> com(Object... chaveValor) {
        Map<String, Object> m = new HashMap<>();  // aceita valor null (Map.of não aceita)
        for (int i = 0; i < chaveValor.length; i += 2) m.put((String) chaveValor[i], chaveValor[i + 1]);
        return m;
    }

    /**
     * Teste real (cartão 4): o PDF da DCTFWeb lido pelo PDFBox parou com "não achei o Número do Documento".
     * A capa é uma tabela: o PDFBox entrega a linha de rótulos e depois a linha de valores.
     */
    @Test
    void leAGuiaQuandoOPdfboxEntregaACapaComoTabela() throws IOException {
        Guia g = GuiaPdf.ler(pdf("tabela", Map.of()), HOJE);
        assertEquals(DOC_N, g.docN());
        assertEquals(LocalDate.of(2026, 10, 20), g.vencimento());
        assertEquals(302010L, g.totalCentavos());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void leAGuiaDoExemplo(String layout) throws IOException {
        Guia g = GuiaPdf.ler(pdf(layout, Map.of()), HOJE);
        assertEquals(DOC_N, g.docN());
        assertEquals("50000000000001", g.recibo());
        assertEquals("09/2026", g.periodoApuracao());
        assertEquals(LocalDate.of(2026, 10, 20), g.vencimento());
        assertEquals(LocalDate.of(2026, 10, 13), g.emissao());
        assertEquals(302010L, g.totalCentavos());
        assertEquals(List.of(new CodigoDarf("6147", 100010), new CodigoDarf("6190", 200020),
                new CodigoDarf("6228", 330), new CodigoDarf("6230", 440), new CodigoDarf("6243", 550),
                new CodigoDarf("8739", 660)), g.codigos());
        List<String> esperado = new ArrayList<>();
        for (int i = 0; i < 4; i++) esperado.add(BLOCOS.get(i) + DVS.get(i));
        assertEquals(esperado, g.barras());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void leOCnpjDaGuia(String layout) throws IOException {
        assertEquals("11222333000181", GuiaPdf.ler(pdf(layout, Map.of()), HOJE).cnpj());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void recusaPdfSemCnpj(String layout) throws IOException {
        Path arquivo = pdf(layout, com("cnpj", null, "cnpj_rodape", ""));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("não achei o CNPJ"), e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void recusaPdfComDoisCnpjDiferentes(String layout) throws IOException {
        Path arquivo = pdf(layout, Map.of("cnpj_rodape", "44.555.666/0001-99"));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("mais de um CNPJ"), e.getMessage());
    }

    @Test
    void leOCnpjDaGuiaSanitizadaDeDocsGuiasPdf() {
        Path exemplo = Path.of("docs/guias-pdf/guia-exemplo-sanitizada.pdf");
        assertEquals("11222333000181", GuiaPdf.ler(exemplo, HOJE).cnpj());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void camposBarrasTem8CamposEDvDepoisDeCadaBloco(String layout) throws IOException {
        List<String> campos = GuiaPdf.camposBarras(GuiaPdf.ler(pdf(layout, Map.of()), HOJE));
        assertEquals(8, campos.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(BLOCOS.get(i), campos.get(2 * i));
            assertEquals(DVS.get(i), campos.get(2 * i + 1));
        }
    }

    private static final List<String> BLOCOS_DOC_ERRADO = List.of(BLOCOS.get(0), BLOCOS.get(1),
            BLOCOS.get(2).substring(0, 10) + "9", BLOCOS.get(3));
    private static final List<String> BLOCOS_VALOR_ERRADO = List.of("85800000171", BLOCOS.get(1), BLOCOS.get(2),
            BLOCOS.get(3));
    private static final List<String> BLOCOS_VENC_ERRADO = List.of(BLOCOS.get(0),
            BLOCOS.get(1).substring(0, 4) + BLOCOS.get(1).substring(4).replace("26", "27"), BLOCOS.get(2),
            BLOCOS.get(3));

    record Falha(Map<String, Object> sobrescritas, LocalDate hoje, String texto) {}

    static Stream<Falha> falhas() {
        return Stream.of(
                new Falha(Map.of("total", "3.020,11"), HOJE, "soma dos códigos"),
                new Falha(Map.of("blocos", BLOCOS_DOC_ERRADO), HOJE, "DOC N do código de barras"),
                new Falha(Map.of("blocos", BLOCOS_VALOR_ERRADO), HOJE, "valor do código de barras"),
                new Falha(Map.of("vencimento", "21/10/2026"), HOJE, "vencimento"),
                new Falha(Map.of("pagar_ate", "21/10/2026"), HOJE, "vencimento"),
                new Falha(Map.of("blocos", BLOCOS_VENC_ERRADO), HOJE, "vencimento do código de barras"),
                new Falha(Map.of(), LocalDate.of(2026, 10, 21), "vencimento passado"),
                new Falha(Map.of("paginas", 2), HOJE, "2 páginas"),
                new Falha(Map.of("texto", false), HOJE, "sem texto"),
                new Falha(Map.of("codigos", List.of(new GuiaFicticia.Cod("6147", "X", null),
                        new GuiaFicticia.Cod("6190", "Y", "7.500,78"))), HOJE, "sem valor"),
                new Falha(Map.of("codigos", List.of(new GuiaFicticia.Cod("6147", "X", "1.000,10"),
                        new GuiaFicticia.Cod("6147", "Y", "2.020,00"))), HOJE, "repetido"),
                new Falha(Map.of("numero_documento", "07.99.12345.000001-2"), HOJE, "16 dígitos"),
                new Falha(Map.of("numero_documento", "SEM NUMERO"), HOJE, "não achei o Número do Documento"),
                new Falha(Map.of("numero_rodape", "07.99.12345.0000009-9"), HOJE,
                        "mais de um Número do Documento diferente"),
                // pypdf: o rótulo da capa e o "Pagar até:" do rodapé divergem; tabela: só o rodapé, que diverge
                // do vencimento da capa. Nos dois casos a guia é recusada.
                new Falha(Map.of("pagar_ate_rodape", "21/10/2026"), HOJE, "Pagar"),
                new Falha(Map.of("valor_rodape", "3.020,11"), HOJE, "Valor Total"));
    }

    static Stream<Arguments> falhasNosDoisLayouts() {
        return falhas().flatMap(f -> Stream.of(Arguments.of("pypdf", f), Arguments.of("tabela", f)));
    }

    @ParameterizedTest
    @MethodSource("falhasNosDoisLayouts")
    void falhasParamComOCampo(String layout, Falha f) throws IOException {
        Path arquivo = pdf(layout, f.sobrescritas());
        GuiaException erro = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, f.hoje()));
        assertTrue(erro.getMessage().contains(f.texto()), erro.getMessage());
    }

    @Test
    void leAGuiaDeExemploSanitizadaDoRepositorio() {
        Path p = Path.of("docs/guias-pdf/guia-exemplo-sanitizada.pdf");
        if (!Files.exists(p)) p = Path.of("docs/guias-pdf/guia-exemplo-sanitizada.pdf");
        Guia g = GuiaPdf.ler(p, HOJE);
        assertEquals(DOC_N, g.docN());
        assertEquals(302010L, g.totalCentavos());
        assertEquals(6, g.codigos().size());
    }

    /**
     * PDFBox e pypdf extraem o texto em ordens diferentes. Com as linhas gravadas no fluxo do PDF de baixo para
     * cima, a leitura (que ordena por posição) continua achando todos os campos.
     */
    @ParameterizedTest
    @ValueSource(strings = {"pypdf", "tabela"})
    void ordemDeExtracaoDoPdfboxNaoQuebraARegex(String layout) throws IOException {
        Path p = GuiaFicticia.gravarEmOrdemInversa(tmp.resolve("inversa.pdf"), Map.of("layout", layout));
        Guia g = GuiaPdf.ler(p, HOJE);
        assertEquals(DOC_N, g.docN());
        assertEquals(302010L, g.totalCentavos());
        assertEquals(6, g.codigos().size());
        assertEquals(LocalDate.of(2026, 10, 20), g.vencimento());
    }

    /** Sem o rótulo seguido da data e sem o "Pagar até:" do rodapé: não há de onde tirar a data. */
    @Test
    void recusaQuandoNaoHaPagarAteNemNaCapaNemNoRodape() throws IOException {
        Path arquivo = pdf("tabela", Map.of("pagar_ate_rodape", ""));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("não achei o 'Pagar este documento até'"), e.getMessage());
    }

    @Test
    void recusaQuandoNaoHaValorTotalNemNaCapaNemNoRodape() throws IOException {
        Path arquivo = pdf("tabela", Map.of("valor_rodape", ""));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("não achei o Valor Total"), e.getMessage());
    }

    /** No layout do pypdf o rótulo da capa e o rodapé existem; quando divergem, a guia é recusada. */
    @Test
    void recusaQuandoOValorTotalDaCapaDivergeDoRodape() throws IOException {
        Path arquivo = pdf("pypdf", Map.of("valor_rodape", "3.020,11"));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("não bate com o 'Valor:' do rodapé"), e.getMessage());
    }

    @Test
    void recusaQuandoOPagarAteDaCapaDivergeDoRodape() throws IOException {
        Path arquivo = pdf("pypdf", Map.of("pagar_ate_rodape", "21/10/2026"));
        GuiaException e = assertThrows(GuiaException.class, () -> GuiaPdf.ler(arquivo, HOJE));
        assertTrue(e.getMessage().contains("não bate com o 'Pagar até:' do rodapé"), e.getMessage());
    }
}
