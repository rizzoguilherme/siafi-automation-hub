package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.dh.DhPermissions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Edição da linha de Recolhedor (decisão de 22/10/2026): a linha entra em edição clicando no texto do campo (ou no
 * Incluir, se a lista não tem linha), e nunca em Alterar Selecionados. Telas salvas com um ouvinte de clique que
 * simula o SIAFI abrindo o campo; as fixtures em si não mudam.
 */
class DeducaoRecolhedorEdicaoTest {
    private static NavegadorDeTeste chrome;

    private static final String COPIADA = "incdh_aba_deducao.html";
    private static final String P = "form_manterDocumentoHabil:listaDeducao:0:";
    private static final String TEXTO_RECOLHEDOR = P + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText";
    private static final String INPUT_RECOLHEDOR = P + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_input";
    private static final String INPUT_BASE = P + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_base_calculo_input";
    private static final String INCLUIR = P + "deducao_tabela_recolhimentos_painel_incluir";

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }

    /** Guarda, na própria página, os ids clicados em ordem (para provar qual controle foi clicado). */
    private static void gravarCliques(NavegadorDeTeste.Aba aba, String... ids) {
        aba.pagina().evaluate("ids => { window.clicados = []; ids.forEach(id => document.getElementById(id)"
                + ".addEventListener('click', () => window.clicados.push(id))); }", List.of(ids));
    }

    @SuppressWarnings("unchecked")
    private static List<String> cliques(NavegadorDeTeste.Aba aba) {
        return ((List<Object>) aba.pagina().evaluate("() => window.clicados")).stream().map(String::valueOf).toList();
    }

    /** Ao clicar no texto copiado, o SIAFI (simulado) troca o texto pelo campo editável e cria a base de cálculo. */
    private static void abreCampoAoClicarNoTexto(NavegadorDeTeste.Aba aba) {
        aba.pagina().evaluate("(ids) => { const el = document.getElementById(ids[0]); el.addEventListener('click', () => {"
                + " const pai = el.parentNode; const a = document.createElement('input'); a.id = ids[1]; a.value = el.textContent;"
                + " const b = document.createElement('input'); b.id = ids[2]; b.value = '0,00';"
                + " pai.replaceChild(a, el); pai.appendChild(b); }); }", List.of(TEXTO_RECOLHEDOR, INPUT_RECOLHEDOR, INPUT_BASE));
    }

    @Test
    void clicaNoTextoDoRecolhedorEEditaSemTocarEmAlterarSelecionados() {
        var aba = chrome.fixture(COPIADA);
        abreCampoAoClicarNoTexto(aba);
        gravarCliques(aba, TEXTO_RECOLHEDOR);
        new DeducaoIncdhPage(aba.navegador()).editarRecolhedor("11222333000181", new BigDecimal("812.00"));
        assertEquals("11222333000181", aba.navegador().valor("incdh.deducao.recolhedor"));
        assertEquals("812,00", aba.navegador().valor("incdh.deducao.base"));
        assertEquals(List.of(TEXTO_RECOLHEDOR), cliques(aba));
    }

    @Test
    void semLinhaNaListaClicaNoIncluirEEdita() {
        var aba = chrome.fixture(COPIADA);
        // Sem a linha copiada: a lista não tem linha. O Incluir (simulado) abre a linha em edição.
        aba.pagina().evaluate("(ids) => { document.getElementById(ids[0]).parentNode.removeChild(document.getElementById(ids[1])); }",
                List.of(TEXTO_RECOLHEDOR, TEXTO_RECOLHEDOR));
        aba.pagina().evaluate("(ids) => { document.getElementById(ids[0]).addEventListener('click', () => {"
                + " const a = document.createElement('input'); a.id = ids[1]; a.value = '';"
                + " const b = document.createElement('input'); b.id = ids[2]; b.value = '0,00';"
                + " document.body.appendChild(a); document.body.appendChild(b); }); }",
                List.of(INCLUIR, INPUT_RECOLHEDOR, INPUT_BASE));
        gravarCliques(aba, INCLUIR);
        new DeducaoIncdhPage(aba.navegador()).editarRecolhedor("11222333000181", new BigDecimal("812.00"));
        assertEquals("11222333000181", aba.navegador().valor("incdh.deducao.recolhedor"));
        assertEquals(List.of(INCLUIR), cliques(aba));
    }

    @Test
    void paraSeOCampoNaoEntraEmEdicao() {
        var aba = chrome.fixture(COPIADA);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DeducaoIncdhPage(aba.navegador()).editarRecolhedor("11222333000181", new BigDecimal("812.00")));
        assertTrue(e.getMessage().contains("Recolhedor"), e.getMessage());
        assertTrue(e.getMessage().contains("não entrou em edição"), e.getMessage());
    }
}
