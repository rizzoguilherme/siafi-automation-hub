package br.tesouraria.siafi.impostos.darf;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import br.tesouraria.siafi.core.texto.Dinheiro;

import java.io.IOException;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Leitura e validação do PDF da guia DARF numerada (PDF de texto, sem OCR). Porte de guia_pdf.py. */
public final class GuiaPdf {
    static final int LIMITE_DOC_N = 17;
    private static final String VALOR = "[\\d.]*\\d,\\d{2}";
    private static final Pattern LINHA_CODIGO = Pattern.compile("^(\\d{4})\\s+(.*)");
    private static final Pattern SO_VALOR = Pattern.compile("(?<![\\d.,])" + VALOR + "(?![\\d.,])");
    /**
     * Número do Documento (07.99.12345.0000001-2) em qualquer lugar do texto: capa e rodapé ("Número:"). A ordem
     * de extração do PDFBox separa o rótulo do valor quando a capa é uma tabela. Os grupos do meio aceitam
     * qualquer tamanho para que um número com dígitos a menos seja recusado pela contagem de dígitos, e não
     * passe despercebido.
     */
    private static final Pattern NUMERO_DOCUMENTO =
            Pattern.compile("(?<![\\d.])\\d{2}\\.\\d{2}\\.\\d+\\.\\d+-\\d(?!\\d)");
    private static final String DATA = "(\\d{2}/\\d{2}/\\d{4})";
    /** "setembro/2026 20/10/2026", com ou sem texto depois na mesma linha (na tabela vem o DOC N em seguida). */
    private static final Pattern VENCIMENTO_CAPA = Pattern.compile("(?<!\\p{L})(?:janeiro|fevereiro|mar[çc]o|abril"
            + "|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)/\\d{4}\\s+" + DATA,
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private GuiaPdf() {}

    private static LocalDate data(String texto) {
        String[] p = texto.split("/");
        try {
            return LocalDate.of(Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0]));
        } catch (DateTimeException e) {
            throw new GuiaException("data inválida no PDF: " + texto, e);
        }
    }

    private static Matcher achar(String padrao, String texto, String campo, int flags) {
        Matcher m = Pattern.compile(padrao, flags).matcher(texto);
        if (!m.find()) throw new GuiaException("não achei " + campo + " no PDF");
        return m;
    }

    private static Matcher achar(String padrao, String texto, String campo) {
        return achar(padrao, texto, campo, 0);
    }

    private static long valor(String texto, String campo) {
        return Dinheiro.tentar(texto)
                .map(v -> v.movePointRight(2).longValueExact())
                .orElseThrow(() -> new GuiaException(campo + " em formato inesperado no PDF"));
    }

    /** Linhas como "6147 PRODUTOS-RETIDO POR ORGAO PUBLICO 9.405,29 9.405,29" (principal e total iguais). */
    private static List<CodigoDarf> lerCodigos(String texto) {
        String secao = achar("Composi[çc][ãa]o do Documento de Arrecada[çc][ãa]o\\s*\\n(.*?)\\n\\s*Totais\\b", texto,
                "a lista de códigos", Pattern.DOTALL).group(1);
        List<CodigoDarf> codigos = new ArrayList<>();
        for (String linha : secao.split("\\R")) {
            Matcher m = LINHA_CODIGO.matcher(linha.strip());
            if (!m.find()) continue;  // "06 DENOMINAÇÃO" (subcódigo) e "PA:09/2026 Vencimento:20/10/2026"
            String codigo = m.group(1);
            List<String> valores = new ArrayList<>();
            Matcher v = SO_VALOR.matcher(m.group(2));
            while (v.find()) valores.add(v.group());
            if (valores.isEmpty()) throw new GuiaException("código " + codigo + " sem valor no PDF");
            if (valores.size() != 2 || !valores.get(0).equals(valores.get(1))) {
                throw new GuiaException("código " + codigo
                        + " com valores inesperados no PDF (multa/juros ou formato diferente)");
            }
            long centavos = valor(valores.get(0), "valor do código " + codigo);
            if (centavos == 0) throw new GuiaException("código " + codigo + " com valor 0,00 no PDF");
            if (codigos.stream().anyMatch(c -> c.codigo().equals(codigo))) {
                throw new GuiaException("código " + codigo + " repetido no PDF");
            }
            codigos.add(new CodigoDarf(codigo, centavos));
        }
        if (codigos.isEmpty()) throw new GuiaException("não achei nenhum código de receita no PDF");
        return codigos;
    }

    /** Todos os CNPJ mascarados do texto (a guia o repete); exige exatamente um valor distinto. */
    private static String lerCnpj(String texto) {
        java.util.Set<String> distintos = new java.util.LinkedHashSet<>();
        Matcher m = Pattern.compile("\\d{2}\\.\\d{3}\\.\\d{3}/\\d{4}-\\d{2}").matcher(texto);
        while (m.find()) distintos.add(m.group().replaceAll("\\D", ""));
        if (distintos.isEmpty()) throw new GuiaException("não achei o CNPJ no PDF");
        if (distintos.size() > 1) throw new GuiaException("o PDF traz mais de um CNPJ diferente");
        return distintos.iterator().next();
    }

    /** Todos os Números do Documento do texto; exige exatamente um valor distinto. */
    private static String lerDocN(String texto) {
        java.util.Set<String> distintos = new java.util.LinkedHashSet<>();
        Matcher m = NUMERO_DOCUMENTO.matcher(texto);
        while (m.find()) distintos.add(m.group().replaceAll("\\D", ""));
        if (distintos.isEmpty()) throw new GuiaException("não achei o Número do Documento no PDF");
        if (distintos.size() > 1) throw new GuiaException("o PDF traz mais de um Número do Documento diferente");
        return distintos.iterator().next();
    }

    /** Valor do rótulo da capa (se vier logo depois dele) seguido de todos os do rodapé, na ordem do texto. */
    private static List<String> capaERodape(String texto, String capa, String rodape) {
        List<String> achados = new ArrayList<>();
        Matcher c = Pattern.compile(capa).matcher(texto);
        if (c.find()) achados.add(c.group(1));
        Matcher r = Pattern.compile(rodape).matcher(texto);
        while (r.find()) achados.add(r.group(1));
        return achados;
    }

    /** Texto do PDF como a leitura da guia o vê (também usado por {@link DiagnosticoGuia}). */
    static String extrairTexto(Path caminho) {
        return extrairTexto(caminho, true);
    }

    /** {@code ordenar} falso = ordem em que o texto está gravado no arquivo (a que o pypdf do laboratório usa). */
    static String extrairTexto(Path caminho, boolean ordenar) {
        try (PDDocument doc = Loader.loadPDF(caminho.toFile())) {
            if (doc.getNumberOfPages() != 1) {
                throw new GuiaException("o PDF tem " + doc.getNumberOfPages()
                        + " páginas; esperado 1 (uma guia por execução)");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(ordenar);  // PDFBox e pypdf extraem em ordens diferentes
            stripper.setLineSeparator("\n");
            String texto = stripper.getText(doc);
            if (texto == null || texto.isBlank()) {
                throw new GuiaException("PDF sem texto (escaneado?); baixe a guia de novo da DCTFWeb");
            }
            return texto;
        } catch (IOException e) {
            throw new GuiaException("não consegui abrir o PDF da guia", e);
        }
    }

    public static Guia ler(Path caminho, LocalDate hoje) {
        String texto = extrairTexto(caminho);

        String cnpj = lerCnpj(texto);
        String docN = lerDocN(texto);
        if (docN.length() != LIMITE_DOC_N) {
            throw new GuiaException("DOC N com " + docN.length() + " dígitos; esperado " + LIMITE_DOC_N);
        }
        Matcher mRecibo = Pattern.compile("Recibo Declara[çc][ãa]o:\\s*(\\d+)").matcher(texto);
        if (!mRecibo.find()) {
            throw new GuiaException("não achei o Nº do recibo da declaração no PDF; confira se é a guia de pagamento "
                    + "da declaração transmitida na DCTFWeb (a que traz o recibo em Observações)");
        }
        String recibo = mRecibo.group(1);
        String pa = achar("PA:\\s*(\\d{2}/\\d{4})", texto, "o período de apuração (PA)").group(1);
        Matcher capa = VENCIMENTO_CAPA.matcher(texto);
        if (!capa.find()) throw new GuiaException("não achei o vencimento da capa no PDF");
        LocalDate vencCapa = data(capa.group(1));
        List<String> datasPagar = capaERodape(texto, "Pagar este documento at[ée]\\s+" + DATA,
                "Pagar at[ée]:\\s*" + DATA);
        if (datasPagar.isEmpty()) throw new GuiaException("não achei o 'Pagar este documento até' no PDF");
        LocalDate pagarAte = data(datasPagar.get(0));
        for (String d : datasPagar) {
            if (!data(d).equals(pagarAte)) {
                throw new GuiaException("o 'Pagar este documento até' da capa não bate com o 'Pagar até:' do rodapé");
            }
        }
        LocalDate emissao = data(achar("(\\d{2}/\\d{2}/\\d{4})\\s+\\d{2}:\\d{2}:\\d{2}", texto,
                "a data de emissão (rodapé)").group(1));
        List<String> valores = capaERodape(texto, "Valor Total do Documento\\s+(" + VALOR + ")",
                "(?<!\\p{L})Valor:\\s*(" + VALOR + ")");
        if (valores.isEmpty()) throw new GuiaException("não achei o Valor Total no PDF");
        long total = valor(valores.get(0), "Valor Total");
        for (String v : valores) {
            if (valor(v, "Valor Total") != total) {
                throw new GuiaException("o Valor Total da capa não bate com o 'Valor:' do rodapé");
            }
        }
        List<CodigoDarf> codigos = lerCodigos(texto);
        Matcher linhaBarras = Pattern.compile("(?<!\\d)(?:\\d{11}\\s\\d\\s+){3}\\d{11}\\s\\d(?!\\d)").matcher(texto);
        if (!linhaBarras.find()) {
            throw new GuiaException("não achei os 4 blocos do código de barras (11 dígitos + dígito verificador) no PDF");
        }
        List<String> barras = new ArrayList<>();
        Matcher bloco = Pattern.compile("(\\d{11})\\s(\\d)").matcher(linhaBarras.group());
        while (bloco.find()) barras.add(bloco.group(1) + bloco.group(2));
        Matcher venc = Pattern.compile("Vencimento:\\s*(\\d{2}/\\d{2}/\\d{4})").matcher(texto);
        while (venc.find()) {
            if (!data(venc.group(1)).equals(vencCapa)) {
                throw new GuiaException("o vencimento de um código da composição não bate com o vencimento da capa");
            }
        }

        if (codigos.stream().mapToLong(CodigoDarf::valorCentavos).sum() != total) {
            throw new GuiaException("a soma dos códigos não bate com o Valor Total do PDF");
        }
        String livre = barras.get(2).substring(0, 11) + barras.get(3).substring(0, 11);  // blocos 3 e 4
        if (!livre.contains(docN)) {
            throw new GuiaException("o DOC N do código de barras não bate com o DOC N da capa");
        }
        StringBuilder sb = new StringBuilder();
        for (String b : barras) sb.append(b, 0, 11);
        String codigo44 = sb.toString();
        if (Long.parseLong(codigo44.substring(4, 15)) != total) {
            throw new GuiaException("o valor do código de barras não bate com o Valor Total");
        }
        if (!vencCapa.equals(pagarAte)) {
            throw new GuiaException("o vencimento da capa não bate com o 'Pagar este documento até'");
        }
        // No campo livre: AA + dia juliano do vencimento (20/10/2026 = 26293), antes do DOC N.
        String juliano = vencCapa.format(DateTimeFormatter.ofPattern("yyDDD", Locale.ROOT));
        if (!codigo44.substring(15).contains(juliano)) {
            throw new GuiaException("o vencimento do código de barras não bate com o vencimento da capa");
        }
        if (vencCapa.isBefore(hoje)) {
            throw new GuiaException("vencimento passado (" + vencCapa.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + "); a guia precisa ser emitida de novo");
        }
        return new Guia(docN, recibo, pa, vencCapa, emissao, total, codigos, barras, cnpj);
    }

    /** 8 campos da Entrada Manual: de cada bloco de 12 dígitos, os 11 primeiros e depois o dígito verificador. */
    public static List<String> camposBarras(Guia guia) {
        List<String> campos = new ArrayList<>();
        for (String bloco : guia.barras()) {
            campos.add(bloco.substring(0, 11));
            campos.add(bloco.substring(11));
        }
        return campos;
    }
}
