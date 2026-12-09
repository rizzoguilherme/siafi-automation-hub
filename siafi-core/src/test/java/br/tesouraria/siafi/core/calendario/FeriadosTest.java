package br.tesouraria.siafi.core.calendario;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeriadosTest {
    @TempDir
    Path pasta;

    @Test
    void feriadoDoArquivoNaoEDiaUtil() throws IOException {
        Files.writeString(pasta.resolve("2026.txt"), "# nacionais\n2026-10-12 # N. S. Aparecida\n");
        Feriados f = Feriados.carregar(pasta);
        assertFalse(f.ehDiaUtil(LocalDate.of(2026, 10, 12)));
        assertTrue(f.ehDiaUtil(LocalDate.of(2026, 10, 13)));
    }

    @Test
    void fimDeSemanaNuncaEDiaUtil() throws IOException {
        Files.writeString(pasta.resolve("2026.txt"), "");
        Feriados f = Feriados.carregar(pasta);
        assertFalse(f.ehDiaUtil(LocalDate.of(2026, 10, 10)));
        assertFalse(f.ehDiaUtil(LocalDate.of(2026, 10, 11)));
    }

    @Test
    void semArquivoDoAnoLancaEmVezDeAssumirSemFeriados() throws IOException {
        Files.writeString(pasta.resolve("2026.txt"), "");
        Feriados f = Feriados.carregar(pasta);
        FeriadosAusentesException e = assertThrows(FeriadosAusentesException.class,
                () -> f.ehDiaUtil(LocalDate.of(2027, 1, 4)));
        assertEquals(2027, e.ano());
    }

    @Test
    void padraoCopiaOsIniciaisSemSobrescreverOEditado() throws IOException {
        Path editado = pasta.resolve("2026.txt");
        Files.writeString(editado, "2026-01-02\n");
        Feriados.padrao(pasta);
        assertEquals("2026-01-02\n", Files.readString(editado));
        assertTrue(Files.readString(pasta.resolve("2027.txt")).contains("2027-03-26"));

        Path vazia = Files.createDirectory(pasta.resolve("nova"));
        Feriados.padrao(vazia);
        assertTrue(Files.exists(vazia.resolve("2026.txt")));
        assertTrue(Files.exists(vazia.resolve("2027.txt")));
    }
}
