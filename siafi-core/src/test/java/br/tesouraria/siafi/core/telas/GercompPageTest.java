package br.tesouraria.siafi.core.telas;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_gercomp.py (e os casos de abrir_np de test_documento_habil.py). */
class GercompPageTest {
    private static final GercompPage.Filtros FILTROS = new GercompPage.Filtros("REALIZADO", "DEDUCAO",
            "FAVORECIDO_RECOLHEDOR", LocalDate.of(2026, 9, 1), LocalDate.of(2027, 11, 30),
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 22));
    private static final Duration CURTO = Duration.ofMillis(800);

    private static NavegadorDeTeste chrome;
    private static HttpServer servidor;

    @BeforeAll
    static void abrir() throws IOException {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoes());
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.setExecutor(Executors.newCachedThreadPool());
        // Como o A4J do SIAFI: a resposta chega depois (300 ms).
        servidor.createContext("/ajax", troca -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] corpo = "ok".getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.createContext("/filtros", troca -> {
            byte[] corpo = FILTROS_COM_AJAX.getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        servidor.start();
    }

    @AfterAll
    static void fechar() {
        if (servidor != null) {
            servidor.stop(0);
        }
        if (chrome != null) {
            chrome.close();
        }
    }

    private static NavegadorDeTeste.Aba html(String html) {
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoes());
    }

    private static NavegadorDeTeste.Aba htmlCurto(String html) throws IOException {
        Path arquivo = Files.createTempFile("gercomp", ".html");
        Files.writeString(arquivo, html, StandardCharsets.UTF_8);
        return chrome.abrir(arquivo, null, CURTO);
    }

    private static String valor(NavegadorDeTeste.Aba aba, String id) {
        return aba.pagina().locator("[id='" + id + "']").inputValue();
    }

    @Test
    void seletoresDoGercompNoArquivoDaTela() {
        Seletores sel = Seletores.padrao();
        for (String chave : List.of("menu.comando", "menu.botao_ir", "gercomp.botao_pesquisar", "gercomp.combo_status",
                "gercomp.combo_tipoCompromisso", "gercomp.combo_agrupamento", "gercomp.data_pagamento_de",
                "gercomp.data_pagamento_ate", "gercomp.data_vencimento_de", "gercomp.data_vencimento_ate",
                "gercomp.paginacao", "gercomp.link_np", "gercomp.celula_cnpj", "gercomp.celula_valor",
                "gercomp.pagina_primeira", "gercomp.pagina_proxima", "siafi.mensagem")) {
            assertTrue(sel.chaves().contains(chave), chave);
        }
    }

    @Test
    void preencherFiltros() {
        var aba = chrome.fixture("gercomp-preenchido.html");
        new GercompPage(aba.navegador()).preencherFiltros(FILTROS);
        assertEquals("REALIZADO", valor(aba, "formComp:combo_status"));
        assertEquals("DEDUCAO", valor(aba, "formComp:combo_tipoCompromisso"));
        assertEquals("FAVORECIDO_RECOLHEDOR", valor(aba, "formComp:combo_agrupamento"));
        assertEquals("01/09/2026", valor(aba, "formComp:dataInicialPagamento_calendarInputDate"));
        assertEquals("30/11/2027", valor(aba, "formComp:dataFinalPagamento_calendarInputDate"));
        assertEquals("01/10/2026", valor(aba, "formComp:dataInicialVencimento_calendarInputDate"));
        assertEquals("22/10/2026", valor(aba, "formComp:dataFinalVencimento_calendarInputDate"));
    }

    @Test
    void lerPaginaAtualDaTelaSalva() {
        var aba = chrome.fixture("gercomp-resultado.html");
        List<GercompPage.LinhaGercomp> linhas = new GercompPage(aba.navegador()).lerPaginaAtual();
        assertEquals(10, linhas.size());
        assertEquals(new GercompPage.LinhaGercomp(552, 2026, "99000004000100", 8853, 1, 0), linhas.get(0));
    }

    @Test
    void resultadoVazioPara() {
        var aba = html("<html><body>nada aqui</body></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).lerPaginaAtual());
        assertTrue(e.getMessage().contains("nenhuma linha"), e.getMessage());
    }

    private static final String BOTAO = "<input type=\"button\" id=\"formComp:botao_pesquisar\" onclick=\"%s\">";

    @Test
    void pesquisarCliqueEEsperaATabela() {
        String js = "setTimeout(()=>{document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\'></table>')},150)";
        var aba = html(BOTAO.formatted(js));
        new GercompPage(aba.navegador()).pesquisar();
        assertEquals(1, aba.pagina().locator("[id='formComp:tabelaResultadoPesquisa']").count());
    }

    @Test
    void pesquisarComMensagemDeErroPara() {
        String js = "document.body.insertAdjacentHTML('beforeend','<div id=\\'mensagens\\'><span class=\\'rich-messages-label\\'>"
                + "Periodo invalido</span></div>')";
        var aba = html(BOTAO.formatted(js));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).pesquisar());
        assertTrue(e.getMessage().contains("Periodo invalido"), e.getMessage());
    }

    @Test
    void pesquisarSemRespostaPara() throws IOException {
        var aba = htmlCurto(BOTAO.formatted(""));
        assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).pesquisar());
    }

    @Test
    void irParaGercompDigitaOComando() {
        var aba = html("<input id=\"frmMenu:acessoRapido\">"
                + "<input type=\"button\" id=\"frmMenu:botaoAcessoRapidoVerificaTipoTransacao\" "
                + "onclick=\"window.cliques=(window.cliques||0)+1;document.body.insertAdjacentHTML('beforeend',"
                + "'<input id=\\'formComp:botao_pesquisar\\'>')\">");
        new GercompPage(aba.navegador()).irPara();
        assertEquals("gercomp", valor(aba, "frmMenu:acessoRapido"));
        assertEquals(1, ((Number) aba.pagina().evaluate("window.cliques")).intValue());
    }

    @Test
    void irParaSemCampoDeComandoParaRapidoComMensagemDeVoltarATelaInicial() {
        var aba = html("<p>outra tela do SIAFI</p>");
        long inicio = System.nanoTime();
        ParadaNoSiafiException parou = assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).irPara());
        assertTrue(Duration.ofNanos(System.nanoTime() - inicio).toSeconds() < 5, "falha rápida");
        assertTrue(parou.onde().contains("tela inicial") && parou.onde().contains("Continuar"), parou.onde());
        assertFalse(parou.onde().contains("o que já foi lido está guardado"), "numa primeira execução nada foi lido: " + parou.onde());
    }

    @Test
    void totalDePaginas() {
        var aba = chrome.fixture("gercomp-resultado.html");
        assertEquals(3, new GercompPage(aba.navegador()).totalDePaginas());
    }

    @Test
    void lerPaginaAtualTrazPaginaEPosicao() {
        var aba = chrome.fixture("gercomp-resultado.html");
        var tela = new GercompPage(aba.navegador());
        List<GercompPage.LinhaGercomp> linhas = tela.lerPaginaAtual();
        assertEquals(List.of(1, 1, 1, 1, 1, 1, 1, 1, 1, 1), linhas.stream().map(GercompPage.LinhaGercomp::pagina).toList());
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), linhas.stream().map(GercompPage.LinhaGercomp::indice).toList());
        assertEquals(1, tela.paginaAtual());
    }

    @Test
    void semPaginadorContaComoUmaPagina() throws IOException {
        var aba = htmlCurto("<html><body>sem paginador</body></html>");
        assertEquals(1, new GercompPage(aba.navegador()).totalDePaginas());
    }

    @Test
    void pesquisarEsperaATabelaNovaENaoAAntiga() {
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort() + "/ajax";
        String js = "fetch('" + url + "').then(()=>{document.getElementById('formComp:tabelaResultadoPesquisa').remove();"
                + "document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\' data-novo=\\'1\\'></table>')})";
        var aba = html("<table id=\"formComp:tabelaResultadoPesquisa\"></table>" + BOTAO.formatted(js));
        aba.pagina().route(url, rota -> rota.resume());
        new GercompPage(aba.navegador()).pesquisar();
        assertEquals(1, aba.pagina().locator("[data-novo]").count());
    }

    @Test
    void preencherFiltrosParaSeUmValorNaoFicou() {
        String datas = "<input id=\"formComp:dataFinalPagamento_calendarInputDate\">"
                + "<input id=\"formComp:dataInicialVencimento_calendarInputDate\">"
                + "<input id=\"formComp:dataFinalVencimento_calendarInputDate\">";
        var aba = html("<select id=\"formComp:combo_status\"><option value=\"REALIZADO\">R</option></select>"
                + "<select id=\"formComp:combo_tipoCompromisso\"><option value=\"DEDUCAO\">D</option></select>"
                + "<select id=\"formComp:combo_agrupamento\"><option value=\"FAVORECIDO_RECOLHEDOR\">F</option></select>"
                + "<input id=\"formComp:dataInicialPagamento_calendarInputDate\" oninput=\"this.value=''\">" + datas);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).preencherFiltros(FILTROS));
        assertTrue(e.getMessage().contains("não ficou"), e.getMessage());
    }

    /** Três páginas de uma NP cada (552, 553, 554); o botão troca a página 100 ms depois, como o A4J. */
    private static final String PAGINADO = """
            <table id="formComp:dataScrollerCima_table"><tbody><tr>
              <td onclick="mover('first')">primeira</td>
              <td onclick="mover('next')">proxima</td>
              <td id="txt">página 1 de 3</td>
            </tr></tbody></table>
            <table><tbody id="lista"></tbody></table>
            <script>
              window.pg = 1; window.aberto = null;
              const nps = {1: 552, 2: 553, 3: 554};
              function mostrar() {
                document.getElementById('txt').textContent = 'página ' + window.pg + ' de 3';
                const np = nps[window.pg];
                document.getElementById('lista').innerHTML = '<tr>'
                  + '<td><a id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:linkNumeroDocHabil" '
                  + 'onclick="window.aberto=' + np + '">160777/2026NP000' + np + '</a></td>'
                  + '<td><span id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:txtFavorecidoRecolhedor">99000004000100</span></td>'
                  + '<td><span id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:txtValor">88,53</span></td></tr>';
              }
              function mover(onde) {
                if (window.travado) return;
                setTimeout(() => { window.pg = onde === 'first' ? 1 : Math.min(3, window.pg + 1); mostrar(); }, 100);
              }
              mostrar();
            </script>
            """;

    @Test
    void lerTodasAsPaginas() {
        var aba = html(PAGINADO);
        List<GercompPage.LinhaGercomp> linhas = new GercompPage(aba.navegador()).lerLinhas();
        assertEquals(List.of(List.of(552, 1, 0), List.of(553, 2, 0), List.of(554, 3, 0)),
                linhas.stream().map(l -> List.of(l.np(), l.pagina(), l.indice())).toList());
    }

    @Test
    void irParaPaginaVaiEVolta() {
        var aba = html(PAGINADO);
        var tela = new GercompPage(aba.navegador());
        tela.irParaPagina(3);
        assertEquals(3, tela.paginaAtual());
        tela.irParaPagina(1);
        assertEquals(1, tela.paginaAtual());
    }

    @Test
    void paginaQueNaoMudaPara() {
        var aba = html(PAGINADO);
        aba.pagina().evaluate("window.travado = true");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new GercompPage(aba.navegador()).irParaPagina(2, Duration.ofMillis(400)));
        assertTrue(e.getMessage().contains("página"), e.getMessage());
    }

    @Test
    void abrirNpVaiParaAPaginaDaNp() {
        var aba = html(PAGINADO);
        // Depois do clique espera o botão Retornar, que a página falsa não tem.
        assertThrows(ParadaNoSiafiException.class,
                () -> new GercompPage(aba.navegador()).abrirNp(0, 553, 2026, 2, Duration.ofMillis(800)));
        assertEquals(553, ((Number) aba.pagina().evaluate("window.aberto")).intValue());
    }

    @Test
    void abrirNpCliqueOLinkDoIndice() {
        StringBuilder links = new StringBuilder("<table><tbody>");
        for (int i = 0; i < 2; i++) {
            links.append("<tr><td><a id=\"formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:").append(i)
                    .append(":linkNumeroDocHabil\" onclick=\"window.aberto=").append(i)
                    .append(";document.body.insertAdjacentHTML('beforeend','<input id=\\'form_manterDocumentoHabil:btnRetornarConsulta\\'>')\">")
                    .append("160777/2026NP00055").append(i).append("</a></td></tr>");
        }
        var aba = html(links.append("</tbody></table>").toString());
        new GercompPage(aba.navegador()).abrirNp(1, 551, 2026, 1);
        assertEquals(1, ((Number) aba.pagina().evaluate("window.aberto")).intValue());
    }

    @Test
    void abrirNpInexistentePara() throws IOException {
        var aba = htmlCurto("<html></html>");
        assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).abrirNp(0, 1, 2026, 1));
    }

    @Test
    void abrirNpParaSeAListaMudouDeOrdem() {
        var aba = html("<table><tbody><tr><td><a id=\"formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:linkNumeroDocHabil\" "
                + "onclick=\"window.aberto=0\">160777/2026NP000552</a></td></tr></tbody></table>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new GercompPage(aba.navegador()).abrirNp(0, 999, 2026, 1));
        assertTrue(e.getMessage().contains("lista"), e.getMessage());
        assertEquals(null, aba.pagina().evaluate("window.aberto"));
    }

    private static final String FILTROS_COM_AJAX = """
            <html><body>
            <select id="formComp:combo_status" onchange="ajax()"><option value=""></option><option value="REALIZADO">R</option></select>
            <select id="formComp:combo_tipoCompromisso"><option value=""></option><option value="DEDUCAO">D</option></select>
            <select id="formComp:combo_agrupamento" onchange="ajax()"><option value=""></option><option value="FAVORECIDO_RECOLHEDOR">F</option></select>
            <input id="formComp:dataInicialPagamento_calendarInputDate"><input id="formComp:dataFinalPagamento_calendarInputDate">
            <input id="formComp:dataInicialVencimento_calendarInputDate"><input id="formComp:dataFinalVencimento_calendarInputDate">
            <script>
              // Como o A4J do SIAFI: a resposta chega depois e redesenha a tela, apagando o Tipo do Compromisso.
              function ajax() { fetch('/ajax').then(() => { document.getElementById('formComp:combo_tipoCompromisso').value = ''; }); }
            </script></body></html>
            """;

    @Test
    void preencherFiltrosEsperaOAjaxDeStatusEAgrupamento() {
        String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        var aba = html("");
        aba.pagina().route(base + "/**", rota -> rota.resume());
        aba.pagina().navigate(base + "/filtros");
        new GercompPage(aba.navegador()).preencherFiltros(FILTROS);
        aba.pagina().waitForTimeout(700); // se algum redesenho tardio ainda vier, ele apaga o Tipo agora
        assertEquals("DEDUCAO", valor(aba, "formComp:combo_tipoCompromisso"));
        assertEquals("REALIZADO", valor(aba, "formComp:combo_status"));
        assertEquals("30/11/2027", valor(aba, "formComp:dataFinalPagamento_calendarInputDate"));
    }

    @Test
    void irParaGercompComATelaEscondidaParaComOrientacao() throws IOException {
        var aba = htmlCurto("<input id=\"frmMenu:acessoRapido\">"
                + "<input type=\"button\" id=\"frmMenu:botaoAcessoRapidoVerificaTipoTransacao\">"
                + "<div style=\"display:none\"><input type=\"button\" id=\"formComp:botao_pesquisar\"></div>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new GercompPage(aba.navegador()).irPara());
        assertTrue(e.getMessage().contains("Retornar"), e.getMessage());
    }
}
