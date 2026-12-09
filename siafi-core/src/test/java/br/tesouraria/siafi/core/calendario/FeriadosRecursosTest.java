package br.tesouraria.siafi.core.calendario;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeriadosRecursosTest {
    @TempDir
    Path pasta;

    @Test
    void padraoCopiaOs2026E2027() {
        Feriados.padrao(pasta);
        assertTrue(Files.exists(pasta.resolve("2026.txt")));
        assertTrue(Files.exists(pasta.resolve("2027.txt")));
    }

    @Test
    void arquivoEditadoPeloUsuarioNaoESobrescrito() throws IOException {
        Files.writeString(pasta.resolve("2026.txt"), "# meu arquivo\n");
        Feriados.padrao(pasta);
        assertEquals("# meu arquivo\n", Files.readString(pasta.resolve("2026.txt")));
    }
}
