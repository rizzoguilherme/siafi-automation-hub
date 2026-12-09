package br.tesouraria.siafi.dh.catalogo;

import java.time.LocalDateTime;

/**
 * Uma NP realizada como o CONDH a mostrou: a linha da lista, o detalhe e a aba Principal Com Orçamento. Chave: UG +
 * número. Nunca guarda dado bancário nem nada do Pré-Doc. {@code ne} e {@code subelemento} são os do primeiro item.
 * {@code codigoDarf} (4 dígitos) e {@code naturezaRendimento} (5 dígitos) são os da aba Dedução do Não Optante, lidos só para
 * o botão "Usar" sugerir no Pedido; vazios no Optante e quando a tela não os mostrou como número.
 */
public record NpCatalogada(String ug, String np, String credor, String estado, String valorLiquido, String deducoes,
                           String encargos, ClassificacaoNp classificacao, boolean temAbaDeducao, String observacao,
                           String situacao, int itens, String ne, String subelemento, LocalDateTime lidaEm,
                           String codigoDarf, String naturezaRendimento) {
    public NpCatalogada {
        ug = ug == null ? "" : ug.strip();
        codigoDarf = codigoDarf == null ? "" : codigoDarf.strip();
        naturezaRendimento = naturezaRendimento == null ? "" : naturezaRendimento.strip();
    }

    /** Sem o Código DARF e a Natureza (NP Optante, ou ainda não lidos). */
    public NpCatalogada(String ug, String np, String credor, String estado, String valorLiquido, String deducoes,
                        String encargos, ClassificacaoNp classificacao, boolean temAbaDeducao, String observacao,
                        String situacao, int itens, String ne, String subelemento, LocalDateTime lidaEm) {
        this(ug, np, credor, estado, valorLiquido, deducoes, encargos, classificacao, temAbaDeducao, observacao, situacao,
                itens, ne, subelemento, lidaEm, "", "");
    }

    /** Uma Não Optante com aba Dedução cujo Código DARF e Natureza ainda não foram lidos (a releitura só da aba Dedução). */
    public boolean faltaLerDeducao() {
        return classificacao == ClassificacaoNp.NAO_OPTANTE && temAbaDeducao
                && (codigoDarf.isEmpty() || naturezaRendimento.isEmpty());
    }

    /** A mesma NP com o Código DARF e a Natureza lidos. */
    public NpCatalogada comDeducao(String codigoDarf, String naturezaRendimento) {
        return new NpCatalogada(ug, np, credor, estado, valorLiquido, deducoes, encargos, classificacao, temAbaDeducao,
                observacao, situacao, itens, ne, subelemento, lidaEm, codigoDarf, naturezaRendimento);
    }
}
