package br.tesouraria.siafi.impostos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.calendario.FeriadosAusentesException;

/** Espelha scripts/tests/conferencia_impostos/test_periodos.py. */
class PeriodosTest {
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 9);
    private static Feriados feriados;

    @BeforeAll
    static void feriadosDosRecursos() throws IOException {
        // 2026.txt e 2027.txt vêm dos recursos; 2028.txt não existe (como no teste Python).
        feriados = Feriados.padrao(Files.createTempDirectory("feriados"));
    }

    @Test
    void pagamentoOutubro2026() {
        assertEquals(new Periodos.Periodo(LocalDate.of(2026, 9, 1), LocalDate.of(2027, 11, 30)),
                Periodos.periodoDePagamento(HOJE, feriados));
    }

    @Test
    void vencimentoOutubro2026() {
        assertEquals(new Periodos.Periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 22)),
                Periodos.periodoDeVencimento(HOJE, 22, feriados));
    }

    @Test
    void pagamentoDezembroViraAno() {
        // 02/11 é Finados
        assertEquals(LocalDate.of(2026, 11, 3),
                Periodos.periodoDePagamento(LocalDate.of(2026, 12, 10), feriados).de());
    }

    @Test
    void pagamentoDezembroVaiAteJaneiroDoSegundoAnoSeguinte() {
        // 13 meses à frente: dezembro/2026 -> janeiro/2028 (2028.txt não existe: só fim de semana; 31/01/2028 é segunda)
        assertEquals(LocalDate.of(2028, 1, 31),
                Periodos.periodoDePagamento(LocalDate.of(2026, 12, 10), feriados).ate());
    }

    @Test
    void pagamentoJaneiroVaiAteFevereiroDoAnoSeguinte() {
        // janeiro/2027 -> fevereiro/2028; 29/02/2028 é terça
        assertEquals(LocalDate.of(2028, 2, 29),
                Periodos.periodoDePagamento(LocalDate.of(2027, 1, 15), feriados).ate());
    }

    @Test
    void feriadoEFimDeSemanaNaoSaoDiaUtil() {
        assertFalse(feriados.ehDiaUtil(LocalDate.of(2026, 9, 7)));
        assertFalse(feriados.ehDiaUtil(LocalDate.of(2026, 10, 10)));
    }

    @Test
    void diaLimiteForaDe20a25() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Periodos.periodoDeVencimento(HOJE, 19, feriados));
        assertEquals("O dia de vencimento deve estar entre 20 e 25", e.getMessage());
    }

    @Test
    void ateDoPagamentoSemArquivoDoAnoUsaSoFimDeSemana() {
        // 2028.txt não existe: o limite distante do filtro usa só os fins de semana (30/11/2028 é quinta)
        assertEquals(LocalDate.of(2028, 11, 30),
                Periodos.periodoDePagamento(LocalDate.of(2027, 10, 9), feriados).ate());
    }

    @Test
    void inicioDoPeriodoSemArquivoDoAnoPara() {
        // o "De" cai em janeiro/2028
        assertThrows(FeriadosAusentesException.class,
                () -> Periodos.periodoDePagamento(LocalDate.of(2028, 2, 10), feriados));
    }
}
