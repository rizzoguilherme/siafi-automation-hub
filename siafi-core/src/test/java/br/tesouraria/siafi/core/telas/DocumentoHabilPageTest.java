package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Deducao;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.Predoc;
import br.tesouraria.siafi.core.telas.DocumentoHabilPage.PredocLinha;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_documento_habil.py. */
class DocumentoHabilPageTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoes());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static NavegadorDeTeste.Aba html(String html) throws IOException {
        Path arquivo = Files.createTempFile("dh", ".html");
        Files.writeString(arquivo, html, StandardCharsets.UTF_8);
        return chrome.abrir(arquivo, null, Duration.ofSeconds(2));
    }

    private static DocumentoHabilPage tela(NavegadorDeTeste.Aba aba) {
        return new DocumentoHabilPage(aba.navegador());
    }

    private static String mensagem(ParadaNoSiafiException e) {
        return e.getMessage();
    }

    @Test
    void light() {
        var aba = chrome.fixture("gercomp-light-exemplo.html");
        assertEquals(List.of(new Deducao("6190", "99000003000100", 44113, "17099", 0),
                new Deducao("6147", "99000003000100", 32433, "17002", 1)), tela(aba).lerDeducoes());
    }

    @Test
    void cedae() {
        var aba = chrome.fixture("gercomp-cedae-exemplo.html");
        assertEquals(List.of(new Deducao("6190", "99000001000100", 367165, "17028", 0),
                new Deducao("6190", "99000002000100", 257586, "17028", 1)), tela(aba).lerDeducoes());
    }

    @Test
    void semAbaDeducaoPara() throws IOException {
        var aba = html("<html><body>sem dedução</body></html>");
        assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerDeducoes());
    }

    @Test
    void rotuloInesperadoPara() throws IOException {
        String p = "form_manterDocumentoHabil:listaDeducao:0:";
        var aba = html("<span id=\"" + p + "campoInscricaoA_deducao_rotulo\">Outro campo</span>"
                + "<span id=\"" + p + "campoInscricaoA_deducao_output\">1234</span>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerDeducoes());
        assertTrue(mensagem(e).contains("Outro campo"), mensagem(e));
    }

    @Test
    void voltarCliqueRetornarEEsperaALista() throws IOException {
        var aba = html("<input type=\"button\" id=\"form_manterDocumentoHabil:btnRetornarConsulta\" "
                + "onclick=\"document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\'></table>')\">");
        tela(aba).voltar();
        assertEquals(1, aba.pagina().locator("[id='formComp:tabelaResultadoPesquisa']").count());
    }

    private static final String ABA = "form_manterDocumentoHabil:abaDeducaoId";
    private static final String LISTA = "form_manterDocumentoHabil:listaDeducao:0:campoInscricaoA_deducao_output";

    private static String dh(String jsClique, String atributos, String valor) {
        return "<input type=\"button\" id=\"" + ABA + "\" value=\"" + valor + "\" " + atributos
                + " onclick=\"window.cliques=(window.cliques||0)+1;" + jsClique + "\">";
    }

    @Test
    void seletoresDaAbaDeducao() {
        Seletores sel = Seletores.padrao();
        assertTrue(sel.chaves().contains("documento_habil.aba_deducao"));
        assertTrue(sel.chaves().contains("documento_habil.deducao_carregada"));
    }

    @Test
    void abrirAbaDeducaoCliqueEEsperaOPainel() throws IOException {
        String mostrar = "setTimeout(()=>document.body.insertAdjacentHTML('beforeend','<span id=\\'" + LISTA
                + "\\'>6190</span>'),150)";
        var aba = html(dh(mostrar, "", "Dedução"));
        tela(aba).abrirAbaDeducao();
        assertEquals(1, ((Number) aba.pagina().evaluate("window.cliques")).intValue());
        assertEquals(1, aba.pagina().locator("[id='" + LISTA + "']").count());
    }

    @Test
    void abaDeducaoJaSelecionadaNaoEClicada() throws IOException {
        var aba = html(dh("", "disabled", "Dedução") + "<span id=\"" + LISTA + "\">6190</span>");
        tela(aba).abrirAbaDeducao();
        assertNull(aba.pagina().evaluate("window.cliques"));
    }

    @Test
    void abaDeducaoComTextoDiferenteNaoEClicada() throws IOException {
        var aba = html(dh("", "", "Resumo"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirAbaDeducao());
        assertTrue(mensagem(e).contains("Dedução"), mensagem(e));
        assertNull(aba.pagina().evaluate("window.cliques"));
    }

    @Test
    void npSemAAbaDeducaoPara() throws IOException {
        var aba = html("<html><body>sem aba</body></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirAbaDeducao());
        assertTrue(mensagem(e).contains("aba Dedução"), mensagem(e));
    }

    @Test
    void abaDeducaoComMensagemDoSiafiPara() throws IOException {
        String erro = "document.body.insertAdjacentHTML('beforeend','<div id=\\'mensagens\\'><span class=\\'rich-messages-label\\'>"
                + "Sem permissao</span></div>')";
        var aba = html(dh(erro, "", "Dedução"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirAbaDeducao());
        assertTrue(mensagem(e).contains("Sem permissao"), mensagem(e));
    }

    @Test
    void abaDeducaoNaTelaRealSalvaJaEstaAberta() {
        var aba = chrome.fixture("gercomp-cedae-exemplo.html");
        var t = tela(aba);
        t.abrirAbaDeducao(); // no HTML salvo o botão já está selecionado/desabilitado: não clica
        assertEquals(2, t.lerDeducoes().size());
    }

    private static final String DED0 = "form_manterDocumentoHabil:listaDeducao:0:";

    private static String dar(boolean recolhedor) {
        String tabela = recolhedor
                ? "<span id=\"" + DED0 + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText\">99000009000100</span>"
                + "<span id=\"" + DED0 + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_valor_recolhimento_output\">150,00</span>"
                : "";
        return "<span id=\"" + DED0 + "campoInscricaoA_deducao_rotulo\">Código do Município</span>"
                + "<span id=\"" + DED0 + "campoInscricaoA_deducao_output\">7107</span>" + tabela;
    }

    @Test
    void darNaoTemCodigoDeRecolhimento() throws IOException {
        var aba = html(dar(true));
        assertEquals(List.of(new Deducao(null, "99000009000100", 15000)), tela(aba).lerDeducoes());
    }

    @Test
    void darSemTabelaDeRecolhedoresDevolveUmaDeducaoVazia() throws IOException {
        var aba = html(dar(false));
        assertEquals(List.of(new Deducao(null, "", 0)), tela(aba).lerDeducoes());
    }

    private static String deducaoComNatureza(String natureza) {
        return "<span id=\"" + DED0 + "campoInscricaoA_deducao_rotulo\">Código de Recolhimento DARF</span>"
                + "<span id=\"" + DED0 + "campoInscricaoA_deducao_output\">6190</span>"
                + "<span id=\"" + DED0 + "campoInscricaoB_deducao_rotulo\">Natureza de Rendimento (1XXXX)</span>"
                + "<span id=\"" + DED0 + "campoInscricaoB_deducao_output\">" + natureza + "</span>"
                + "<span id=\"" + DED0 + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText\">99000003000100</span>"
                + "<span id=\"" + DED0 + "deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_valor_recolhimento_output\">1,00</span>";
    }

    @Test
    void naturezaEmFormatoInesperadoPara() throws IOException {
        var aba = html(deducaoComNatureza("ABC"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerDeducoes());
        assertTrue(mensagem(e).matches("(?s).*dedução 1 .*'ABC'.*"), mensagem(e));
    }

    @Test
    void naturezaComUmZeroAMaisENormalizadaEGuardaOOriginal() throws IOException {
        var aba = html(deducaoComNatureza("170002"));
        Deducao d = tela(aba).lerDeducoes().get(0);
        assertEquals("17002", d.natureza());
        assertEquals("170002", d.naturezaOriginal());
    }

    @Test
    void naturezaCorretaNaoTemOriginal() throws IOException {
        var aba = html(deducaoComNatureza("17002"));
        Deducao d = tela(aba).lerDeducoes().get(0);
        assertEquals("17002", d.natureza());
        assertNull(d.naturezaOriginal());
    }

    @Test
    void naturezaDeSeisDigitosAmbiguaPara() throws IOException {
        var aba = html(deducaoComNatureza("170020")); // tirar o 1º ou o 2º zero dá códigos diferentes
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerDeducoes());
        assertTrue(mensagem(e).contains("170020"), mensagem(e));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Código de Receita", "Código da Receita"}) // o real é "de"
    void darComCodigoDaReceitaNoCampoBNaoTemNaturezaENaoPara(String rotulo) throws IOException {
        var aba = html("<span id=\"" + DED0 + "campoInscricaoA_deducao_rotulo\">Código do Município</span>"
                + "<span id=\"" + DED0 + "campoInscricaoA_deducao_output\">6001</span>"
                + "<span id=\"" + DED0 + "campoInscricaoB_deducao_rotulo\">" + rotulo + "</span>"
                + "<span id=\"" + DED0 + "campoInscricaoB_deducao_output\">12345</span>");
        Deducao d = tela(aba).lerDeducoes().get(0);
        assertNull(d.codigo());
        assertNull(d.natureza());
        assertNull(d.naturezaOriginal());
    }

    @Test
    void deducaoComDoisRecolhedoresGeraDuasLinhasComOMesmoIndice() throws IOException {
        String r = "deducao_tabela_recolhimentos:";
        var aba = html("<span id=\"" + DED0 + "campoInscricaoA_deducao_rotulo\">Código de Recolhimento DARF</span>"
                + "<span id=\"" + DED0 + "campoInscricaoA_deducao_output\">6190</span>"
                + "<span id=\"" + DED0 + r + "0:deducao_tabela_recolhimentos_recolhedor_outputText\">99000003000100</span>"
                + "<span id=\"" + DED0 + r + "0:deducao_tabela_recolhimentos_valor_recolhimento_output\">1.000,00</span>"
                + "<span id=\"" + DED0 + r + "1:deducao_tabela_recolhimentos_recolhedor_outputText\">99000004000100</span>"
                + "<span id=\"" + DED0 + r + "1:deducao_tabela_recolhimentos_valor_recolhimento_output\">2,50</span>");
        assertEquals(List.of(new Deducao("6190", "99000003000100", 100000, null, 0),
                new Deducao("6190", "99000004000100", 250, null, 0)), tela(aba).lerDeducoes());
    }

    @Test
    void lerDataEmissao() {
        var aba = chrome.fixture("condh-deducao-abas.html");
        assertEquals("26/08/2026", tela(aba).lerDataEmissao());
    }

    @Test
    void lerDataEmissaoAusentePara() throws IOException {
        var aba = html("<html></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerDataEmissao());
        assertTrue(mensagem(e).contains("emissão"), mensagem(e));
    }

    @Test
    void lerPredocDoHtmlReal() {
        var aba = chrome.fixture("predoc_deducao.html");
        Predoc predoc = tela(aba).lerPredoc();
        assertEquals("DESCRICAO DA NE", predoc.observacao());
        assertEquals(List.of(new PredocLinha("44555666000177", 875455, 51214)), predoc.linhas());
    }

    private static String modal(String linhas, String obs) {
        return "<input type=\"button\" id=\"form_manterDocumentoHabil:listaDeducao:1:btnPredoc\" "
                + "onclick=\"document.getElementById('m').style.display='block'\">"
                + "<div id=\"m\" style=\"display:none\"><table id=\"form_manterDocumentoHabil:lista_PredocDARF\">"
                + "<tbody id=\"form_manterDocumentoHabil:lista_PredocDARF:tb\">" + linhas + "</tbody></table>"
                + "<textarea id=\"form_manterDocumentoHabil:observacaoPredoc\">" + obs + "</textarea>"
                + "<input type=\"button\" id=\"form_manterDocumentoHabil:btnRetornarPredoc\" "
                + "onclick=\"document.getElementById('m').style.display='none'\"></div>";
    }

    private static final String LINHA = "<tr><td>1</td><td>11222333000181</td><td>1.000,00</td><td>15,00</td>"
            + "<td>0,00</td><td>0,00</td><td>15,00</td></tr>";

    @Test
    void abrirLerEFecharPredoc() throws IOException {
        var aba = html(modal(LINHA, "OBS DO PREDOC"));
        var t = tela(aba);
        t.abrirPredoc(1);
        assertEquals(new Predoc("OBS DO PREDOC", List.of(new PredocLinha("11222333000181", 100000, 1500))),
                t.lerPredoc());
        t.fecharPredoc();
        assertFalse(aba.pagina().locator("[id='form_manterDocumentoHabil:lista_PredocDARF']").isVisible());
    }

    @Test
    void predocSemBotaoPara() throws IOException {
        var aba = html("<html></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).abrirPredoc(0));
        assertTrue(mensagem(e).contains("Pré-Doc"), mensagem(e));
    }

    @Test
    void predocSemLinhasPara() throws IOException {
        var aba = html(modal("", "OBS"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerPredoc());
        assertTrue(mensagem(e).contains("nenhuma linha"), mensagem(e));
    }

    @Test
    void predocComColunaAMenosPara() throws IOException {
        var aba = html(modal("<tr><td>1</td><td>11222333000181</td><td>1,00</td></tr>", "OBS"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerPredoc());
        assertTrue(mensagem(e).contains("formato inesperado"), mensagem(e));
    }

    @Test
    void predocSemObservacaoPara() throws IOException {
        var aba = html(modal(LINHA, ""));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(aba).lerPredoc());
        assertTrue(mensagem(e).contains("Observação"), mensagem(e));
    }
}
