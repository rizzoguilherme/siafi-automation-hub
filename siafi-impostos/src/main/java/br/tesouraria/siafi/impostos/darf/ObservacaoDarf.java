package br.tesouraria.siafi.impostos.darf;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Observação e período do Pré-Doc da DARF. Porte de observacao.py. */
public final class ObservacaoDarf {
    static final int LIMITE_OBSERVACAO = 468;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ObservacaoDarf() {}

    private static String reais(long centavos) {
        String inteiro = String.format(Locale.ROOT, "%,d", centavos / 100).replace(',', '.');
        return inteiro + String.format(Locale.ROOT, ",%02d", centavos % 100);
    }

    public static String montar(Guia guia) {
        String texto = "RECOLHIMENTO DARF NUMERADO, DOC N " + guia.docN() + ", DECLARAÇÃO N " + guia.recibo()
                + ", PERÍODO DE APURAÇÃO " + guia.periodoApuracao() + ", VENC " + guia.vencimento().format(DATA)
                + " NO VALOR DE R$ " + reais(guia.totalCentavos());
        if (texto.length() > LIMITE_OBSERVACAO) {
            throw new GuiaException("a Observação ficaria com " + texto.length() + " caracteres; o limite é "
                    + LIMITE_OBSERVACAO);
        }
        return texto;
    }

    /** Último dia do mês anterior ao do vencimento; precisa coincidir com o mês do PA do PDF. */
    public static LocalDate periodoPredoc(Guia guia) {
        LocalDate periodo = guia.vencimento().minusMonths(1).withDayOfMonth(1);
        periodo = periodo.withDayOfMonth(periodo.lengthOfMonth());
        String[] pa = guia.periodoApuracao().split("/");
        int paMes = Integer.parseInt(pa[0]);
        int paAno = Integer.parseInt(pa[1]);
        if (paAno != periodo.getYear() || paMes != periodo.getMonthValue()) {
            throw new GuiaException("o período de apuração do PDF (" + guia.periodoApuracao()
                    + ") não coincide com o mês anterior ao vencimento ("
                    + periodo.format(DateTimeFormatter.ofPattern("MM/yyyy")) + ")");
        }
        return periodo;
    }
}
