package br.tesouraria.siafi.dh.deducao;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Observação do Pré-Doc da Dedução (DARF), no formato:
 * {@code DARF NF 4730 4731: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40}.
 */
public final class ObservacaoDeducao {
    /** Limite do campo Observação do Pré-Doc da Dedução (textAreaMaxLength da tela; os Dados Básicos aceitam 468). */
    public static final int LIMITE = 234;

    private ObservacaoDeducao() {}

    public static String montar(List<String> numerosDasNfs, TributosDeducao tributos) {
        if (numerosDasNfs == null || numerosDasNfs.isEmpty()) {
            throw new IllegalArgumentException("Falta a NF para a Observação da DARF.");
        }
        if (tributos == null) {
            throw new IllegalArgumentException("Faltam os tributos para a Observação da DARF.");
        }
        String numeros = String.join(" ", numerosDasNfs);
        String trechos = tributos.tributos().stream()
                .map(t -> t.nome() + " (" + aliquota(t.aliquota()) + "/100) R$ " + dinheiro(t.valor()))
                .collect(Collectors.joining(" - "));
        String texto = "DARF NF " + numeros + ": " + trechos;
        if (texto.length() > LIMITE) {
            throw new IllegalArgumentException(
                    "A Observação da DARF tem " + texto.length() + " caracteres; o limite é " + LIMITE + ".");
        }
        return texto;
    }

    private static String aliquota(BigDecimal aliquota) {
        return aliquota.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String dinheiro(BigDecimal valor) {
        DecimalFormat formato = new DecimalFormat("#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));
        return formato.format(valor);
    }
}
