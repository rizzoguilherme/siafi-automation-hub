package br.tesouraria.siafi.dh;

import br.tesouraria.siafi.core.texto.NumeroNE;

import java.util.List;
import java.util.stream.Collectors;

public final class Observacao {
    private Observacao() {}

    /** Descrição da NE copiada como está (nunca normalizada), NE, NFs separadas por espaço e o fecho OPTANTE. */
    public static String montar(String descricaoNe, NumeroNE ne, List<NotaFiscal> nfs) {
        return montar(descricaoNe, ne, nfs, false);
    }

    /** Como {@link #montar(String, NumeroNE, List)}, com o fecho do Não Optante (NÃO OPTANTE) quando {@code naoOptante}. */
    public static String montar(String descricaoNe, NumeroNE ne, List<NotaFiscal> nfs, boolean naoOptante) {
        return montar(descricaoNe, List.of(ne), nfs, naoOptante);
    }

    /** Como a anterior, com mais de uma NE (divisão do valor entre NEs): os números ficam separados por espaço, como as NFs. */
    public static String montar(String descricaoNe, List<NumeroNE> nes, List<NotaFiscal> nfs, boolean naoOptante) {
        String numerosNe = nes.stream().map(NumeroNE::formatado).collect(Collectors.joining(" "));
        String numeros = nfs.stream().map(NotaFiscal::numero).collect(Collectors.joining(" "));
        String fecho = naoOptante ? "NÃO OPTANTE" : "OPTANTE";
        return descricaoNe + " // " + numerosNe + " // NF: " + numeros + " // " + fecho;
    }

    /** O modelo da SALC deixa "XX" no texto; só serve para avisar. */
    public static boolean temModeloSalc(String texto) {
        return texto != null && texto.contains("XX");
    }
}
