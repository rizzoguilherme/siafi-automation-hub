package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.conexao.ChromeLocator;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavegadorDeTesteCandidatosTest {
    @Test
    void comVariavelOCaminhoDelaVemPrimeiro() {
        var lista = NavegadorDeTeste.candidatos(Map.of("SIAFI_TESTE_CHROME", "/x/chrome"));
        assertEquals(Path.of("/x/chrome"), lista.get(0));
        assertTrue(lista.containsAll(ChromeLocator.candidatosPadrao()));
    }

    @Test
    void semVariavelSaoOsPadrao() {
        assertEquals(ChromeLocator.candidatosPadrao(), NavegadorDeTeste.candidatos(Map.of()));
    }
}
