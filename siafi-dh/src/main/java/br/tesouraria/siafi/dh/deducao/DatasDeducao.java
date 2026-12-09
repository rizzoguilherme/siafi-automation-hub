package br.tesouraria.siafi.dh.deducao;

import br.tesouraria.siafi.core.calendario.Feriados;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Datas da dedução do Não Optante: dia 20 do mês seguinte à emissão contábil; se não for dia útil
 * (fim de semana ou feriado do arquivo), avança até o primeiro dia útil. Vencimento e pagamento são iguais.
 */
public final class DatasDeducao {
    private DatasDeducao() {}

    public static LocalDate vencimento(LocalDate emissaoContabil, Feriados feriados) {
        LocalDate data = YearMonth.from(emissaoContabil).plusMonths(1).atDay(20);
        while (!feriados.ehDiaUtil(data)) {
            data = data.plusDays(1);
        }
        return data;
    }
}
