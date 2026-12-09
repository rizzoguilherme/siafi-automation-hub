package br.tesouraria.siafi.app.ui.tema;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MolaTest {
    @Test
    void comecaEmZeroETerminaEmUm() {
        assertEquals(0.0, Mola.valor(0), 1e-9);
        assertEquals(1.0, Mola.valor(1), 1e-9);
    }

    @Test
    void nuncaPassaDeUmVirgulaZeroOito() {
        for (int i = 0; i <= 100; i++) {
            assertTrue(Mola.valor(i / 100.0) <= 1.08, "t=" + i / 100.0);
        }
    }

    @Test
    void eMonotonaAteOPico() {
        int pico = 0;
        for (int i = 1; i <= 100; i++) {
            if (Mola.valor(i / 100.0) > Mola.valor(pico / 100.0)) pico = i;
        }
        for (int i = 1; i <= pico; i++) {
            assertTrue(Mola.valor(i / 100.0) >= Mola.valor((i - 1) / 100.0), "t=" + i / 100.0);
        }
    }

    @Test
    void interpoladorUsaAMesmaCurva() {
        assertEquals(Mola.valor(0.4), Mola.interpolador().interpolate(0.0, 1.0, 0.4), 1e-9);
    }
}
