package br.tesouraria.siafi.core.texto;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Pattern;

public final class Dinheiro {
    private static final Pattern FORMATO = Pattern.compile("^-?(\\d{1,3}(\\.\\d{3})+|\\d+),\\d{2}$");

    private Dinheiro() {}

    /** Lê "3.075,40" como 3075.40. Vazio se o texto não estiver nesse formato (ponto de milhar opcional, duas casas). */
    public static Optional<BigDecimal> tentar(String texto) {
        if (texto == null) {
            return Optional.empty();
        }
        String limpo = texto.strip();
        if (!FORMATO.matcher(limpo).matches()) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(limpo.replace(".", "").replace(',', '.')));
    }
}
