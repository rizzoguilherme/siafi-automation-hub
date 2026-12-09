package br.tesouraria.siafi.impostos.darf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagnosticoGuiaTest {
    static final LocalDate HOJE = LocalDate.of(2026, 10, 14);
    static final String CABECALHO = "Texto extraído (dígitos trocados por 9):";

    @TempDir
    Path tmp;

    /** Parte do relatório entre o cabeçalho e a linha do motivo (ou o fim). */
    private static String textoExtraido(String relatorio) {
        int ini = relatorio.indexOf(CABECALHO) + CABECALHO.length();
        int fim = relatorio.indexOf("Motivo da recusa:");
        return relatorio.substring(ini, fim < 0 ? relatorio.length() : fim);
    }

    @Test
    void mostraOTextoComTodosOsDigitosTrocadosPor9() throws IOException {
        Path pdf = GuiaFicticia.gravar(tmp.resolve("guia-11222333000181.pdf"), Map.of("layout", "tabela"));
        String r = DiagnosticoGuia.relatorio(pdf, HOJE);
        assertTrue(r.startsWith(CABECALHO + "\n"), r);
        String texto = textoExtraido(r);
        assertTrue(texto.contains("Número do Documento"), texto);
        assertTrue(texto.contains("99.99.99999.9999999-9"), texto);  // a forma do DOC N continua visível
        assertTrue(texto.lines().count() > 10, "mantém as quebras de linha");
        assertFalse(texto.matches("(?s).*[0-8].*"), texto);
        assertFalse(r.contains("Motivo da recusa"), r);
    }

    @Test
    void mostraOMotivoDaRecusaDeUmaGuiaQuebrada() throws IOException {
        Path pdf = GuiaFicticia.gravar(tmp.resolve("guia.pdf"), Map.of("total", "3.020,11"));
        String r = DiagnosticoGuia.relatorio(pdf, HOJE);
        assertFalse(textoExtraido(r).matches("(?s).*[0-8].*"), r);
        assertTrue(r.contains("\nMotivo da recusa: a soma dos códigos não bate com o Valor Total do PDF"), r);
    }

    @Test
    void pdfSemTextoMostraSoOMotivo() throws IOException {
        Path pdf = GuiaFicticia.gravar(tmp.resolve("guia.pdf"), Map.of("texto", false));
        String r = DiagnosticoGuia.relatorio(pdf, HOJE);
        assertTrue(r.startsWith(CABECALHO + "\n"), r);
        assertTrue(r.contains("Motivo da recusa: PDF sem texto"), r);
    }

    @Test
    void mainImprimeORelatorioSemONomeNemOCaminhoDoArquivo() throws IOException {
        Path pdf = GuiaFicticia.gravar(tmp.resolve("guia-11222333000181.pdf"), Map.of());
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        PrintStream antes = System.out;
        System.setOut(new PrintStream(saida, true, StandardCharsets.UTF_8));
        try {
            DiagnosticoGuia.main(new String[] {pdf.toString()});
        } finally {
            System.setOut(antes);
        }
        String impresso = saida.toString(StandardCharsets.UTF_8);
        assertTrue(impresso.startsWith(CABECALHO), impresso);
        assertFalse(impresso.contains("guia-"), impresso);
        assertFalse(impresso.contains(tmp.toString()), impresso);
        assertFalse(impresso.contains("11222333000181"), impresso);
    }

    @Test
    void semArgumentoExplicaOUso() {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        PrintStream antes = System.out;
        System.setOut(new PrintStream(saida, true, StandardCharsets.UTF_8));
        try {
            DiagnosticoGuia.main(new String[0]);
        } finally {
            System.setOut(antes);
        }
        assertEquals("Uso: informe o caminho do PDF da guia.", saida.toString(StandardCharsets.UTF_8).strip());
    }

    /** O exec:java do Maven separa -Dexec.args nos espaços: um caminho como "C:\\Users\\Nome Sobrenome\\x.pdf" chega em pedaços. */
    @Test
    void caminhoComEspacoChegaEmPedacosEAindaFunciona() throws IOException {
        Path pasta = java.nio.file.Files.createDirectories(tmp.resolve("Nome Sobrenome"));
        Path pdf = GuiaFicticia.gravar(pasta.resolve("minha guia.pdf"), Map.of());
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        PrintStream antes = System.out;
        System.setOut(new PrintStream(saida, true, StandardCharsets.UTF_8));
        try {
            DiagnosticoGuia.executar(pdf.toString().split(" "), HOJE);
        } finally {
            System.setOut(antes);
        }
        String impresso = saida.toString(StandardCharsets.UTF_8);
        assertTrue(impresso.contains("A guia passou na conferência."), impresso);
    }

    @Test
    void arquivoInexistenteDizQueNaoAchouOArquivo() {
        String r = DiagnosticoGuia.relatorio(tmp.resolve("nao existe.pdf"), HOJE);
        assertTrue(r.contains("Motivo da recusa: não achei o arquivo"), r);
        assertFalse(r.contains("nao existe"), r);
    }

    /** Guia real de 15/10/2026: o PDFBox não trouxe o Nº do recibo; o diagnóstico mostra também a ordem do arquivo. */
    @Test
    void semReciboNoTextoMostraTambemOTextoNaOrdemDoArquivo() throws IOException {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("recibo", null);
        Path pdf = GuiaFicticia.gravar(tmp.resolve("sem-recibo.pdf"), m);
        String r = DiagnosticoGuia.relatorio(pdf, HOJE);
        assertTrue(r.contains("Sem 'Recibo' no texto ordenado"), r);
        assertTrue(r.contains("Texto na ordem do arquivo"), r);
        assertTrue(r.contains("Motivo da recusa: não achei o Nº do recibo"), r);
        assertFalse(r.chars().anyMatch(c -> c >= '0' && c <= '8'), r);
    }
}
