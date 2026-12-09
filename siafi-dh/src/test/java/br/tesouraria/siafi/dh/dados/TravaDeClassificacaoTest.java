package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TravaDeClassificacaoTest {
    private static final String CNPJ = "11222333000181";
    private static final String UG = "160777";
    private static final String NE = "2026NE000333";

    private static NpCatalogada catalogada(String np, ClassificacaoNp c, String credor, String ug, String ne) {
        return new NpCatalogada(ug, np, credor, "Realizado", "100,00", "0,00", "0,00", c, c == ClassificacaoNp.NAO_OPTANTE,
                "", "DSP101", 1, ne, "17", LocalDateTime.of(2026, 10, 20, 10, 0));
    }

    private static DhLancada lancada(String np, Situacao situacao, ClassificacaoNp c, String ne) {
        return new DhLancada(1, ne, CNPJ, "17", "2026NP000100", new BigDecimal("100.00"), np, situacao,
                LocalDateTime.of(2026, 10, 20, 10, 0), null, UG, c, null);
    }

    private static Optional<String> avaliar(boolean naoOptante, List<DhLancada> lancadas, List<NpCatalogada> catalogo) {
        return TravaDeClassificacao.avaliar(naoOptante, lancadas, catalogo, UG, NE, CNPJ);
    }

    @Test
    void marcadaOptanteAvisaSeOCatalogoTemNaoOptanteDoCnpj() {
        Optional<String> alerta = avaliar(false, List.of(), List.of(
                catalogada("2026NP000200", ClassificacaoNp.NAO_OPTANTE, CNPJ, UG, "2026NE000111"),
                catalogada("2026NP000300", ClassificacaoNp.NAO_OPTANTE, CNPJ, UG, "2026NE000222"),
                catalogada("2026NP000400", ClassificacaoNp.OPTANTE, CNPJ, UG, "2026NE000444")));

        assertTrue(alerta.isPresent());
        assertTrue(alerta.get().contains("2 NPs NÃO OPTANTE") && alerta.get().contains("2026NP000300"), alerta.get());
        assertTrue(alerta.get().contains("OPTANTE (sem dedução)"), alerta.get());
        assertTrue(!alerta.get().contains("própria"), "outra NE: sem o destaque da mesma NE");
    }

    @Test
    void destacaQuandoAPropriaNeJaTemNpNaoOptante() {
        Optional<String> alerta = avaliar(false, List.of(), List.of(
                catalogada("2026NP000200", ClassificacaoNp.NAO_OPTANTE, CNPJ, UG, NE)));

        assertTrue(alerta.orElseThrow().contains("A própria " + NE), alerta.get());
        assertTrue(alerta.get().contains("1 NP NÃO OPTANTE"), alerta.get());
    }

    @Test
    void dhLancadaRegistradaTambemContaMasPreenchidaNao() {
        assertTrue(avaliar(false, List.of(lancada("2026NP000300", Situacao.REGISTRADA, ClassificacaoNp.NAO_OPTANTE, NE)),
                List.of()).isPresent());
        assertEquals(Optional.empty(), avaliar(false,
                List.of(lancada(null, Situacao.PREENCHIDA, ClassificacaoNp.NAO_OPTANTE, NE),
                        lancada("2026NP000301", Situacao.NAO_REGISTRADA, ClassificacaoNp.NAO_OPTANTE, NE)), List.of()));
    }

    @Test
    void catalogoVenceAMarcaDaLancadaDaMesmaNp() {
        // A ferramenta lançou como Não Optante, mas o SIAFI mostra a NP como Optante: vale o SIAFI.
        assertEquals(Optional.empty(), avaliar(false,
                List.of(lancada("2026NP000300", Situacao.REGISTRADA, ClassificacaoNp.NAO_OPTANTE, NE)),
                List.of(catalogada("2026NP000300", ClassificacaoNp.OPTANTE, CNPJ, UG, NE))));
    }

    @Test
    void marcadaNaoOptanteAvisaSoSeOHistoricoENuncaNaoOptante() {
        Optional<String> alerta = avaliar(true, List.of(), List.of(
                catalogada("2026NP000200", ClassificacaoNp.OPTANTE, CNPJ, UG, "2026NE000111"),
                catalogada("2026NP000300", ClassificacaoNp.OPTANTE, CNPJ, UG, "2026NE000222")));

        assertTrue(alerta.orElseThrow().contains("marcou NÃO OPTANTE") && alerta.get().contains("2 NPs")
                && alerta.get().contains("2026NP000300"), alerta.get());
        assertEquals(Optional.empty(), avaliar(true, List.of(), List.of(
                catalogada("2026NP000200", ClassificacaoNp.OPTANTE, CNPJ, UG, "2026NE000111"),
                catalogada("2026NP000300", ClassificacaoNp.NAO_OPTANTE, CNPJ, UG, "2026NE000222"))));
    }

    @Test
    void semHistoricoDoCnpjNaoAvisaEmNenhumSentido() {
        assertEquals(Optional.empty(), avaliar(false, List.of(), List.of()));
        assertEquals(Optional.empty(), avaliar(true, List.of(), List.of()));
        // Outro CNPJ e NP sem marca não contam como histórico.
        List<NpCatalogada> deOutros = List.of(
                catalogada("2026NP000200", ClassificacaoNp.NAO_OPTANTE, "99888777000166", UG, NE),
                catalogada("2026NP000201", ClassificacaoNp.SEM_MARCA, CNPJ, UG, NE));
        assertEquals(Optional.empty(), avaliar(false, List.of(), deOutros));
        assertEquals(Optional.empty(), avaliar(true, List.of(), deOutros));
    }

    @Test
    void outraUgNaoContaMasUgVaziaNaoFiltra() {
        List<NpCatalogada> deOutraUg = List.of(catalogada("2026NP000200", ClassificacaoNp.NAO_OPTANTE, CNPJ, "167002", NE));
        assertEquals(Optional.empty(), avaliar(false, List.of(), deOutraUg));
        assertTrue(TravaDeClassificacao.avaliar(false, List.of(), deOutraUg, "", NE, CNPJ).isPresent());
    }

    @Test
    void credorDoCatalogoComPontuacaoCombinaPeloNumero() {
        assertTrue(avaliar(false, List.of(), List.of(
                catalogada("2026NP000200", ClassificacaoNp.NAO_OPTANTE, "11.222.333/0001-81", UG, NE))).isPresent());
    }
}
