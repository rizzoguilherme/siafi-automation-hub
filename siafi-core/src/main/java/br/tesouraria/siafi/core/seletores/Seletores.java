package br.tesouraria.siafi.core.seletores;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public final class Seletores {
    private final Properties propriedades;

    private Seletores(Properties propriedades) {
        this.propriedades = propriedades;
    }

    /** Telas, na ordem em que os arquivos são lidos; uma chave só pode existir em uma delas. */
    private static final String[] TELAS = {"menu", "conne", "condh", "incdh", "gercomp", "documento_habil", "receita", "reinf",
            "incdh_darf", "incdh_deducao", "incdh_predoc_deducao", "incdh_detacustos", "pso", "predoc_darf", "trocaug"};

    public static Seletores padrao() {
        Properties[] partes = new Properties[TELAS.length];
        for (int i = 0; i < TELAS.length; i++) {
            partes[i] = carregar("/br/tesouraria/siafi/seletores/" + TELAS[i] + ".properties");
        }
        return new Seletores(juntar(partes));
    }

    static Properties juntar(Properties... partes) {
        Properties todas = new Properties();
        for (Properties parte : partes) {
            for (String chave : parte.stringPropertyNames()) {
                if (todas.containsKey(chave)) {
                    throw new IllegalStateException("Seletor repetido em duas telas: " + chave);
                }
                todas.setProperty(chave, parte.getProperty(chave));
            }
        }
        return todas;
    }

    private static Properties carregar(String recurso) {
        try (InputStream entrada = Seletores.class.getResourceAsStream(recurso)) {
            if (entrada == null) {
                throw new IllegalStateException("Arquivo de seletores não encontrado: " + recurso);
            }
            Properties propriedades = new Properties();
            propriedades.load(new InputStreamReader(entrada, StandardCharsets.UTF_8));
            return propriedades;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Seletores de(Properties propriedades) {
        return new Seletores(propriedades);
    }

    public String get(String chave) {
        String valor = propriedades.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException("Seletor ausente no arquivo de configuração: " + chave);
        }
        return valor.strip();
    }

    public String get(String chave, int linha) {
        return get(chave).replace("{linha}", String.valueOf(linha));
    }

    public Set<String> chaves() {
        return propriedades.stringPropertyNames().stream().collect(Collectors.toUnmodifiableSet());
    }
}
