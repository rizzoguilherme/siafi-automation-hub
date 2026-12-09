package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MotivoDoPlaywrightTest {
    @Test
    void erroDoNavegadorMostraNomeETextoEmVezDeSoErroAbreChave() {
        String mensagem = "Error {\n  message='Execution context was destroyed, most likely because of a navigation\n"
                + "  name='Error'\n  stack='Error: x\n    at y'\n}";
        assertEquals("Error - Execution context was destroyed, most likely because of a navigation",
                Navegador.motivoDoPlaywright(mensagem));
    }

    @Test
    void mensagemSimplesFicaComAPrimeiraLinha() {
        assertEquals("Timeout 3000ms exceeded.", Navegador.motivoDoPlaywright("Timeout 3000ms exceeded.\nCall log:\n- x"));
        assertEquals("", Navegador.motivoDoPlaywright(null));
    }
}
