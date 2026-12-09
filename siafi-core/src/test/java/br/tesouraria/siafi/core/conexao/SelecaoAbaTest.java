package br.tesouraria.siafi.core.conexao;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelecaoAbaTest {

    @Test
    void ignoraAbasInternasEPegaAPrimeiraDePagina() {
        AbaInfo pagina = new AbaInfo("https://exemplo.gov.br/x", "Página");
        List<AbaInfo> abas = List.of(
                new AbaInfo("chrome://newtab/", "Nova guia"),
                new AbaInfo("about:blank", ""),
                new AbaInfo("devtools://devtools/x", "DevTools"),
                pagina);
        assertEquals(Optional.of(pagina), SelecaoAba.escolher(abas));
    }

    @Test
    void vazioQuandoSoHaAbasInternas() {
        assertEquals(Optional.empty(), SelecaoAba.escolher(List.of(
                new AbaInfo("chrome://newtab/", "Nova guia"),
                new AbaInfo("about:blank", ""))));
    }

    @Test
    void vazioQuandoNaoHaAbas() {
        assertEquals(Optional.empty(), SelecaoAba.escolher(List.of()));
    }

    @Test
    void reconheceAAbaDoSiafiPeloEndereco() {
        assertTrue(SelecaoAba.ehSiafi("https://siafi.tesouro.gov.br/siafi2026/principal.jsf"));
        assertTrue(SelecaoAba.ehSiafi("https://siafi.tesouro.gov.br/senha/public/pages/security/login.jsf"));
        assertFalse(SelecaoAba.ehSiafi("https://servicos.receitafederal.gov.br/"));
        assertFalse(SelecaoAba.ehSiafi("https://siafi.tesouro.gov.br.exemplo.com/"));
        assertFalse(SelecaoAba.ehSiafi("about:blank"));
        assertFalse(SelecaoAba.ehSiafi(null));
        assertFalse(SelecaoAba.ehSiafi("não é endereço"));
    }

    @Test
    void comVariasAbasPrefereADoSiafi() {
        AbaInfo receita = new AbaInfo("https://servicos.receitafederal.gov.br/", "Receita");
        AbaInfo siafi = new AbaInfo("https://siafi.tesouro.gov.br/siafi2026/principal.jsf", "SIAFI");
        assertEquals(Optional.of(siafi), SelecaoAba.escolher(List.of(receita, siafi)));
    }
}
