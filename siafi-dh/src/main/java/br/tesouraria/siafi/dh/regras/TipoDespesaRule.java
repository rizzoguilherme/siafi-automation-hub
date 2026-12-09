package br.tesouraria.siafi.dh.regras;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TipoDespesaRule {
    private static final Pattern NATUREZA = Pattern.compile("(?<!\\d)(\\d)\\.?(\\d)\\.?(\\d{2})\\.?(\\d{2})(?!\\d)");
    private static final Map<String, TipoDespesa> POR_ELEMENTO = carregar();

    private TipoDespesaRule() {}

    /** O elemento eh o final (dois ultimos digitos) da natureza de seis digitos; texto fora desse formato nao tem elemento. */
    public static Optional<String> elementoDaNatureza(String natureza) {
        if (natureza == null) {
            return Optional.empty();
        }
        Matcher m = NATUREZA.matcher(natureza);
        return m.find() ? Optional.of(m.group(4)) : Optional.empty();
    }

    public static Optional<TipoDespesa> porElemento(String elemento) {
        return Optional.ofNullable(elemento == null ? null : POR_ELEMENTO.get(elemento.strip()));
    }

    public static Optional<TipoDespesa> daNatureza(String natureza) {
        return elementoDaNatureza(natureza).flatMap(TipoDespesaRule::porElemento);
    }

    private static Map<String, TipoDespesa> carregar() {
        Properties propriedades = new Properties();
        try (InputStream in = TipoDespesaRule.class.getResourceAsStream("/br/tesouraria/siafi/tipos-despesa.properties")) {
            if (in == null) {
                throw new IllegalStateException("tipos-despesa.properties nao encontrado");
            }
            propriedades.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, TipoDespesa> mapa = new HashMap<>();
        for (String elemento : propriedades.stringPropertyNames()) {
            mapa.put(elemento.strip(), TipoDespesa.valueOf(propriedades.getProperty(elemento).strip()));
        }
        return Map.copyOf(mapa);
    }
}
