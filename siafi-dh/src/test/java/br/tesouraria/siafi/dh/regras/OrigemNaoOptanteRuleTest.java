package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

import java.time.LocalDateTime;
import java.util.List;

class OrigemNaoOptanteRuleTest {
    private static final String OBS_OK = "CONSUMO DE MATERIAL // 2026NE000333 // NF: 4730 // NÃO OPTANTE";

    private static LinhaDh linha(String estado, String deducoes, String encargos) {
        return new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-4730.EXEMPLO", estado, "240,00",
                deducoes, encargos);
    }

    private static LinhaDh linha(String estado, String deducoes) {
        return linha(estado, deducoes, "0,00");
    }

    private static DetalheDh detalhe(String observacao, boolean abaDeducao) {
        return new DetalheDh("555", observacao, abaDeducao);
    }

    private static boolean algumMotivoCita(Avaliacao a, String trecho) {
        return a.motivos().stream().anyMatch(m -> m.contains(trecho));
    }

    @Test
    void aceitaNaoOptanteComDeducaoEAbaDeducao() {
        Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe(OBS_OK, true));
        assertTrue(a.aceita(), String.valueOf(a.motivos()));
        assertTrue(a.motivos().isEmpty());
    }

    @Test
    void aceitaComOuSemPontoFinalETolerandoCaixaEAcento() {
        for (String fim : new String[]{"// NÃO OPTANTE", "// NÃO OPTANTE.", "// nao optante", "// não optante.  "}) {
            Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"),
                    detalhe("CONSUMO // NF: 4730 " + fim, true));
            assertTrue(a.aceita(), fim + " " + a.motivos());
        }
    }

    @Test
    void recusaDeducaoZeroOuIlegivel() {
        for (String deducoes : new String[]{"0,00", "abc", ""}) {
            Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", deducoes), detalhe(OBS_OK, true));
            assertFalse(a.aceita(), deducoes);
            assertTrue(algumMotivoCita(a, "Deduções"), deducoes + " " + a.motivos());
        }
    }

    @Test
    void recusaEncargosDiferentesDeZeroOuIlegiveis() {
        for (String encargos : new String[]{"1,00", "abc"}) {
            Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28", encargos), detalhe(OBS_OK, true));
            assertFalse(a.aceita(), encargos);
            assertTrue(algumMotivoCita(a, "Encargos"), encargos);
        }
    }

    @Test
    void recusaQuandoODetalheNaoTemAbaDeducao() {
        Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe(OBS_OK, false));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "não tem a aba Dedução"), a.motivos().toString());
    }

    @Test
    void recusaObservacaoOptanteOuSemFechoNaoOptante() {
        for (String obs : new String[]{"CONSUMO // NF: 1 // OPTANTE", "CONSUMO // NÃO OPTANTE // OPTANTE",
                "CONSUMO"}) {
            Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe(obs, true));
            assertFalse(a.aceita(), obs);
            assertTrue(algumMotivoCita(a, "\"NÃO OPTANTE\""), obs + " " + a.motivos());
        }
    }

    @Test
    void aceitaMarcaNaoOptanteEmQualquerPontoDaObservacao() {
        for (String obs : new String[]{"CONSUMO // NÃO OPTANTE // NF: 1", "CONSUMO // NÃO OPTANTE.."}) {
            assertTrue(OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe(obs, true)).aceita(), obs);
        }
    }

    @Test
    void recusaObservacaoVaziaOuNula() {
        assertFalse(OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe(null, true)).aceita());
        assertFalse(OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), detalhe("   ", true)).aceita());
    }

    @Test
    void recusaEstadoDiferenteDeRealizado() {
        for (String estado : new String[]{"Pendente de Realização", "Cancelado", ""}) {
            Avaliacao a = OrigemNaoOptanteRule.avaliar(linha(estado, "5,28"), detalhe(OBS_OK, true));
            assertFalse(a.aceita(), estado);
            assertTrue(algumMotivoCita(a, "Realizado"), estado);
        }
    }

    @Test
    void recusaDhQueNaoENpEDetalheDeOutraDh() {
        Avaliacao naoNp = OrigemNaoOptanteRule.avaliar(
                new LinhaDh("999001", "2026NS000555", "11222333000181", "NF", "Realizado", "1,00", "5,28", "0,00"),
                new DetalheDh("555", OBS_OK, true));
        assertTrue(algumMotivoCita(naoNp, "A DH 2026NS000555 não é uma NP; só NP serve de origem."), naoNp.motivos().toString());

        Avaliacao outra = OrigemNaoOptanteRule.avaliar(linha("Realizado", "5,28"), new DetalheDh("556", OBS_OK, true));
        assertTrue(algumMotivoCita(outra, "O detalhe aberto (DH 556) não é a DH da lista (2026NP000555)."),
                outra.motivos().toString());
    }

    @Test
    void acumulaTodosOsMotivos() {
        Avaliacao a = OrigemNaoOptanteRule.avaliar(linha("Cancelado", "0,00", "1,00"), detalhe("X // OPTANTE", false));
        assertEquals(5, a.motivos().size(), a.motivos().toString());
    }

    @Test
    void avaliarListaUsaSoEstadoDeducoesEEncargos() {
        assertTrue(OrigemNaoOptanteRule.avaliarLista(linha("Realizado", "5,28")).aceita());
        assertTrue(OrigemNaoOptanteRule.avaliarLista(linha("Realizado", "0,00")).motivos().get(0).contains("Deduções"));
        assertTrue(OrigemNaoOptanteRule.avaliarLista(linha("Realizado", "5,28", "5,00")).motivos().get(0).contains("Encargos"));
        assertTrue(OrigemNaoOptanteRule.avaliarLista(linha("Rascunho", "5,28")).motivos().get(0).contains("Realizado"));
    }

    private static NpCatalogada catalogada(ClassificacaoNp classificacao, boolean abaDeducao, String deducoes, int itens) {
        return new NpCatalogada("999001", "2026NP000555", "11222333000181", "Realizado", "240,00", deducoes, "0,00",
                classificacao, abaDeducao, "X", "DSP101", itens, "2026NE000333", "21",
                LocalDateTime.of(2026, 10, 15, 9, 0));
    }

    @Test
    void catalogoAceitaSemMotivoQuandoAsMarcasBatem() {
        assertEquals(List.of(), OrigemNaoOptanteRule.motivosDoCatalogo(
                catalogada(ClassificacaoNp.NAO_OPTANTE, true, "5,28", 1)));
    }

    @Test
    void catalogoListaCadaMotivoComAsDataDeLeitura() {
        assertEquals(List.of("A Observação não traz \"NÃO OPTANTE\".", "(Catálogo de NPs, lida em 15/10/2026.)"),
                OrigemNaoOptanteRule.motivosDoCatalogo(catalogada(ClassificacaoNp.OPTANTE, true, "5,28", 1)));
        assertEquals(List.of("A Observação não traz \"NÃO OPTANTE\".",
                        "O detalhe da DH não tem a aba Dedução.",
                        "A DH tem Deduções de 0,00; precisam ser maiores que 0,00.",
                        "(Catálogo de NPs, lida em 15/10/2026.)"),
                OrigemNaoOptanteRule.motivosDoCatalogo(catalogada(ClassificacaoNp.SEM_MARCA, false, "0,00", 1)));
    }

    @Test
    void catalogoRecusaPorItensETemOsDoisMotivos() {
        List<String> motivos = OrigemNaoOptanteRule.motivosDoCatalogo(
                catalogada(ClassificacaoNp.NAO_OPTANTE, true, "5,28", 2));
        assertTrue(motivos.stream().anyMatch(m -> m.contains("2 itens")), motivos.toString());
    }
}
