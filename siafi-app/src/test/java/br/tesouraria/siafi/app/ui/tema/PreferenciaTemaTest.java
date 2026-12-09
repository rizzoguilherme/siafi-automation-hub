package br.tesouraria.siafi.app.ui.tema;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferenciaTemaTest {
    @TempDir
    Path pasta;

    @Test
    void semArquivoAbreNoClaro() {
        assertFalse(new PreferenciaTema(pasta.resolve("preferencias.properties")).escuro());
    }

    @Test
    void lembraOEscuroEVoltaAoClaro() {
        Path arquivo = pasta.resolve("sub").resolve("preferencias.properties");
        new PreferenciaTema(arquivo).gravar(true);
        assertTrue(new PreferenciaTema(arquivo).escuro());
        new PreferenciaTema(arquivo).gravar(false);
        assertFalse(new PreferenciaTema(arquivo).escuro());
    }

    @Test
    void falhaAoGravarNaoAtrapalha() throws Exception {
        Path bloqueio = pasta.resolve("arquivo-no-lugar-da-pasta");
        Files.writeString(bloqueio, "x");
        PreferenciaTema p = new PreferenciaTema(bloqueio.resolve("preferencias.properties"));
        p.gravar(true);
        assertFalse(p.escuro());
    }
}
