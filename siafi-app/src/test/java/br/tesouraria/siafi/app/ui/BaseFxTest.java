package br.tesouraria.siafi.app.ui;

import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class BaseFxTest {
    @Test
    void iniciaOToolkitSemTela() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
        assertEquals("x", FxTeste.naThread(() -> new Label("x").getText()));
    }

    @Test
    void capturaUmaImagem() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
        Path png = Path.of("target", "visual", "spike.png");
        FxTeste.capturar(new Label("Teste"), png);
        assertTrue(Files.size(png) > 0);
    }
}
