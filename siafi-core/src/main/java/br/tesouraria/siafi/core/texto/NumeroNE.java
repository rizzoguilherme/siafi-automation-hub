package br.tesouraria.siafi.core.texto;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record NumeroNE(int ano, int numero) {
    private static final Pattern FORMATO = Pattern.compile("^(?:(\\d{4})NE|NE)?(\\d{1,6})$");

    /** Aceita "333", "NE333" e "2026NE000333". Sem ano no texto, usa anoPadrao. */
    public static Optional<NumeroNE> interpretar(String texto, int anoPadrao) {
        if (texto == null) {
            return Optional.empty();
        }
        Matcher m = FORMATO.matcher(texto.replaceAll("\\s+", "").toUpperCase(Locale.ROOT));
        if (!m.matches()) {
            return Optional.empty();
        }
        int numero = Integer.parseInt(m.group(2));
        if (numero == 0) {
            return Optional.empty();
        }
        int ano = m.group(1) != null ? Integer.parseInt(m.group(1)) : anoPadrao;
        return Optional.of(new NumeroNE(ano, numero));
    }

    /**
     * De janeiro a março as notas do ano passado ainda são usadas. Se o texto não traz o ano, devolve o aviso com o número
     * que vai valer e como digitar a do ano passado. O ano nunca é trocado sozinho.
     */
    public static Optional<String> avisoDeInicioDeAno(String texto, LocalDate hoje) {
        if (hoje.getMonthValue() > 3 || texto == null || texto.toUpperCase(Locale.ROOT).matches("\\s*(\\d\\s*){4}NE.*")) {
            return Optional.empty();
        }
        return interpretar(texto, hoje.getYear()).map(ne -> "Vai valer a " + ne.formatado() + ". Se a nota é do ano passado, digite "
                + new NumeroNE(ne.ano() - 1, ne.numero()).formatado() + ".");
    }

    public String formatado() {
        return String.format(Locale.ROOT, "%dNE%06d", ano, numero);
    }
}
