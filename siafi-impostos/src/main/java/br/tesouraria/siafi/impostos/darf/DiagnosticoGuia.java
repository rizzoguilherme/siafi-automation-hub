package br.tesouraria.siafi.impostos.darf;

import java.nio.file.Path;
import java.time.LocalDate;

/**
 * Diagnóstico para o usuário mostrar o que o PDFBox extrai do PDF real da guia sem expor dados: imprime o texto
 * exatamente como {@link GuiaPdf} o lê, com todo dígito trocado por 9 (as quebras de linha ficam), e o motivo da
 * recusa, se houver. Não imprime o nome nem o caminho do arquivo (o nome baixado da DCTFWeb tem o CNPJ).
 * Comando: docs/TESTES-PENDENTES.md, seção A, cartão 4.
 */
public final class DiagnosticoGuia {
    static final String CABECALHO = "Texto extraído (dígitos trocados por 9):";

    private DiagnosticoGuia() {}

    static String mascarar(String texto) {
        return texto.replaceAll("\\d", "9");
    }

    static String relatorio(Path pdf, LocalDate hoje) {
        StringBuilder sb = new StringBuilder(CABECALHO).append('\n');
        if (!java.nio.file.Files.isRegularFile(pdf)) {
            return sb.append("Motivo da recusa: não achei o arquivo (confira o caminho; com espaços no caminho, ")
                    .append("copie o PDF para uma pasta sem espaços, como C:\\dev\\guia.pdf)\n").toString();
        }
        try {
            String texto = GuiaPdf.extrairTexto(pdf);
            sb.append(mascarar(texto));
            if (!texto.endsWith("\n")) sb.append('\n');
            if (!texto.toLowerCase().contains("recibo")) {
                // o Nº do recibo da declaração vai na Observação da NP: se não veio, mostra a ordem do arquivo também
                sb.append("--- Sem 'Recibo' no texto ordenado. Texto na ordem do arquivo (sem ordenar): ---\n");
                String bruto = GuiaPdf.extrairTexto(pdf, false);
                sb.append(mascarar(bruto));
                if (!bruto.endsWith("\n")) sb.append('\n');
                sb.append("--- fim ---\n");
            }
            GuiaPdf.ler(pdf, hoje);
            sb.append("A guia passou na conferência.\n");
        } catch (GuiaException e) {
            sb.append("Motivo da recusa: ").append(e.getMessage()).append('\n');
        } catch (RuntimeException e) {
            // Só o tipo: a mensagem de um erro inesperado pode trazer trecho do PDF.
            sb.append("Motivo da recusa: erro inesperado (").append(e.getClass().getSimpleName()).append(")\n");
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        executar(args, LocalDate.now());
    }

    /** A data entra por parâmetro para o teste não depender do dia em que roda (a guia de teste tem vencimento fixo). */
    static void executar(String[] args, LocalDate hoje) {
        // o exec:java do Maven separa -Dexec.args nos espaços: um caminho com espaços chega em pedaços
        String caminho = String.join(" ", args).strip();
        if (caminho.isBlank()) {
            System.out.println("Uso: informe o caminho do PDF da guia.");
            return;
        }
        System.out.print(relatorio(Path.of(caminho), hoje));
        System.out.flush();
    }
}
