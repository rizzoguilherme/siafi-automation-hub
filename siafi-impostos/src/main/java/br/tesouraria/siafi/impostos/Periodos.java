package br.tesouraria.siafi.impostos;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.calendario.FeriadosAusentesException;

/** Períodos dos filtros do GERCOMP/CONDH. Espelha scripts/conferencia_impostos/periodos.py. */
public final class Periodos {
    private Periodos() {}

    public record Periodo(LocalDate de, LocalDate ate) {}

    public static Periodo periodoDePagamento(LocalDate hoje, Feriados feriados) {
        YearMonth anterior = YearMonth.from(hoje).minusMonths(1);
        YearMonth ate = YearMonth.from(hoje).plusMonths(13); // sempre 13 meses à frente (um mês e um ano)
        LocalDate de = primeiroDiaUtil(anterior, feriados, false);
        // O "Até" é só um limite distante do filtro: sem o arquivo do ano, vale só o fim de semana.
        return new Periodo(de, ultimoDiaUtil(ate, feriados, true));
    }

    public static Periodo periodoDeVencimento(LocalDate hoje, int diaLimite, Feriados feriados) {
        if (diaLimite < 20 || diaLimite > 25) {
            throw new IllegalArgumentException("O dia de vencimento deve estar entre 20 e 25");
        }
        return new Periodo(primeiroDiaUtil(YearMonth.from(hoje), feriados, false),
                LocalDate.of(hoje.getYear(), hoje.getMonth(), diaLimite));
    }

    private static LocalDate primeiroDiaUtil(YearMonth mes, Feriados feriados, boolean soFimDeSemanaSeFaltar) {
        LocalDate d = mes.atDay(1);
        while (!ehDiaUtil(d, feriados, soFimDeSemanaSeFaltar)) {
            d = d.plusDays(1);
        }
        return d;
    }

    private static LocalDate ultimoDiaUtil(YearMonth mes, Feriados feriados, boolean soFimDeSemanaSeFaltar) {
        LocalDate d = mes.atEndOfMonth();
        while (!ehDiaUtil(d, feriados, soFimDeSemanaSeFaltar)) {
            d = d.minusDays(1);
        }
        return d;
    }

    private static boolean ehDiaUtil(LocalDate d, Feriados feriados, boolean soFimDeSemanaSeFaltar) {
        try {
            return feriados.ehDiaUtil(d);
        } catch (FeriadosAusentesException e) {
            if (!soFimDeSemanaSeFaltar) {
                throw e;
            }
            return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY;
        }
    }
}
