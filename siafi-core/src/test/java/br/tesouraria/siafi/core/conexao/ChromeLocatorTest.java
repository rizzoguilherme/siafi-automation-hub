package br.tesouraria.siafi.core.conexao;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChromeLocatorTest {
    @TempDir Path dir;

    @Test
    void devolveOPrimeiroCandidatoQueExiste() throws IOException {
        Path ausente = dir.resolve("a/chrome.exe");
        Path presente = dir.resolve("b/chrome.exe");
        Files.createDirectories(presente.getParent());
        Files.writeString(presente, "x");
        assertEquals(Optional.of(presente), ChromeLocator.localizar(List.of(ausente, presente)));
    }

    @Test
    void vazioQuandoNenhumExiste() {
        assertEquals(Optional.empty(), ChromeLocator.localizar(List.of(dir.resolve("nada/chrome.exe"))));
    }

    @Test
    void ignoraPastaComNomeDeExecutavel() throws IOException {
        Path pasta = dir.resolve("chrome.exe");
        Files.createDirectory(pasta);
        assertTrue(ChromeLocator.localizar(List.of(pasta)).isEmpty());
    }
}