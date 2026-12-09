package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MensagemDeAbaExtraTest {
    @Test
    void dizOSiteDaOutraAbaEOQueFazer() {
        String m = Navegador.mensagemDeAbaExtra(List.of("www.google.com"));
        assertTrue(m.contains("outra aba com página aberta no Chrome da ferramenta: www.google.com"), m);
        assertTrue(m.contains("Feche essa aba"), m);
        assertTrue(m.contains("abas em branco podem ficar"), m);
    }

    @Test
    void variasAbasNoPlural() {
        String m = Navegador.mensagemDeAbaExtra(List.of("www.google.com", "arquivo local"));
        assertTrue(m.contains("outras 2 abas"), m);
        assertTrue(m.contains("Feche essas abas"), m);
        assertFalse(m.contains("Feche essa aba "), m);
    }
}
