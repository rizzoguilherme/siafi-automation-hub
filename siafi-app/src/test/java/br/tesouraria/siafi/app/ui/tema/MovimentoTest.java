package br.tesouraria.siafi.app.ui.tema;

import javafx.animation.PauseTransition;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovimentoTest {
    @AfterEach
    void religar() {
        Movimento.definirLigado(true);
    }

    @Test
    void desligadoChamaDepoisNaHora() {
        Movimento.definirLigado(false);
        AtomicInteger chamadas = new AtomicInteger();
        Movimento.aoTerminar(new PauseTransition(Duration.seconds(5)), chamadas::incrementAndGet);
        assertEquals(1, chamadas.get());
    }

    @Test
    void variavelDeAmbienteDesliga() {
        assertTrue(Movimento.leDesligado(Map.of("SIAFI_SEM_ANIMACAO", "1"), new Properties()));
        assertTrue(Movimento.leDesligado(Map.of("SIAFI_SEM_ANIMACAO", "true"), new Properties()));
        Properties p = new Properties();
        p.setProperty("siafi.semAnimacao", "true");
        assertTrue(Movimento.leDesligado(Map.of(), p));
        assertFalse(Movimento.leDesligado(Map.of(), new Properties()));
        assertFalse(Movimento.leDesligado(Map.of("SIAFI_SEM_ANIMACAO", "0"), new Properties()));
    }

    @Test
    void duracoesSaoOsTokensDoSpec() {
        assertEquals(120, Tokens.CURTA.toMillis(), 0);
        assertEquals(200, Tokens.MEDIA.toMillis(), 0);
        assertEquals(320, Tokens.LONGA.toMillis(), 0);
    }
}
