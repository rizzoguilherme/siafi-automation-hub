package br.tesouraria.siafi.core.seletores;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeletoresPorTelaTest {
    private static Properties ler(String recurso) throws IOException {
        try (InputStream in = SeletoresPorTelaTest.class.getResourceAsStream(recurso)) {
            Properties p = new Properties();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return p;
        }
    }

    @Test
    void padraoTemAsMesmasChavesEValoresDeAntes() throws IOException {
        Properties golden = ler("/seletores-v1-golden.properties");
        Seletores atual = Seletores.padrao();
        assertEquals(golden.stringPropertyNames(), atual.chaves());
        for (String chave : golden.stringPropertyNames()) {
            assertEquals(golden.getProperty(chave).strip(), atual.get(chave), chave);
        }
    }

    @Test
    void chaveRepetidaEntreTelasEErro() {
        Properties a = new Properties();
        a.setProperty("x.chave", "1");
        Properties b = new Properties();
        b.setProperty("x.chave", "2");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Seletores.juntar(a, b));
        assertTrue(e.getMessage().contains("x.chave"), e.getMessage());
    }

    @Test
    void cadaChaveVemDoArquivoDaSuaTela() throws IOException {
        for (String tela : Set.of("menu", "conne", "condh", "incdh", "gercomp", "documento_habil", "receita", "reinf",
                "incdh_darf", "pso", "predoc_darf")) {
            for (String chave : ler("/br/tesouraria/siafi/seletores/" + tela + ".properties").stringPropertyNames()) {
                String prefixo = chave.substring(0, chave.indexOf('.'));
                String esperado = prefixo.equals("siafi") ? "menu" : prefixo;
                assertEquals(esperado, tela, chave);
            }
        }
    }
}
