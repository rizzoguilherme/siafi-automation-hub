package br.tesouraria.siafi.dh.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AvisoDoResumoTest {
    @Test
    void nfJaLancadaGanhaTituloProprio() {
        AvisoDoResumo a = AvisoDoResumo.de("NF 5070 (emitida em 01/10/2026) já foi lançada em 13/10/2026 (DH preenchida, NP ainda não informada).");
        assertEquals("NF já lançada", a.titulo());
        assertEquals("NF 5070 (emitida em 01/10/2026) já foi lançada em 13/10/2026 (DH preenchida, NP ainda não informada).", a.texto());
    }

    @Test
    void tiraOPrefixoAvisoMasMantemOTexto() {
        AvisoDoResumo a = AvisoDoResumo.de("AVISO: O favorecido da 2026NE000333 no CONNE é 998 (X), diferente do CNPJ informado (112).");
        assertEquals("Favorecido diferente do CNPJ", a.titulo());
        assertEquals("O favorecido da 2026NE000333 no CONNE é 998 (X), diferente do CNPJ informado (112).", a.texto());
    }

    @Test
    void valorZeradoTemTitulo() {
        assertEquals("Valor a Liquidar zerado",
                AvisoDoResumo.de("O Valor a Liquidar da 2026NE000333 no CONNE está zerado.").titulo());
    }

    @Test
    void outrosAvisosViramAtencaoSemPerderOTexto() {
        AvisoDoResumo a = AvisoDoResumo.de("qualquer outra coisa");
        assertEquals("Atenção", a.titulo());
        assertEquals("qualquer outra coisa", a.texto());
        assertEquals("", AvisoDoResumo.de(null).texto());
    }
}
