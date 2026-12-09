package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Troca de UG: a página salva (mudar_ug.html) prova os seletores; a página sintética prova o menu e o clique. */
class TrocarUgPageTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoes());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) chrome.close();
    }

    /** O submenu só aparece com o mouse em cima (CSS :hover, como o superfish); o botão conta os cliques. */
    static String pagina(boolean comMenu, boolean trocaFunciona, String rotuloDoBotao) {
        return pagina(comMenu, trocaFunciona, rotuloDoBotao, null);
    }

    /** {@code mensagemAoClicar}: texto que o SIAFI mostra no bloco de mensagens JSF depois do Confirmar Alteração. */
    static String pagina(boolean comMenu, boolean trocaFunciona, String rotuloDoBotao, String mensagemAoClicar) {
        return "<style>.sub{display:none} li.menu:hover .sub{display:block}</style>"
                + "<div id='infoUser'><div class='UG'><div class='textUG'>Código da UG:<span id='ug'>160900</span></div></div></div>"
                + (comMenu ? "<div id='horizontalMenu'><ul><li class='menu'><a class='sf-with-ul'>Configurar Acesso</a>"
                + "<ul class='sub'><li><a href='#' onclick=\"document.getElementById('formTrocaDeUg').style.display='block';return false\">Trocar UG</a></li></ul></li></ul></div>" : "")
                + "<form id='formTrocaDeUg' style='display:none' onsubmit='return false'>"
                + "<select id='formTrocaDeUg:selectCodUG'><option value='160900' selected>160900</option>"
                + "<option value='160900' selected>160900</option><option value='167900'>167900</option></select>"
                + "<input id='formTrocaDeUg:btnConfirmarAlteracao' type='button' value='" + rotuloDoBotao + "' "
                + "onclick=\"window.cliques=(window.cliques||0)+1;"
                + (trocaFunciona ? "document.getElementById('ug').textContent=document.getElementById('formTrocaDeUg:selectCodUG').value;" : "")
                + (mensagemAoClicar == null ? "" : "document.getElementById('mensagens').innerHTML="
                + "'<span class=&quot;rich-messages-label&quot;>" + mensagemAoClicar + "</span>';")
                + "\"></form>" + "<div id='mensagens'></div>";
    }

    static NavegadorDeTeste.Aba aba(String html) {
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoes());
    }

    static Object cliques(NavegadorDeTeste.Aba a) {
        return a.pagina().evaluate("window.cliques || 0");
    }

    @Test
    void lePeloHtmlSalvoAUgAtualEAsUgsSemRepetirAAtual() {
        NavegadorDeTeste.Aba a = chrome.fixture("mudar_ug.html");
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        assertEquals("160900", tela.lerUgAtual());
        assertEquals(List.of("160900", "167900"), tela.ugsDisponiveis());
    }

    @Test
    void abrirPassaOMouseNoMenuEMostraOFormulario() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        assertTrue(a.navegador().aparece("trocaug.select"));
        assertEquals(List.of("160900", "167900"), tela.ugsDisponiveis());
    }

    @Test
    void trocarParaSelecionaEClicaConfirmarUmaSoVez() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        tela.trocarPara("167900");
        assertEquals(1, ((Number) cliques(a)).intValue());
        assertEquals("167900", tela.lerUgAtual());
    }

    @Test
    void trocarParaUgForaDaListaParaAntesDeClicar() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela.trocarPara("999999"));
        assertEquals(0, ((Number) cliques(a)).intValue());
        assertFalse(e.getMessage().matches("(?s).*\\d{6}.*"), e.getMessage());
    }

    @Test
    void trocarParaComFormatoInvalidoParaSemTocarNaTela() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        assertThrows(ParadaNoSiafiException.class, () -> tela.trocarPara("16"));
        assertEquals(0, ((Number) cliques(a)).intValue());
    }

    @Test
    void abrirSemMenuParaComMensagemSemNumeroDeUg() {
        NavegadorDeTeste.Aba a = aba(pagina(false, true, "Confirmar Alteração"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, tela::abrir);
        assertFalse(e.getMessage().matches("(?s).*\\d{6}.*"), e.getMessage());
    }

    @Test
    void ugAtualSemCabecalhoDevolveVazio() {
        NavegadorDeTeste.Aba a = aba("<div>sem cabecalho</div>");
        assertEquals("", new TrocarUgPage(a.navegador()).lerUgAtual());
    }

    @Test
    void botaoComRotuloProibidoNaoEClicado() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Registrar"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        assertThrows(ParadaNoSiafiException.class, () -> tela.trocarPara("167900"));
        assertEquals(0, ((Number) cliques(a)).intValue());
    }

    @Test
    void botaoComOutroRotuloQueNaoConfirmarAlteracaoNaoEClicado() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Excluir acesso"));
        TrocarUgPage tela = new TrocarUgPage(a.navegador());
        tela.abrir();
        assertThrows(ParadaNoSiafiException.class, () -> tela.trocarPara("167900"));
        assertEquals(0, ((Number) cliques(a)).intValue());
    }
}
