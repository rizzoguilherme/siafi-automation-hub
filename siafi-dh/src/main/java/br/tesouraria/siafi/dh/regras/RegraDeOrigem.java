package br.tesouraria.siafi.dh.regras;

import java.util.List;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

/**
 * Qual DH serve de origem: a regra de Optante ({@link #OPTANTE}, delega à {@link OrigemRule} atual) ou a de Não
 * Optante ({@link #NAO_OPTANTE}). A busca recebe a regra pronta; o padrão de todas as chamadas antigas é a Optante.
 */
public interface RegraDeOrigem {
    RegraDeOrigem OPTANTE = new RegraDeOrigem() {
        @Override
        public Avaliacao avaliar(LinhaDh linha, DetalheDh detalhe) {
            return OrigemRule.avaliar(linha, detalhe);
        }

        @Override
        public Avaliacao avaliarLista(LinhaDh linha) {
            return OrigemRule.avaliarLista(linha);
        }

        @Override
        public List<String> motivosDoCatalogo(NpCatalogada np) {
            return MotivosDeOrigem.motivosDoCatalogo(np);
        }

        @Override
        public String rotulo() {
            return "Optante";
        }
    };

    RegraDeOrigem NAO_OPTANTE = new RegraDeOrigem() {
        @Override
        public Avaliacao avaliar(LinhaDh linha, DetalheDh detalhe) {
            return OrigemNaoOptanteRule.avaliar(linha, detalhe);
        }

        @Override
        public Avaliacao avaliarLista(LinhaDh linha) {
            return OrigemNaoOptanteRule.avaliarLista(linha);
        }

        @Override
        public List<String> motivosDoCatalogo(NpCatalogada np) {
            return OrigemNaoOptanteRule.motivosDoCatalogo(np);
        }

        @Override
        public String rotulo() {
            return "Não Optante";
        }
    };

    /** Aceita ou recusa a DH, com o detalhe aberto no CONDH. */
    Avaliacao avaliar(LinhaDh linha, DetalheDh detalhe);

    /** Só o que a lista do CONDH já diz (sem abrir o detalhe). */
    Avaliacao avaliarLista(LinhaDh linha);

    /** Os motivos de recusa que o catálogo de NPs já sabe, sem abrir o detalhe. */
    List<String> motivosDoCatalogo(NpCatalogada np);

    /** Para o usuário: "Optante" ou "Não Optante". */
    String rotulo();
}
