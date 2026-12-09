package br.tesouraria.siafi.impostos.darf;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Guia fictícia com a mesma estrutura de texto do PDF real da DCTFWeb (SENDA 1.8.0, DARF numerada), espelho de
 * scripts/tests/darf_impostos/conftest.py. O código de barras tem a mesma anatomia do real:
 * 858 + DV + valor (11) + órgão (4) + livre (25) = AA + dia juliano do vencimento + DOC N + "026".
 */
final class GuiaFicticia {
    static final String DOC_N = "07991234500000012";
    private static final String LIVRE = "26" + "293" + DOC_N + "026";
    private static final String CODIGO = "858" + "0" + "00000302010" + "0385" + LIVRE;
    static final List<String> BLOCOS = List.of(CODIGO.substring(0, 11), CODIGO.substring(11, 22),
            CODIGO.substring(22, 33), CODIGO.substring(33, 44));
    static final List<String> DVS = List.of("0", "5", "9", "9");
    private static final String[] MESES = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"};

    /** Código de receita: valor nulo = linha sem valor. */
    record Cod(String codigo, String nome, String valor) {}

    private GuiaFicticia() {}

    static Map<String, Object> padrao() {
        Map<String, Object> d = new HashMap<>();
        d.put("cnpj", "11.222.333/0001-81");
        d.put("cnpj_rodape", null);  // null = o mesmo cnpj; "" = sem CNPJ no rodapé
        d.put("razao", "BATALHAO EXEMPLO DE TESTE");
        d.put("numero_documento", "07.99.12345.0000001-2");
        d.put("recibo", "50000000000001");  // null = guia sem o Nº do recibo no texto
        d.put("pa", "09/2026");
        d.put("vencimento", "20/10/2026");
        d.put("pagar_ate", "20/10/2026");
        d.put("emissao", "13/10/2026 18:58:18");
        d.put("total", "3.020,10");
        d.put("codigos", List.of(
                new Cod("6147", "PRODUTOS-RETIDO POR ORGAO PUBLICO", "1.000,10"),
                new Cod("6190", "SERVICOS-RETIDO POR ORGAO PUBLICO", "2.000,20"),
                new Cod("6228", "CSLL - RET FONTE PAGTO ORGAO PUBLICO PJ", "3,30"),
                new Cod("6230", "PIS - RET FONTE PAGTO ORGAO PUBLICO A PJ", "4,40"),
                new Cod("6243", "COFINS - RET FONTE PAGTO ORGAO PUBLICO PJ", "5,50"),
                new Cod("8739", "GASOL/DIESEL/GLP E ALCOOL NO VAREJO-R ORG PUB", "6,60")));
        d.put("blocos", BLOCOS);
        d.put("dvs", DVS);
        d.put("paginas", 1);
        d.put("texto", true);
        // "pypdf": linhas na ordem do pypdf do laboratório (rótulo seguido do valor).
        // "tabela": como o PDFBox ordena uma tabela por posição (linha de rótulos, depois linha de valores).
        d.put("layout", "pypdf");
        // Rodapé: null = o mesmo valor da capa; "" = sem a linha no rodapé.
        d.put("numero_rodape", null);
        d.put("pagar_ate_rodape", null);
        d.put("valor_rodape", null);
        return d;
    }

    private static String rodape(Map<String, Object> d, String chave, String capa) {
        Object v = d.get(chave);
        return v == null ? (String) d.get(capa) : (String) v;
    }

    static List<String> linhas(Map<String, Object> d) {
        return "tabela".equals(d.get("layout")) ? linhasTabela(d) : linhasPypdf(d);
    }

    @SuppressWarnings("unchecked")
    private static List<String> linhasPypdf(Map<String, Object> d) {
        String pa = (String) d.get("pa");
        String mes = MESES[Integer.parseInt(pa.substring(0, 2)) - 1];
        List<String> blocos = (List<String>) d.get("blocos");
        List<String> dvs = (List<String>) d.get("dvs");
        List<String> l = new ArrayList<>(List.of(
                "Documento de Arrecadação",
                "de Receitas Federais",
                " ",
                (d.get("cnpj") == null ? "" : d.get("cnpj") + " ") + d.get("razao"),
                "Período de Apuração Data de Vencimento Número do Documento",
                d.get("numero_documento") + " Pagar este documento até",
                d.get("pagar_ate") + "Observações",
                (d.get("recibo") == null ? "" : "Nº Recibo Declaração: " + d.get("recibo") + " ")
                        + "Valor Total do Documento",
                (String) d.get("total"),
                "CNPJ Razão Social",
                mes + "/" + pa.substring(3) + " " + d.get("vencimento"),
                "Código PrincipalDenominação TotalMulta Juros",
                "Composição do Documento de Arrecadação"));
        composicaoERodape(d, l);
        return l;
    }

    /**
     * Capa como uma tabela lida por posição: a linha de rótulos e, abaixo, a linha de valores
     * ("setembro/2026 20/10/2026 &lt;DOC N&gt; 20/10/2026"); o Valor Total fica longe do rótulo.
     */
    private static List<String> linhasTabela(Map<String, Object> d) {
        String pa = (String) d.get("pa");
        String mes = MESES[Integer.parseInt(pa.substring(0, 2)) - 1];
        List<String> l = new ArrayList<>(List.of(
                "Documento de Arrecadação de Receitas Federais",
                "CNPJ Razão Social",
                (d.get("cnpj") == null ? "" : d.get("cnpj") + " ") + d.get("razao"),
                "Período de Apuração Data de Vencimento Número do Documento Pagar este documento até",
                mes + "/" + pa.substring(3) + " " + d.get("vencimento") + " " + d.get("numero_documento") + " "
                        + d.get("pagar_ate"),
                "Observações Valor Total do Documento",
                (d.get("recibo") == null ? "" : "Nº Recibo Declaração: " + d.get("recibo") + " ") + d.get("total"),
                "Composição do Documento de Arrecadação",
                "Código Denominação Principal Multa Juros Total"));
        composicaoERodape(d, l);
        return l;
    }

    @SuppressWarnings("unchecked")
    private static void composicaoERodape(Map<String, Object> d, List<String> l) {
        String pa = (String) d.get("pa");
        List<String> blocos = (List<String>) d.get("blocos");
        List<String> dvs = (List<String>) d.get("dvs");
        for (Cod c : (List<Cod>) d.get("codigos")) {
            l.add(c.valor() != null ? c.codigo() + " " + c.nome() + " " + c.valor() + " " + c.valor()
                    : c.codigo() + " " + c.nome());
            l.add("06 " + c.nome());
            l.add("PA:" + pa + " Vencimento:" + d.get("vencimento"));
        }
        StringBuilder todos = new StringBuilder();
        for (int i = 0; i < 4; i++) todos.append(i > 0 ? " " : "").append(blocos.get(i)).append(' ').append(dvs.get(i));
        l.add("Totais " + d.get("total") + " " + d.get("total"));
        l.add("SENDA (Versão:1.8.0) " + d.get("emissao") + "1 1Página: /");
        l.add(todos + " AUTENTICAÇÃO MECÂNICA");
        l.add("Documento de Arrecadação de Receitas Federais");
        l.add(blocos.get(0) + " " + dvs.get(0) + " " + blocos.get(1) + " " + dvs.get(1) + " " + blocos.get(2) + " "
                + dvs.get(2));
        l.add(" ");
        Object rodape = d.get("cnpj_rodape") == null ? d.get("cnpj") : d.get("cnpj_rodape");
        l.add(rodape == null ? " " : (String) rodape);
        String numero = rodape(d, "numero_rodape", "numero_documento");
        String pagar = rodape(d, "pagar_ate_rodape", "pagar_ate");
        String valor = rodape(d, "valor_rodape", "total");
        if (!numero.isEmpty()) l.add("Número: " + numero);
        if (!pagar.isEmpty()) l.add("Pagar até: " + pagar);
        if (!valor.isEmpty()) l.add("Valor: " + valor);
        l.add(blocos.get(3) + " " + dvs.get(3) + " CNPJ:");
        l.add("Pague com o PIX");
    }

    static Path gravar(Path caminho, Map<String, Object> sobrescritas) throws IOException {
        return gravar(caminho, sobrescritas, false);
    }

    /** Linhas gravadas no fluxo do PDF de baixo para cima; a posição na página é a mesma. */
    static Path gravarEmOrdemInversa(Path caminho, Map<String, Object> sobrescritas) throws IOException {
        return gravar(caminho, sobrescritas, true);
    }

    private static Path gravar(Path caminho, Map<String, Object> sobrescritas, boolean inverter) throws IOException {
        Map<String, Object> d = padrao();
        d.putAll(sobrescritas);
        try (PDDocument doc = new PDDocument()) {
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (int p = 0; p < (int) d.get("paginas"); p++) {
                PDPage pagina = new PDPage(PDRectangle.A4);
                doc.addPage(pagina);
                try (PDPageContentStream cs = new PDPageContentStream(doc, pagina)) {
                    if ((boolean) d.get("texto")) {
                        List<String> todas = linhas(d);
                        for (int k = 0; k < todas.size(); k++) {
                            int i = inverter ? todas.size() - 1 - k : k;
                            cs.beginText();
                            cs.setFont(fonte, 9);
                            cs.newLineAtOffset(30, 800 - 14f * i);
                            cs.showText(todas.get(i));
                            cs.endText();
                        }
                    } else {
                        cs.addRect(40, 700, 200, 50);  // só desenho, sem texto (PDF escaneado)
                        cs.stroke();
                    }
                }
            }
            doc.save(caminho.toFile());
        }
        return caminho;
    }
}
