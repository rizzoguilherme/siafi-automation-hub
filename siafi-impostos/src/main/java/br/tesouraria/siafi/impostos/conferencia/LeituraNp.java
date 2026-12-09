package br.tesouraria.siafi.impostos.conferencia;

import java.util.List;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage;
import br.tesouraria.siafi.impostos.planilha.CodigoNP;
import br.tesouraria.siafi.impostos.planilha.Lancamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

/**
 * Tudo o que a conferência tirou do SIAFI para uma NP (o que entra na planilha e no resumo). {@code impressao} é a
 * impressão das linhas do GERCOMP de que a leitura saiu ({@link #impressaoDasLinhas}): ao retomar, a leitura só vale
 * se o GERCOMP de hoje ainda mostra as mesmas linhas.
 */
public record LeituraNp(int np, int ano, Lancamento lancamento, List<CodigoNP> codigos, List<CodigoNP> recolhedores,
                        boolean variosRecolhedores, boolean dar, boolean mista, List<RegistroReinf> registros,
                        List<String> naturezasCorrigidas, String impressao) {

    /** CNPJ e valor de cada linha do GERCOMP da NP, em ordem fixa (a ordem das linhas na tela não conta). */
    public static String impressaoDasLinhas(List<Lancamento> linhas) {
        return linhas.stream().map(l -> l.cnpj() + ":" + l.valorCentavos()).sorted()
                .collect(java.util.stream.Collectors.joining(";"));
    }
}
