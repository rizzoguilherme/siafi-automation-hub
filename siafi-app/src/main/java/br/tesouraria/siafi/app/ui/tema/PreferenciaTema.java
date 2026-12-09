package br.tesouraria.siafi.app.ui.tema;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Lembra o tema escolhido (claro ou escuro) em preferencias.properties, na pasta da ferramenta. Só guarda a escolha
 * de tela: falha ao ler ou gravar nunca atrapalha, a janela abre no tema claro.
 */
public final class PreferenciaTema {
    private static final String CHAVE = "tema";
    private final Path arquivo;

    public PreferenciaTema(Path arquivo) {
        this.arquivo = arquivo;
    }

    public static PreferenciaTema padrao() {
        return new PreferenciaTema(PastaLocal.base().resolve("preferencias.properties"));
    }

    public boolean escuro() {
        return "escuro".equals(ler().getProperty(CHAVE));
    }

    public void gravar(boolean escuro) {
        Properties p = ler();
        p.setProperty(CHAVE, escuro ? "escuro" : "claro");
        try {
            Files.createDirectories(arquivo.getParent());
            try (OutputStream out = Files.newOutputStream(arquivo)) {
                p.store(out, "Siafi Automation Hub: preferencias de tela");
            }
        } catch (IOException | RuntimeException e) {
            // sem gravar, a escolha vale só até fechar a janela
        }
    }

    private Properties ler() {
        Properties p = new Properties();
        if (Files.isRegularFile(arquivo)) {
            try (InputStream in = Files.newInputStream(arquivo)) {
                p.load(in);
            } catch (IOException | RuntimeException e) {
                // arquivo ilegível: tema claro
            }
        }
        return p;
    }
}
