package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;

class OrigemRuleTest {
    private static final String OBS_OK = "AQUISICAO DE MATERIAL // 2026NE000333 // NF: 5070, 5071 // OPTANTE";

    private static LinhaDh linha(String estado, String deducoes) {
        return linha(estado, deducoes, "0,00");
    }

    private static LinhaDh linha(String estado, String deducoes, String encargos) {
        return new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-5070.EXEMPLO", estado, "3.075,40",
                deducoes, encargos);
    }

    private static DetalheDh detalhe(String observacao, boolean abaDeducao) {
        return new DetalheDh("555", observacao, abaDeducao);
    }

    private static boolean algumMotivoCita(Avaliacao a, String trecho) {
        return a.motivos().stream().anyMatch(m -> m.contains(trecho));
    }

    @Test
    void aceitaPontoFinalDepoisDeOptante() {
        Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe("AQUISICAO // 2026NE000333 // OPTANTE.", false));
        assertTrue(a.aceita(), String.valueOf(a.motivos()));
    }

    @Test
    void aceitaDhRealizadaSemDeducaoComObservacaoOptante() {
        Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(OBS_OK, false));
        assertTrue(a.aceita());
        assertTrue(a.motivos().isEmpty());
    }

    @Test
    void toleraCaixaAcentoEEspacosNaObservacao() {
        String obs = "aquisição de material //   2026NE000333 // nf: 5070 //   optante  \n";
        assertTrue(OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(obs, false)).aceita());
    }

    @Test
    void recusaNaoOptanteComOuSemAcento() {
        for (String fim : new String[]{"// NÃO OPTANTE", "// NAO OPTANTE", "// não optante"}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe("AQUISICAO // NF: 1 " + fim, false));
            assertFalse(a.aceita(), fim);
            assertTrue(algumMotivoCita(a, "NÃO OPTANTE"), fim);
        }
    }

    @Test
    void aceitaMarcaOptanteEmQualquerPontoDaObservacao() {
        for (String obs : new String[]{"AQUISICAO // OPTANTE // NF: 1", "// OPTANTE AQUISICAO", "AQUISICAO // OPTANTE.."}) {
            assertTrue(OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(obs, false)).aceita(), obs);
        }
    }

    @Test
    void recusaObservacaoSemMarcaOptante() {
        for (String obs : new String[]{"AQUISICAO"}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(obs, false));
            assertFalse(a.aceita(), obs);
            assertTrue(algumMotivoCita(a, "\"OPTANTE\""), obs);
        }
    }

    @Test
    void recusaObservacaoVaziaOuNula() {
        assertFalse(OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(null, false)).aceita());
        assertFalse(OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe("   ", false)).aceita());
    }

    @Test
    void recusaEstadoDiferenteDeRealizado() {
        for (String estado : new String[]{"Pendente de Realização", "Cancelado", "Não Realizável", ""}) {
            Avaliacao a = OrigemRule.avaliar(linha(estado, "0,00"), detalhe(OBS_OK, false));
            assertFalse(a.aceita(), estado);
            assertTrue(algumMotivoCita(a, "Realizado"), estado);
        }
    }

    @Test
    void recusaDeducaoDiferenteDeZeroOuIlegivel() {
        for (String deducoes : new String[]{"1,00", "0,01", "", "abc"}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", deducoes), detalhe(OBS_OK, false));
            assertFalse(a.aceita(), deducoes);
            assertTrue(algumMotivoCita(a, "Deduç"), deducoes);
        }
    }

    @Test
    void recusaEncargosDiferentesDeZeroOuIlegiveis() {
        for (String encargos : new String[]{"10,00", "abc"}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00", encargos), detalhe(OBS_OK, false));
            assertFalse(a.aceita(), encargos);
            assertTrue(algumMotivoCita(a, "Encargos"), encargos);
        }
    }

    @Test
    void recusaQuandoODetalheTemAbaDeducao() {
        Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), detalhe(OBS_OK, true));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "aba Dedução"));
    }

    @Test
    void acumulaTodosOsMotivos() {
        Avaliacao a = OrigemRule.avaliar(linha("Cancelado", "5,00"), detalhe("X // NÃO OPTANTE", true));
        assertEquals(4, a.motivos().size());
    }

    private static LinhaDh linhaComDocumento(String documento) {
        return new LinhaDh("999001", documento, "11222333000181", "NF-5070.EXEMPLO", "Realizado", "3.075,40",
                "0,00", "0,00");
    }

    @Test
    void recusaDhQueNaoENp() {
        Avaliacao a = OrigemRule.avaliar(linhaComDocumento("2026NS000555"), new DetalheDh("555", OBS_OK, false));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "A DH 2026NS000555 não é uma NP; só NP serve de origem."), a.motivos().toString());
    }

    @Test
    void recusaQuandoODetalheAbertoNaoEADhDaLinha() {
        Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), new DetalheDh("556", OBS_OK, false));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "O detalhe aberto (DH 556) não é a DH da lista (2026NP000555)."),
                a.motivos().toString());
    }

    @Test
    void toleraZerosAEsquerdaNoNumeroDoDetalhe() {
        for (String numero : new String[]{"555", "0555", " 555 "}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), new DetalheDh(numero, OBS_OK, false));
            assertTrue(a.aceita(), numero + " " + a.motivos());
        }
    }

    @Test
    void recusaNumeroDoDetalheIlegivel() {
        for (String numero : new String[]{"abc", "", null}) {
            Avaliacao a = OrigemRule.avaliar(linha("Realizado", "0,00"), new DetalheDh(numero, OBS_OK, false));
            assertFalse(a.aceita(), String.valueOf(numero));
            assertTrue(algumMotivoCita(a, "não é a DH da lista"), String.valueOf(numero));
        }
    }

    @Test
    void recusaNumeroDaListaIlegivel() {
        Avaliacao a = OrigemRule.avaliar(linhaComDocumento("xyz"), new DetalheDh("555", OBS_OK, false));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "não é uma NP"));
        assertTrue(algumMotivoCita(a, "não é a DH da lista"));
    }

    @Test
    void tipoENumeroErradosAcumulamComOsDemaisMotivos() {
        Avaliacao a = OrigemRule.avaliar(linhaComDocumento("2026NS000555"),
                new DetalheDh("999", "X // NÃO OPTANTE", true));
        assertEquals(4, a.motivos().size(), a.motivos().toString());
    }

    @Test
    void avaliarListaUsaSoEstadoDeducoesEEncargos() {
        var ok = new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-1.X", "Realizado", "10,00", "0,00", "0,00");
        assertTrue(OrigemRule.avaliarLista(ok).aceita());
        var comEncargo = new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-1.X", "Realizado", "10,00", "0,00", "5,00");
        assertTrue(OrigemRule.avaliarLista(comEncargo).motivos().get(0).contains("Encargos"));
        var rascunho = new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-1.X", "Rascunho", "10,00", "0,00", "0,00");
        assertTrue(OrigemRule.avaliarLista(rascunho).motivos().get(0).contains("Realizado"));
    }
}
