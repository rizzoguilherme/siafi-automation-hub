package br.tesouraria.siafi;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayoutDeModulosTest {
    @Test
    void telasFicticiasSaoAchadasPeloCaminhoRelativo() {
        assertTrue(Files.exists(Path.of("docs", "telas-siafi", "incdh-aberto.html")),
                "a suite deve rodar com a raiz do repositorio como pasta de trabalho");
    }

    @Test
    void seletoresEFeriadosVemDoNucleo() {
        assertNotNull(getClass().getResource("/br/tesouraria/siafi/seletores/menu.properties"));
        assertNotNull(getClass().getResource("/br/tesouraria/siafi/feriados/2026.txt"));
        assertNotNull(getClass().getResource("/br/tesouraria/siafi/tipos-despesa.properties"));
    }
}
