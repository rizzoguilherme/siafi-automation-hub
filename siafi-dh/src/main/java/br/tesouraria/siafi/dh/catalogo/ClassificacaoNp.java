package br.tesouraria.siafi.dh.catalogo;

import br.tesouraria.siafi.core.texto.Texto;

/**
 * O que a Observação de uma NP diz sobre o Simples Nacional, pela mesma regra da origem: traz a palavra OPTANTE em qualquer ponto (sem exigir "//") e não
 * contém "NÃO OPTANTE" é Optante; contém "NÃO OPTANTE" é Não Optante; sem nenhuma das duas marcas, Sem marca.
 */
public enum ClassificacaoNp {
    OPTANTE, NAO_OPTANTE, SEM_MARCA;

    public static ClassificacaoNp daObservacao(String observacao) {
        if (temMarcaNaoOptante(observacao)) {
            return NAO_OPTANTE;
        }
        return temMarcaOptante(observacao) ? OPTANTE : SEM_MARCA;
    }

    private static final java.util.regex.Pattern NAO_OPTANTE_PALAVRAS =
            java.util.regex.Pattern.compile("\\bNAO[\\s-]+OPTANTE\\b");
    private static final java.util.regex.Pattern OPTANTE_PALAVRA = java.util.regex.Pattern.compile("\\bOPTANTE\\b");

    /** A Observação traz a palavra OPTANTE em qualquer ponto, fora de "NÃO OPTANTE" (as barras // não são exigidas). */
    public static boolean temMarcaOptante(String observacao) {
        String semNao = NAO_OPTANTE_PALAVRAS.matcher(Texto.normalizar(observacao)).replaceAll(" ");
        return OPTANTE_PALAVRA.matcher(semNao).find();
    }

    /** A Observação traz "NÃO OPTANTE" (ou "NÃO-OPTANTE") em qualquer ponto do texto. */
    public static boolean temMarcaNaoOptante(String observacao) {
        return NAO_OPTANTE_PALAVRAS.matcher(Texto.normalizar(observacao)).find();
    }

    /** "NAO OPTANTE" em qualquer ponto (com ou sem "//"): vale para recusar uma origem Optante. */
    public static boolean diz(String observacao, String frase) {
        return "NAO OPTANTE".equals(frase) ? temMarcaNaoOptante(observacao)
                : Texto.normalizar(observacao).contains(frase);
    }

    /** Para o usuário. */
    public String rotulo() {
        return switch (this) {
            case OPTANTE -> "Optante";
            case NAO_OPTANTE -> "Não Optante";
            case SEM_MARCA -> "Sem marca";
        };
    }
}
