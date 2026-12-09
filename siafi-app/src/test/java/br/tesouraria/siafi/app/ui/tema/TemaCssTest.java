package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.text.Font;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TemaCssTest {
    private static String css() throws IOException {
        try (var in = TemaCssTest.class.getResourceAsStream("/br/tesouraria/siafi/app/tema.css")) {
            assertNotNull(in, "tema.css deve estar no classpath");
            return new String(in.readAllBytes());
        }
    }

    @Test
    void temAsClassesDoSpec() throws IOException {
        String css = css();
        for (String classe : List.of(".janela", ".cabecalho", ".cartao", ".botao-principal", ".botao-secundario",
                ".trilho-preenchido", ".estado-ok", ".estado-aviso", ".estado-parou", ".texto-parada")) {
            assertTrue(css.contains(classe), classe);
        }
    }

    @Test
    void usaTodosOsHexDosTokens() throws IOException {
        String css = css().toLowerCase();
        for (String hex : List.of(Tokens.MARINHO_PROFUNDO, Tokens.MARINHO, Tokens.ACO, Tokens.PETROLEO,
                Tokens.PETROLEO_CLARO, Tokens.DOURADO, Tokens.DOURADO_CLARO, Tokens.PAPEL, Tokens.OK, Tokens.PAROU)) {
            assertTrue(css.contains(hex), hex);
        }
    }

    @Test
    void temaEscuroRedefineAsCoresDaPaleta() throws IOException {
        String css = css().toLowerCase();
        String escuro = css.substring(css.indexOf(".root.escuro {"), css.indexOf("}", css.indexOf(".root.escuro {")));
        for (String hex : List.of(Tokens.ESCURO_FUNDO, Tokens.ESCURO_CARTAO, Tokens.ESCURO_CAMPO, Tokens.ESCURO_TEXTO,
                Tokens.ESCURO_TEXTO_SUAVE, Tokens.ESCURO_SAFIRA, Tokens.ESCURO_DESTAQUE, Tokens.ESCURO_OK,
                Tokens.ESCURO_PAROU)) {
            assertTrue(escuro.contains(hex), hex);
        }
    }

    /** Fora do bloco .root, toda cor de componente vem de uma cor nomeada: senão ela não muda no tema escuro. */
    @Test
    void componentesNaoUsamCorFixa() throws IOException {
        String css = css();
        String componentes = css.substring(css.indexOf(".janela {"), css.indexOf("/* Dicas (tooltips)"));
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("-fx-(background|border|text)-?\\w*-?(color|fill): ([^;]*);").matcher(componentes);
        while (m.find()) {
            String valor = m.group(3);
            assertTrue(!valor.matches(".*(#[0-9a-fA-F]{3,6}|\\bwhite\\b|rgba?\\().*"), "cor fixa: " + m.group());
        }
    }

    @Test
    void iconeTemTodosOsTamanhos() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
        var icones = FxTeste.naThread(Tema::icones);
        org.junit.jupiter.api.Assertions.assertEquals(7, icones.size());
        org.junit.jupiter.api.Assertions.assertEquals(256, icones.get(6).getWidth(), 0.1);
    }

    @Test
    void escuroLigaEDesligaNaRaiz() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
        FxTeste.naThread(() -> {
            javafx.scene.Scene cena = new javafx.scene.Scene(new javafx.scene.layout.Pane());
            Tema.definirEscuro(cena, true);
            Tema.definirEscuro(cena, true);
            assertTrue(Tema.escuro(cena));
            org.junit.jupiter.api.Assertions.assertEquals(1,
                    cena.getRoot().getStyleClass().stream().filter("escuro"::equals).count());
            Tema.definirEscuro(cena, false);
            assertTrue(!Tema.escuro(cena));
            return null;
        });
    }

    @Test
    void fontePublicSansCarrega() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
        assertNotNull(FxTeste.naThread(() -> Tema.fonte(14, false)));
        assertTrue(FxTeste.naThread(() -> Tema.fonte(14, false).getFamily().contains("Public Sans")));
    }
}
