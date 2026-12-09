package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import br.tesouraria.siafi.core.calendario.Feriados;

class VencimentoTest {
    @TempDir
    Path pasta;

    private LocalDate sugerir(LocalDate emissao) {
        return Vencimento.sugerir(emissao, Feriados.padrao(pasta));
    }

    @Test
    void somaSeteDiasEAvancaAteODiaUtil() {
        assertEquals(LocalDate.of(2026, 10, 13), sugerir(LocalDate.of(2026, 10, 6)));
        assertEquals(LocalDate.of(2026, 10, 13), sugerir(LocalDate.of(2026, 10, 5)));
        assertEquals(LocalDate.of(2026, 10, 16), sugerir(LocalDate.of(2026, 10, 9)));
        assertEquals(LocalDate.of(2026, 10, 19), sugerir(LocalDate.of(2026, 10, 10)));
        assertEquals(LocalDate.of(2026, 12, 28), sugerir(LocalDate.of(2026, 12, 20)));
        assertEquals(LocalDate.of(2027, 1, 4), sugerir(LocalDate.of(2026, 12, 28)));
    }
}
