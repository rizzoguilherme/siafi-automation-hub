package br.tesouraria.siafi.core.calendario;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArquivosDeFeriadosTest {
    private static final LocalDate PADROEIRO = LocalDate.of(2027, 6, 24);
    @TempDir Path pasta;

    private ArquivosDeFeriados comOsDoPrograma() {
        Feriados.padrao(pasta);
        return new ArquivosDeFeriados(pasta);
    }

    @Test
    void listaOsAnosEOsFeriadosComONome() {
        ArquivosDeFeriados f = comOsDoPrograma();
        assertEquals(List.of(2026, 2027), f.anos());
        assertEquals(new ArquivosDeFeriados.Feriado(LocalDate.of(2027, 1, 1), "Confraternização Universal"),
                f.doAno(2027).get(0));
    }

    @Test
    void incluirGravaNaOrdemEOCalendarioPassaAContar() throws Exception {
        ArquivosDeFeriados f = comOsDoPrograma();
        List<String> antes = Files.readAllLines(pasta.resolve("2027.txt"));
        assertTrue(Feriados.carregar(pasta).ehDiaUtil(PADROEIRO));
        f.incluir(PADROEIRO, "Padroeiro # da cidade");
        assertFalse(Feriados.carregar(pasta).ehDiaUtil(PADROEIRO));
        List<String> depois = Files.readAllLines(pasta.resolve("2027.txt"));
        assertTrue(depois.contains("2027-06-24 # Padroeiro da cidade"));
        List<LocalDate> datas = f.doAno(2027).stream().map(ArquivosDeFeriados.Feriado::data).toList();
        assertEquals(datas.stream().sorted().toList(), datas);
        depois.remove("2027-06-24 # Padroeiro da cidade");
        assertEquals(antes, depois, "as outras linhas e os comentários ficam como estavam");
    }

    @Test
    void tirarDesfazOIncluir() throws Exception {
        ArquivosDeFeriados f = comOsDoPrograma();
        List<String> antes = Files.readAllLines(pasta.resolve("2027.txt"));
        f.incluir(PADROEIRO, "");
        f.tirar(PADROEIRO);
        assertEquals(antes, Files.readAllLines(pasta.resolve("2027.txt")));
    }

    @Test
    void recusaRepetidoEAnoSemArquivo() {
        ArquivosDeFeriados f = comOsDoPrograma();
        assertThrows(IllegalArgumentException.class, () -> f.incluir(LocalDate.of(2027, 1, 1), "de novo"));
        assertThrows(IllegalArgumentException.class, () -> f.incluir(LocalDate.of(2031, 1, 1), "ano sem arquivo"));
        assertFalse(Files.exists(pasta.resolve("2031.txt")));
    }

    @Test
    void linhaQueNaoEDataContinuaNoArquivo() throws Exception {
        Files.writeString(pasta.resolve("2027.txt"), "\uFEFF# meus feriados\n2027-01-01\nlembrar do carnaval\n");
        ArquivosDeFeriados f = new ArquivosDeFeriados(pasta);
        f.incluir(PADROEIRO, "Padroeiro");
        assertEquals(List.of("# meus feriados", "2027-01-01", "lembrar do carnaval", "2027-06-24 # Padroeiro"),
                Files.readAllLines(pasta.resolve("2027.txt")));
    }
}
