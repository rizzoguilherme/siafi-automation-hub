package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** O detalhe do CONDH e o incdh usam o mesmo formulário; só o segundo tem o que perder ao navegar. */
class DhEmEdicaoTest {
    static NavegadorDeTeste chrome;

    @BeforeAll
    static void iniciar() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void encerrar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"condh-abas.html", "condh-deducao-abas.html", "condh-principal-orcamento.html",
            "condh-pesquisado.html"})
    void consultaNaoContaComoEdicao(String tela) {
        assertFalse(FerramentasSiafi.dhEmEdicao(chrome.fixture(tela).navegador()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"incdh-02-basicos.html", "incdh-03-principal.html", "incdh-04-pagamento.html",
            "incdh-05-predoc.html"})
    void incdhContaComoEdicao(String tela) {
        assertTrue(FerramentasSiafi.dhEmEdicao(chrome.fixture(tela).navegador()));
    }

    @Test
    void registrarEAlterarSoSaoOlhados() {
        for (String chave : new String[] {"incdh.edicao.botao_registrar", "condh.detalhe.botao_alterar"}) {
            assertFalse(DhPermissions.padrao().cliques().contains(chave), chave);
        }
    }
}
