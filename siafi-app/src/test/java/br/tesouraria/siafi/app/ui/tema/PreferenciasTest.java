package br.tesouraria.siafi.app.ui.tema;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferenciasTest {
    @TempDir
    Path pasta;

    @Test
    void semArquivoAbreNoClaro() {
        assertFalse(new Preferencias(pasta.resolve("preferencias.properties")).escuro());
    }

    @Test
    void lembraOEscuroEVoltaAoClaro() {
        Path arquivo = pasta.resolve("sub").resolve("preferencias.properties");
        new Preferencias(arquivo).gravar(true);
        assertTrue(new Preferencias(arquivo).escuro());
        new Preferencias(arquivo).gravar(false);
        assertFalse(new Preferencias(arquivo).escuro());
    }

    @Test
    void falhaAoGravarNaoAtrapalha() throws Exception {
        Path bloqueio = pasta.resolve("arquivo-no-lugar-da-pasta");
        Files.writeString(bloqueio, "x");
        Preferencias p = new Preferencias(bloqueio.resolve("preferencias.properties"));
        p.gravar(true);
        assertFalse(p.escuro());
    }

    @Test
    void lembraAnimacoesEDiaDeVencimentoSemPerderOTema() {
        Path arquivo = pasta.resolve("preferencias.properties");
        Preferencias p = new Preferencias(arquivo);
        assertFalse(p.reduzirAnimacoes());
        assertEquals(22, p.diaVencimento());
        p.gravar(true);
        p.gravarReduzirAnimacoes(true);
        p.gravarDiaVencimento(20);
        Preferencias relida = new Preferencias(arquivo);
        assertTrue(relida.escuro() && relida.reduzirAnimacoes());
        assertEquals(20, relida.diaVencimento());
    }

    @Test
    void diaDeVencimentoInvalidoVoltaAoPadrao() throws Exception {
        Path arquivo = pasta.resolve("preferencias.properties");
        for (String valor : new String[] {"19", "26", "abc", ""}) {
            Files.writeString(arquivo, "impostos.diaVencimento=" + valor);
            assertEquals(22, new Preferencias(arquivo).diaVencimento(), valor);
        }
    }
}
