package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.texto.Texto;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuscaOrigemServiceTest {
    @Test
    void semOrigemDizQueNenhumaNpServiuNemDeOutrosCredoresENadaFoiPreenchido() {
        String texto = Texto.normalizar(BuscaOrigemService.SEM_ORIGEM);
        assertTrue(texto.contains("NENHUMA NP OPTANTE"), texto);
        assertTrue(texto.contains("OUTROS CREDORES"), texto);
        assertTrue(texto.contains("NADA FOI PREENCHIDO"), texto);
        assertFalse(texto.contains("INFORME A DH"), texto);
    }
}
