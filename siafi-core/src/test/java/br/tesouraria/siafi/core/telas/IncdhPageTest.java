package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_incdh.py (Copiar de, Dados Básicos e Dados de Pagamento da NP de recolhimento). */
class IncdhPageTest {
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

    private static final String MENU = "<input id=\"frmMenu:acessoRapido\">"
            + "<button id=\"frmMenu:botaoAcessoRapidoVerificaTipoTransacao\">ir</button>";
    private static final String PAGAMENTO = "incdh-dados-pgt-imposto.html";
    private static final LocalDate VENC = LocalDate.of(2026, 10, 20);

    private static NavegadorDeTeste.Aba html(String html) {
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoesDarf());
    }

    private static IncdhPage tela(NavegadorDeTeste.Aba aba) {
        return new IncdhPage(aba.navegador());
    }

    private static String msg(ParadaNoSiafiException e) {
        return e.getMessage();
    }

    @Test
    void incdhComRascunhoAbertoParaComOrientacao() {
        var aba = html(MENU + "<input id=\"form_manterDocumentoHabil:codigoTipoDocHabil_input\" value=\"NP\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirIncdhLimpo());
        assertTrue(msg(e).contains("rascunho aberto"), msg(e));
        assertTrue(msg(e).contains("Descarte-o à mão"), msg(e));
        assertTrue(e.semEfeito(), "nada foi escrito: o usuário descarta e roda de novo");
    }

    @Test
    void incdhLimpoAbre() {
        var aba = html(MENU + "<input id=\"form_manterDocumentoHabil:codigoTipoDocHabil_input\">");
        tela(aba).abrirIncdhLimpo();
        assertEquals("incdh", aba.pagina().locator("[id='frmMenu:acessoRapido']").inputValue());
    }

    @Test
    void copiarDeDigitaNpEONumero() {
        var aba = chrome.fixture("incdh-01-inicial.html");
        tela(aba).copiarDe(2026, 555);
        assertTrue(aba.pagina().url().endsWith("incdh-02-basicos.html"), aba.pagina().url());
        assertTrue(String.valueOf(aba.pagina().evaluate("window.name")).endsWith("|Copiar de|Confirmar"));
    }

    private static NavegadorDeTeste.Aba painelComAno(String ano) {
        return html("<input id=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"" + ano + "\">");
    }

    private static String anoNaTela(NavegadorDeTeste.Aba aba) {
        return aba.pagina().locator("[id='form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input']").inputValue();
    }

    @Test
    void anoDoCopiarDeSoEDigitadoParaOrigemDoExercicioAnterior() {
        var virada = painelComAno("2027");
        assertTrue(tela(virada).informarAnoCopiarDe(2026));
        assertEquals("2026", anoNaTela(virada));

        assertFalse(tela(painelComAno("2026")).informarAnoCopiarDe(2026), "já está no ano certo: não digita");
    }

    @Test
    void anoDoCopiarDeComOutraDiferencaParaSemDigitar() {
        for (String ano : new String[]{"2025", "2028", ""}) {
            var aba = painelComAno(ano);
            ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).informarAnoCopiarDe(2026), ano);
            assertTrue(msg(e).contains("2026"), msg(e));
            assertEquals(ano, anoNaTela(aba));
        }
    }

    @Test
    void anoDoCopiarDeQueOSiafiNaoGuardaPara() {
        var aba = html("<input id=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"2027\""
                + " oninput=\"this.value='2027'\">");
        assertThrows(ParadaNoSiafiException.class, () -> tela(aba).informarAnoCopiarDe(2026));
    }

    @Test
    void copiaComLinhaDeOrigemPara() {
        var com = chrome.fixture("incdh-02c-basicos-preenchidos.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(com).conferirSemLinhaDeOrigem());
        assertTrue(msg(e).contains("trouxe 1 linha"), msg(e));
        tela(chrome.fixture("incdh-02-basicos.html")).conferirSemLinhaDeOrigem();
    }

    @Test
    void basicosPreenchePelaCadeiaDeTelas() {
        // A tela salva 02c mostra a linha confirmada como "TESTE": é o DOC N desta tela fictícia.
        // A 02c salvou a mensagem ER0272 (Valor do Documento ≠ soma das origens) do SIAFI real; tira-a para seguir a cadeia.
        var aba = chrome.abrir(Path.of("docs", "telas-siafi", "incdh-02-basicos.html"),
                "addEventListener('DOMContentLoaded', () => document.querySelectorAll('#mensagens').forEach(e => e.remove()))",
                Duration.ofSeconds(3));
        tela(aba).preencherBasicos("OBS DE TESTE", VENC, LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 13),
                "TESTE", 11102);
        assertTrue(aba.pagina().url().endsWith("incdh-02c-basicos-preenchidos.html"), aba.pagina().url());
        assertTrue(String.valueOf(aba.pagina().evaluate("window.name"))
                .endsWith("|Incluir|Confirmar|Confirmar Dados Básicos"));
        assertEquals("20/10/2026", aba.pagina().locator("[id='form_manterDocumentoHabil:dataVencimento_calendarInputDate']").inputValue());
        assertEquals("14/10/2026", aba.pagina().locator("[id='form_manterDocumentoHabil:dataAteste_calendarInputDate']").inputValue());
        assertEquals("OBS DE TESTE", aba.pagina().locator("[id='form_manterDocumentoHabil:observacao']").inputValue());
    }

    @Test
    void basicosRespeitaOLimiteDe17DigitosDoDocN() {
        var aba = chrome.fixture("incdh-02-basicos.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencherBasicos("x", VENC,
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 13), "1".repeat(18), 100));
        assertTrue(msg(e).contains("aceita 17"), msg(e));
    }

    @Test
    void observacaoAcimaDoLimiteParaAntesDeTocarNaTela() {
        var aba = chrome.fixture("incdh-02-basicos.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencherBasicos("x".repeat(469), VENC,
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 13), "1".repeat(17), 100));
        assertTrue(msg(e).contains("468"), msg(e));
        assertTrue(aba.pagina().url().endsWith("incdh-02-basicos.html"), "não clicou em nada");
    }

    @Test
    void valorDoDocumentoLidoConfere() {
        assertEquals(11102, tela(chrome.fixture("incdh-02c-basicos-preenchidos.html")).lerValorDocumento());
        var aba = html("<span id=\"form_manterDocumentoHabil:valorPrincipalDocumento_output\">17.010,39</span>");
        assertEquals(1701039, tela(aba).lerValorDocumento());
    }

    @Test
    void valorDoDocumentoForaDoFormatoParaSemMostrarOValor() {
        var aba = html("<span id=\"form_manterDocumentoHabil:valorPrincipalDocumento_output\">abc 12</span>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerValorDocumento());
        assertTrue(msg(e).contains("formato inesperado"), msg(e));
        assertTrue(msg(e).contains("XXX 99"), msg(e));
    }

    @Test
    void ugEmitenteLidaDaTela() {
        assertEquals("160777", tela(chrome.fixture(PAGAMENTO)).lerUgEmitente());
        var aba = html("<span id=\"form_manterDocumentoHabil:ugEmitente_output\">12</span>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerUgEmitente());
        assertTrue(msg(e).contains("formato inesperado"), msg(e));
    }

    /** A tela salva tem o A4J real no Confirmar; aqui ele só atualiza o total, como o SIAFI faria. */
    private static NavegadorDeTeste.Aba pagamentoSimulado(String soma) {
        var aba = chrome.fixture(PAGAMENTO);
        aba.pagina().evaluate("soma => { const b = document.querySelector("
                + "'[id$=\"dadosPagto_tabela_recolhimentos_painel_confirmar\"]');"
                + " b.onclick = () => { document.querySelector('[id$=\"soma_valor_recolhimento\"]').textContent = soma;"
                + " return false; }; }", soma);
        return aba;
    }

    @Test
    void pagamentoPreencheEConfereOTotal() {
        var aba = pagamentoSimulado("17.010,39");
        List<String> avisos = tela(aba).preencherDadosPagamento("160777", 1701039, VENC);
        assertEquals(List.of(), avisos);
        assertEquals("160777", aba.pagina().locator("[id$=':dadosPagto_tabela_recolhimentos_recolhedor_input']").inputValue());
        assertEquals("1701039", aba.pagina().locator("[id$=':dadosPagto_tabela_recolhimentos_valor_recolhimento_input']")
                .inputValue().replaceAll("\\D", ""));
    }

    @Test
    void pagamentoComDataDiferenteDoVencimentoAvisaENaoPara() {
        var aba = pagamentoSimulado("17.010,39");
        List<String> avisos = tela(aba).preencherDadosPagamento("160777", 1701039, VENC.plusDays(1));
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("20/10/2026"), avisos.get(0));
    }

    @Test
    void pagamentoComMultaDiferenteDeZeroPara() {
        var aba = pagamentoSimulado("17.010,39");
        aba.pagina().evaluate("document.querySelector('[id$=\"recolhimentos_multa_input\"]').value = '1,00'");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencherDadosPagamento("160777", 1701039, VENC));
        assertTrue(msg(e).contains("Multa diferente de 0,00"), msg(e));
    }

    @Test
    void pagamentoComTotalDiferentePara() {
        var aba = pagamentoSimulado("1,00");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencherDadosPagamento("160777", 1701039, VENC));
        assertTrue(msg(e).contains("não bate"), msg(e));
    }

    @Test
    void mensagemDoSiafiDepoisDoConfirmarPara() {
        var aba = pagamentoSimulado("17.010,39");
        aba.pagina().evaluate("() => { document.body.insertAdjacentHTML('beforeend', '<div id=\"mensagens\"><span "
                + "class=\"rich-messages-label\">(ER0287) Data de Vencimento obrigatória</span></div>'); }");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).preencherDadosPagamento("160777", 1701039, VENC));
        assertTrue(msg(e).contains("ER0287"), msg(e));
    }

    @Test
    void abaDadosDePagamentoCliqueEEsperaATela() {
        var aba = html("<input type=\"button\" value=\"Dados de Pagamento\" id=\"form_manterDocumentoHabil:abaDadosPagRecId\" "
                + "onclick=\"document.body.insertAdjacentHTML('beforeend','<input id=\\'form_manterDocumentoHabil:dataPrevistaPagamento_calendarInputDate\\'>')\">");
        tela(aba).abrirAbaPagamento();
        assertEquals(1, aba.pagina().locator("[id='form_manterDocumentoHabil:dataPrevistaPagamento_calendarInputDate']").count());
    }

    @Test
    void abaDadosDePagamentoJaAbertaNaoEClicada() {
        var aba = html("<input type=\"button\" value=\"Dados de Pagamento\" disabled id=\"form_manterDocumentoHabil:abaDadosPagRecId\" "
                + "onclick=\"window.cliques=(window.cliques||0)+1\">"
                + "<input id=\"form_manterDocumentoHabil:dataPrevistaPagamento_calendarInputDate\">");
        tela(aba).abrirAbaPagamento();
        assertFalse(aba.pagina().evaluate("window.cliques") != null);
    }

    @Test
    void abaDadosDePagamentoComAvisoDoSiafiPara() {
        var aba = html("<div id=\"mensagens\"></div><input type=\"button\" value=\"Dados de Pagamento\" "
                + "id=\"form_manterDocumentoHabil:abaDadosPagRecId\" onclick=\"document.getElementById('mensagens').innerHTML = "
                + "'<span class=rich-messages-label>(AT0048) Existem dados nao confirmados</span>'\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirAbaPagamento());
        assertTrue(msg(e).contains("AT0048"), msg(e));
    }

    @Test
    void tipoDeDocumentoJaNpNaoEDigitado() {
        var aba = html(MENU + "<input id=\"form_manterDocumentoHabil:codigoTipoDocHabil_input\" value=\"NP\" readonly>");
        // O campo nem aceitaria digitação: se a ferramenta tentasse digitar, pararia.
        assertEquals("NP", tela(aba).informarTipoDocumento("NP"));
    }
}
