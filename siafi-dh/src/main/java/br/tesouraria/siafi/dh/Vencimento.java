package br.tesouraria.siafi.dh;

import java.time.LocalDate;
import br.tesouraria.siafi.core.calendario.Feriados;

public final class Vencimento {
    private Vencimento() {}

    /** Emissão contábil + 7 dias, avançando até um dia útil. */
    public static LocalDate sugerir(LocalDate emissaoContabil, Feriados feriados) {
        LocalDate data = emissaoContabil.plusDays(7);
        while (!feriados.ehDiaUtil(data)) {
            data = data.plusDays(1);
        }
        return data;
    }
}
