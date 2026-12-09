package br.tesouraria.siafi.core.telas;

import java.math.BigDecimal;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/** Pequenos leitores de texto das telas lidas (GERCOMP e Documento Hábil). */
final class TelaReader {
    private static final Pattern VALOR = Pattern.compile("\\d{1,3}(\\.\\d{3})*,\\d{2}|\\d+,\\d{2}");

    private TelaReader() {}

    /** "3.671,65" vira 367165. Vazio se não for um valor em reais (sem sinal, duas casas). Espelha para_centavos. */
    static OptionalLong centavos(String texto) {
        String limpo = texto == null ? "" : texto.strip();
        if (!VALOR.matcher(limpo).matches()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(new BigDecimal(limpo.replace(".", "").replace(',', '.')).movePointRight(2).longValueExact());
    }

    static String soDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    /** Texto de rótulo sem as variações de espaço (inclusive o espaço não separável) das pontas e do meio. */
    static String limpo(String texto) {
        return texto == null ? "" : texto.replaceAll("[\\s\\u00A0\\u2007\\u202F]+", " ").strip();
    }
}
