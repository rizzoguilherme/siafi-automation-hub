package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

import java.time.LocalDateTime;
import java.util.List;

/** A Optante por RegraDeOrigem continua idêntica às funções e às mensagens de antes da regra Não Optante. */
class RegraDeOrigemTest {
    private static NpCatalogada catalogada(ClassificacaoNp classificacao, boolean abaDeducao, int itens) {
        return new NpCatalogada("999001", "2026NP000555", "11222333000181", "Realizado", "10,00", "0,00", "0,00",
                classificacao, abaDeducao, "X", "DSP001", itens, "2026NE000333", "21",
                LocalDateTime.of(2026, 10, 15, 9, 0));
    }

    @Test
    void rotulosDasRegras() {
        assertEquals("Optante", RegraDeOrigem.OPTANTE.rotulo());
        assertEquals("Não Optante", RegraDeOrigem.NAO_OPTANTE.rotulo());
    }

    @Test
    void motivosDoCatalogoDaOptanteNaoMudam() {
        assertEquals(List.of(), RegraDeOrigem.OPTANTE.motivosDoCatalogo(catalogada(ClassificacaoNp.OPTANTE, false, 1)));
        assertEquals(List.of("A Observação diz NÃO OPTANTE.", "(Catálogo de NPs, lida em 15/10/2026.)"),
                RegraDeOrigem.OPTANTE.motivosDoCatalogo(catalogada(ClassificacaoNp.NAO_OPTANTE, false, 1)));
        assertEquals(List.of("A Observação não traz \"OPTANTE\".", "O detalhe da DH tem a aba Dedução.",
                        "Tem 2 itens no Principal Com Orçamento; a v1 só copia DH de um item.",
                        "(Catálogo de NPs, lida em 15/10/2026.)"),
                RegraDeOrigem.OPTANTE.motivosDoCatalogo(catalogada(ClassificacaoNp.SEM_MARCA, true, 2)));
    }

    @Test
    void optanteDelegaAsFuncoesAtuais() {
        LinhaDh linha = new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-1.X", "Cancelado", "10,00", "5,00",
                "0,00");
        DetalheDh detalhe = new DetalheDh("555", "X // NÃO OPTANTE", true);
        assertEquals(OrigemRule.avaliar(linha, detalhe).motivos(), RegraDeOrigem.OPTANTE.avaliar(linha, detalhe).motivos());
        assertEquals(OrigemRule.avaliarLista(linha).motivos(), RegraDeOrigem.OPTANTE.avaliarLista(linha).motivos());
    }
}
