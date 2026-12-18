package br.tesouraria.siafi.app.ui;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Versão em execução do aplicativo, preenchida pelo Maven em {@code versao.properties}. */
final class VersaoApp {
    private static final String ARQUIVO = "/br/tesouraria/siafi/app/versao.properties";

    private VersaoApp() {}

    static String atual() {
        try (InputStream in = VersaoApp.class.getResourceAsStream(ARQUIVO)) {
            if (in != null) {
                Properties props = new Properties();
                props.load(in);
                String versao = props.getProperty("versao", "").trim();
                if (!versao.isEmpty() && !versao.contains("${")) {
                    return versao;
                }
            }
        } catch (IOException ignored) {
            // Cai para o manifesto do pacote ou "dev".
        }
        String impl = VersaoApp.class.getPackage().getImplementationVersion();
        return impl != null && !impl.isBlank() ? impl.trim() : "dev";
    }
}
