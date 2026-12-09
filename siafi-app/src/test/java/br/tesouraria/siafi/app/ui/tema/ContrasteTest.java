package br.tesouraria.siafi.app.ui.tema;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContrasteTest {
    @Test
    void pretoSobreBrancoEVinteEUm() {
        assertEquals(21.0, Contraste.razao("#000000", "#ffffff"), 0.01);
    }

    @Test
    void textoMarinhoSobrePapelPassaAA() {
        assertTrue(Contraste.razao(Tokens.MARINHO, Tokens.PAPEL) >= 4.5);
    }

    @Test
    void textoMarinhoSobreDouradoPassaAA() {
        assertTrue(Contraste.razao(Tokens.MARINHO, Tokens.DOURADO) >= 4.5);
    }

    @Test
    void textoBrancoSobreAcoPassaAA() {
        assertTrue(Contraste.razao("#ffffff", Tokens.ACO) >= 4.5);
    }

    @Test
    void textoBrancoSobreMarinhoProfundoPassaAA() {
        assertTrue(Contraste.razao("#ffffff", Tokens.MARINHO_PROFUNDO) >= 4.5);
    }

    @Test
    void parouSobrePapelPassaAA() {
        assertTrue(Contraste.razao(Tokens.PAROU, Tokens.PAPEL) >= 4.5);
    }

    @Test
    void okSobrePapelPassaAA() {
        assertTrue(Contraste.razao(Tokens.OK, Tokens.PAPEL) >= 4.5);
    }

    @Test
    void temaEscuroPassaAA() {
        for (String fundo : new String[] {Tokens.ESCURO_FUNDO, Tokens.ESCURO_CARTAO, Tokens.ESCURO_CAMPO}) {
            for (String texto : new String[] {Tokens.ESCURO_TEXTO, Tokens.ESCURO_TEXTO_SUAVE, Tokens.ESCURO_OK,
                    Tokens.ESCURO_PAROU, Tokens.ESCURO_DESTAQUE}) {
                assertTrue(Contraste.razao(texto, fundo) >= 4.5, texto + " sobre " + fundo);
            }
        }
        assertTrue(Contraste.razao(Tokens.ESCURO_FUNDO, Tokens.ESCURO_DESTAQUE) >= 4.5, "texto do botão dourado");
        assertTrue(Contraste.razao("#ffffff", Tokens.ESCURO_SAFIRA) >= 4.5, "cabeçalho das tabelas");
        assertTrue(Contraste.razao(Tokens.ESCURO_FUNDO, Tokens.ESCURO_OK) >= 4.5, "selo OK");
        assertTrue(Contraste.razao(Tokens.ESCURO_FUNDO, Tokens.ESCURO_PAROU) >= 4.5, "etapa parada");
    }
}
