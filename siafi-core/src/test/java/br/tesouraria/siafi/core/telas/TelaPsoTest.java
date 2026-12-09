package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_pso.py (Principal Sem Orçamento: situações de recolhimento de DARF). */
class TelaPsoTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoesDarf());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static final String F = "form_manterDocumentoHabil:";

    /** A tela real salva só tem a primeira situação (já registrada); a inclusão de outras é sintética, com os mesmos ids. */
    private static final String SINTETICA = """
            <div id="mensagens"></div>
            <input id="@@F@@abaPrincipalSemOrcamentoId" type="button" value="Principal Sem Orçamento">
            <span id="@@F@@PSO_nome_situacao"></span><span id="@@F@@PSO_codigoSituacao"></span>
            <input id="@@F@@campo_situacao_input"><input type="button" value="Confirmar" id="@@F@@botao_ConfirmarSituacao" onclick="
              document.getElementById('@@F@@PSO_codigoSituacao').textContent = document.getElementById('@@F@@campo_situacao_input').value;
              document.getElementById('@@F@@PSO_nome_situacao').textContent = '@@NOME@@';">
            <span id="@@F@@panel_PSO_principal"><div id="itens"></div></span>
            <input type="button" value="Incluir" id="@@F@@lista_PSO_painel_incluir" onclick="novoItem()">
            <input type="button" value="Confirmar" id="@@F@@lista_PSO_painel_confirmar" onclick="confirmarItem(); @@CONFIRMAR@@">
            <span id="@@F@@collapseTotaisPSO_valor_total">0,00</span>
            <input type="button" value="Limpar Tela" id="@@F@@botoes_situacao_PSO_btn_limpar_tela" onclick="document.getElementById('modal').style.display='block'">
            <div id="modal" style="display:none"><input type="button" value="Confirmar" id="@@F@@modal_limpar_tela_pso_confirmar" onclick="document.body.dataset.limpou='sim'"></div>
            <script>
            let n = 0;
            function novoItem() {
              document.getElementById('itens').insertAdjacentHTML('beforeend', `<div id="@@F@@lista_PSO:${n}:painel_collapse_PSO">
               <input id="@@F@@lista_PSO:${n}:item_pso_fonte_recurso_input">
               <select id="@@F@@lista_PSO:${n}:item_pso_categoria_gasto"><option></option>@@OPCOES@@</select>
               <input id="@@F@@lista_PSO:${n}:PSO_item_campoInscricaoA_input_darf_input">
               <input id="@@F@@lista_PSO:${n}:PSO_item_valor_item_input" value="0,00"></div>`);
            }
            function confirmarItem() {   // a linha vira texto, como no SIAFI real
              const p = document.getElementById('@@F@@lista_PSO:' + n + ':painel_collapse_PSO');
              const v = id => p.querySelector('[id$="' + id + '"]').value;
              const codigo = v(':PSO_item_campoInscricaoA_input_darf_input'), valor = v(':PSO_item_valor_item_input');
              p.innerHTML = `<span>Código ${codigo}</span> <span>Valor ${valor}</span>`;
              n++;
            }
            novoItem();
            </script>
            """;

    private static NavegadorDeTeste.Aba tela(String nome, String aoConfirmar, String opcoes) {
        String html = SINTETICA.replace("@@F@@", F).replace("@@NOME@@", nome).replace("@@CONFIRMAR@@", aoConfirmar)
                .replace("@@OPCOES@@", opcoes);
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoesDarf());
    }

    private static NavegadorDeTeste.Aba tela() {
        return tela(PrincipalSemOrcamentoPage.NOME_SITUACAO_DARF, "document.body.dataset.confirmou='sim'",
                "<option value=\"A\">A</option><option value=\"P\">P</option>");
    }

    private static PrincipalSemOrcamentoPage pso(NavegadorDeTeste.Aba aba) {
        return new PrincipalSemOrcamentoPage(aba.navegador());
    }

    @Test
    void contarSituacoesDaTelaSalvaE1() {
        assertEquals(1, pso(chrome.fixture("incdh_principal_sem_orcamento.html")).contarSituacoes());
    }

    @Test
    void lerTotalDaTelaSalva() {
        assertEquals(0, pso(chrome.fixture("incdh_principal_sem_orcamento.html")).lerTotal());
    }

    @Test
    void abaJaAbertaNaoClica() {
        var aba = chrome.fixture("incdh_principal_sem_orcamento.html");
        pso(aba).abrirAba();
    }

    @Test
    void informarSituacaoPso060EConfereONome() {
        var aba = tela();
        pso(aba).informarSituacao();
        assertEquals("PSO060", aba.pagina().locator("[id='" + F + "PSO_codigoSituacao']").innerText());
    }

    @Test
    void nomeDaSituacaoDiferenteDePagamentoDarfPara() {
        var aba = tela("OUTRA COISA", "document.body.dataset.confirmou='sim'", "<option value=\"P\">P</option>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> pso(aba).informarSituacao());
        assertTrue(e.getMessage().contains("não é PSO060"), e.getMessage());
    }

    @Test
    void incluirItemPreencheOsCamposConfirmaEOTextoConfere() {
        var aba = tela();
        pso(aba).incluirItem(0, "6147", 940529);
        assertEquals("sim", aba.pagina().evaluate("document.body.dataset.confirmou"));
        assertTrue(pso(aba).itemConfere(0, "6147", 940529));
        assertFalse(pso(aba).itemConfere(0, "6190", 940529));
        assertFalse(pso(aba).itemConfere(0, "6147", 940530));
        String forma = pso(aba).formaDaArea();
        assertTrue(forma.contains("999"), forma);
        assertFalse(forma.contains("6147"), forma);
    }

    @Test
    void segundoItemClicaEmIncluirAntesDePreencher() {
        var aba = tela();
        pso(aba).incluirItem(0, "6147", 940529);
        pso(aba).incluirItem(1, "6190", 750078);
        assertTrue(pso(aba).itemConfere(0, "6147", 940529));
        assertTrue(pso(aba).itemConfere(1, "6190", 750078));
    }

    @Test
    void valorComMilharEConferidoPeloTexto() {
        var aba = tela();
        pso(aba).incluirItem(0, "6147", 1701039);
        assertTrue(pso(aba).itemConfere(0, "6147", 1701039));
    }

    @Test
    void categoriaQueNaoExisteNaListaParaListandoAsOpcoes() {
        var aba = tela(PrincipalSemOrcamentoPage.NOME_SITUACAO_DARF, "document.body.dataset.confirmou='sim'",
                "<option value=\"A\">Ativo</option>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> pso(aba).incluirItem(0, "6147", 100));
        assertTrue(e.getMessage().contains("A opção 'P' não existe na lista"), e.getMessage());
        assertTrue(e.getMessage().contains("A=Ativo"), e.getMessage());
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.confirmou"), "não confirmou nada");
    }

    @Test
    void limparTelaCliqueConfirmarDoModal() {
        var aba = tela();
        pso(aba).limparTela();
        assertEquals("sim", aba.pagina().evaluate("document.body.dataset.limpou"));
    }

    @Test
    void mensagemDoSiafiAposConfirmarPara() {
        var aba = tela(PrincipalSemOrcamentoPage.NOME_SITUACAO_DARF,
                "document.getElementById('mensagens').innerHTML = "
                        + "'<span class=rich-messages-label>(ER0001) Fonte de Recurso inválida</span>'",
                "<option value=\"P\">P</option>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> pso(aba).incluirItem(0, "6147", 100));
        assertTrue(e.getMessage().contains("ER0001"), e.getMessage());
    }

    @Test
    void campoQueAMascaraAlterouParaAntesDeConfirmar() {
        var aba = tela();
        aba.pagina().evaluate("() => { const e = document.querySelector('[id$=\":PSO_item_campoInscricaoA_input_darf_input\"]');"
                + " e.oninput = () => { e.value = e.value.slice(0, 2); }; }");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> pso(aba).incluirItem(0, "6147", 100));
        assertTrue(e.getMessage().contains("formato esperado: 9999; ficou: 99"), e.getMessage());
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.confirmou"));
    }
}
