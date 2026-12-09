package br.tesouraria.siafi.core.texto;

import java.text.Normalizer;
import java.util.Locale;

public final class Texto {
    private Texto() {}

    /** Maiúsculas, sem acento, quebras e espaços (inclusive o espaço não separável) colapsados num só, sem espaço nas pontas. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return semAcento.toUpperCase(Locale.ROOT).replaceAll("[\\s\\u00A0\\u2007\\u202F]+", " ").trim();
    }
}
