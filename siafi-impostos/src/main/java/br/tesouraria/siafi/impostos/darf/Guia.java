package br.tesouraria.siafi.impostos.darf;

import java.time.LocalDate;
import java.util.List;

/**
 * Guia DARF numerada lida do PDF. {@code periodoApuracao} é MM/AAAA; {@code barras} são 4 blocos de 12 dígitos
 * (11 + dígito verificador). {@code cnpj} são os 14 números do CNPJ impresso na guia.
 */
public record Guia(String docN, String recibo, String periodoApuracao, LocalDate vencimento, LocalDate emissao,
                   long totalCentavos, List<CodigoDarf> codigos, List<String> barras, String cnpj) {
    public Guia {
        codigos = List.copyOf(codigos);
        barras = List.copyOf(barras);
    }
}
