package br.tesouraria.siafi.core.telas;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;

class ConneReaderTest {
    static NavegadorDeTeste chrome;
    static final NumeroNE NE_FICTICIA = new NumeroNE(2026, 777);
    static final String PAINEL = "p-overlaypanel > div";
    static final String BOTAO = "p-accordiontab p-header button";
    static final String A_LIQUIDAR = "div.totalizador:has-text(\"Valor a Liquidar\") > .right";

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

    @Test
    void leANeDaTelaFicticiaComADescricaoExatamenteComoEstaNaTela() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        ConneReader.DadosNE dados = ConneReader.ler(aba.navegador(), NE_FICTICIA);

        assertEquals("2026NE000777", dados.ne());
        assertEquals("AQUISICAO DE MATERIAL DE CONSUMO PARA A SECAO DE MNT DO UNID // UGG 999001 - PREGAO "
                + "ELETRONICO SRP 90001/2025 // 2026NC000001 - COEX // ATENDE A REQUISICAO Nº 001-SEC MNT DO "
                + "CMDO/UNID", dados.descricao());
        assertEquals("Subelemento 37 - SOBRESSALENTES DE ARMAMENTO", dados.subelemento());
        assertEquals(new BigDecimal("3075.40"), dados.totalSubelemento());
        assertEquals(new BigDecimal("0.00"), dados.valorALiquidar());
    }

    @Test
    void neDiferenteDaEsperadaParaSemLerValores() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> ConneReader.ler(aba.navegador(), new NumeroNE(2026, 778)));
        assertTrue(e.getMessage().contains("não é a NE esperada"), e.getMessage());
        assertTrue(e.getMessage().contains("2026NE000778"), e.getMessage());
    }

    @Test
    void anoDiferenteDoEsperadoTambemPara() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        assertThrows(ParadaNoSiafiException.class, () -> ConneReader.ler(aba.navegador(), new NumeroNE(2025, 777)));
    }

    @Test
    void telaQueNaoEOConneParaComAviso() {
        var aba = chrome.fixture("condh-pesquisado.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> ConneReader.ler(aba.navegador(), NE_FICTICIA));
        assertTrue(e.getMessage().contains("não é o detalhe de uma NE no CONNE"), e.getMessage());
    }

    @Test
    void neComVariosSubelementosLeOTotalEOValorALiquidarDeCada() {
        var aba = chrome.fixture("conne-2-subelementos.html");
        // A captura é anterior ao clique nos botões: o painel de cada aba (p-overlaypanel) vem vazio. Põe o que o clique mostra.
        aba.pagina().frameLocator("#iframe").locator("p-accordiontab").evaluateAll(
                "abas => abas.forEach((a, i) => { const o = a.querySelector('p-overlaypanel'); o.innerHTML = "
                        + "'<div class=\"totalizador\"><div>Valor a Liquidar</div><div class=\"right\">' + (i === 0 ? '60,00' : '30,00') + '</div></div>'; })");
        // A fonte dos ícones não vem na captura: dá tamanho à seta (>) para ela poder ser clicada.
        aba.pagina().frameLocator("#iframe").locator("body").evaluate(
                "b => b.insertAdjacentHTML('beforeend', '<style>.ui-accordion-toggle-icon{display:inline-block;width:12px;height:12px}</style>')");
        ConneReader.DadosNE dados = ConneReader.ler(aba.navegador(), new NumeroNE(2026, 777));
        assertTrue(dados.temVariosSubelementos());
        assertEquals(List.of("26", "42"), dados.subelementos().stream().map(ConneReader.SubelementoLido::codigo).toList());
        assertEquals(List.of(new BigDecimal("60.00"), new BigDecimal("32.00")),
                dados.subelementos().stream().map(ConneReader.SubelementoLido::total).toList());
        assertEquals(List.of(new BigDecimal("60.00"), new BigDecimal("30.00")),
                dados.subelementos().stream().map(ConneReader.SubelementoLido::aLiquidar).toList());
        assertEquals(new BigDecimal("90.00"), dados.valorALiquidar());
        assertEquals(new BigDecimal("92.00"), dados.totalSubelemento());
    }

    @Test
    void sempreLeOValorQueATelaMostraAgoraSemUsarCache() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        assertEquals(new BigDecimal("0.00"), ConneReader.ler(aba.navegador(), NE_FICTICIA).valorALiquidar());

        aba.pagina().frameLocator("#iframe").locator(A_LIQUIDAR).evaluate("e => e.textContent = '1.250,75'");
        assertEquals(new BigDecimal("1250.75"), ConneReader.ler(aba.navegador(), NE_FICTICIA).valorALiquidar());
    }

    @Test
    void valorIlegivelParaMostrandoOTextoDaTela() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        aba.pagina().frameLocator("#iframe").locator(A_LIQUIDAR).evaluate("e => e.textContent = 'indisponível'");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> ConneReader.ler(aba.navegador(), NE_FICTICIA));
        assertEquals("indisponível", e.respostaSiafi());
    }

    @Test
    void abreOPainelDeTotaisClicandoNoBotaoQuandoEleEstaFechado() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        var quadro = aba.pagina().frameLocator("#iframe");
        // Fecha o painel e faz o botão reabri-lo, como o Angular faria na tela real.
        quadro.locator(PAINEL).evaluate("e => { e.style.display = 'none'; }");
        quadro.locator(BOTAO).evaluate(
                "b => { b.onclick = () => { document.querySelector('p-overlaypanel > div').style.display = ''; }; }");

        assertEquals(new BigDecimal("0.00"), ConneReader.ler(aba.navegador(), NE_FICTICIA).valorALiquidar());
    }

    @Test
    void naoClicaNoBotaoQuandoOPainelJaEstaAberto() {
        var aba = chrome.fixture("conne-popup-aberto.html");
        var quadro = aba.pagina().frameLocator("#iframe");
        // Um segundo clique fecharia o painel: o botão aqui só conta os cliques, e o painel já está aberto.
        quadro.locator(BOTAO).evaluate(
                "b => { b.onclick = () => { window.cliques = (window.cliques || 0) + 1; }; }");

        ConneReader.ler(aba.navegador(), NE_FICTICIA);

        assertNull(quadro.locator(BOTAO).evaluate("b => window.cliques"));
    }

    /**
     * A página salva não leva o CSS do SIAFI: sem layout, elementos do painel Filtros (div hidden-accessible,
     * radiobuttons) ficam por cima do botão Pesquisar e o Playwright recusa o clique. No SIAFI real o CSS os afasta,
     * então aqui os elementos do painel só deixam de interceptar o ponteiro.
     */
    private static void liberarCliquesDoPainelDeFiltros(NavegadorDeTeste.Aba aba) {
        aba.pagina().frameLocator("#iframe").locator("body").evaluate(
                "b => { const s = document.createElement('style');"
                + " s.textContent = 'p-panel * { pointer-events: none; } button[label=\"Pesquisar\"] { pointer-events: auto; }'; b.appendChild(s); }");
    }

    private static final String LINHA_777 = "tbody.ui-table-tbody > tr >> nth=4 >> span.link";

    @Test
    void pesquisaDigitaOsFiltrosEClicaNaLinhaDaNeCerta() {
        var aba = chrome.fixture("conne-aberto.html");
        liberarCliquesDoPainelDeFiltros(aba);
        var quadro = aba.pagina().frameLocator("#iframe");
        // Sem scripts o clique não abre nada: o gancho registra qual link foi clicado.
        quadro.locator(LINHA_777).evaluate("e => { e.onclick = () => { window.clicada = e.textContent.trim(); }; }");

        ConneReader.pesquisarEAbrir(aba.navegador(), NE_FICTICIA);

        assertEquals("2026", quadro.locator("#ano").inputValue());
        assertEquals("777", quadro.locator("#numeroNE input").inputValue());
        assertEquals("2026NE000777", quadro.locator(LINHA_777).evaluate("e => window.clicada"));
    }

    @Test
    void neQueNaoEstaNaListaPara() {
        var aba = chrome.fixture("conne-aberto.html");
        liberarCliquesDoPainelDeFiltros(aba);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> ConneReader.pesquisarEAbrir(aba.navegador(), new NumeroNE(2026, 778)));
        assertTrue(e.getMessage().contains("não trouxe a 2026NE000778"), e.getMessage());
    }

    @Test
    void pesquisaQueOSiafiResponderComAdvertenciaParaComOTextoDela() {
        // Tela real (com dados fictícios): o CONNE avisa AT0053 quando não acha nenhuma NE.
        var aba = chrome.fixture("conne-erro.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> ConneReader.pesquisarEAbrir(aba.navegador(), NE_FICTICIA));
        assertTrue(e.respostaSiafi().contains("AT0053"), e.getMessage());
    }

    @Test
    void detalheAbertoDiretoSemListaNaoPara() {
        // Com um único resultado o CONNE abre o detalhe da NE sem mostrar a lista.
        var aba = chrome.fixture("conne-aberto.html");
        liberarCliquesDoPainelDeFiltros(aba);
        var quadro = aba.pagina().frameLocator("#iframe");
        quadro.locator("tbody.ui-table-tbody").evaluate("e => { e.innerHTML = ''; }");
        quadro.locator("body").evaluate("b => { b.insertAdjacentHTML('beforeend',"
                + " \"<label for='descricao'>Descrição</label><p>texto</p>\"); }");

        ConneReader.pesquisarEAbrir(aba.navegador(), NE_FICTICIA);

        assertEquals("texto", aba.navegador().texto("conne.descricao"));
    }

    @Test
    void listaVaziaSemMensagemParaDizendoQueConfiraATela() {
        var aba = chrome.fixture("conne-aberto.html");
        liberarCliquesDoPainelDeFiltros(aba);
        aba.pagina().frameLocator("#iframe").locator("tbody.ui-table-tbody")
                .evaluate("e => { e.innerHTML = ''; }");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> ConneReader.pesquisarEAbrir(aba.navegador(), NE_FICTICIA));
        assertTrue(e.getMessage().contains("não listou a 2026NE000777"), e.getMessage());
    }

    @Test
    void maisDeUmaLinhaDaMesmaNeParaSemClicarEmNenhuma() {
        var aba = chrome.fixture("conne-aberto.html");
        liberarCliquesDoPainelDeFiltros(aba);
        var quadro = aba.pagina().frameLocator("#iframe");
        quadro.locator("tbody.ui-table-tbody > tr >> nth=4").evaluate("e => { e.parentNode.appendChild(e.cloneNode(true)); }");
        quadro.locator("span.link").evaluateAll("ls => ls.forEach(e => { e.onclick = () => { window.clicou = true; }; })");

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> ConneReader.pesquisarEAbrir(aba.navegador(), NE_FICTICIA));

        assertTrue(e.getMessage().contains("mais de uma linha da 2026NE000777"), e.getMessage());
        assertNull(quadro.locator(LINHA_777).evaluate("e => window.clicou"));
    }

    @TempDir
    Path tmpNatureza;

    private Path paginaComNatureza(String corpo) throws java.io.IOException {
        Path arquivo = tmpNatureza.resolve("conne-natureza.html");
        // Os seletores conne.* valem dentro do iframe do CONNE, como na tela real.
        String conteudo = "<html><body>" + corpo + "</body></html>";
        String srcdoc = conteudo.replace("&", "&amp;").replace("\"", "&quot;");
        Files.writeString(arquivo, "<html><body><iframe id=\"iframe\" srcdoc=\"" + srcdoc + "\"></iframe></body></html>",
                java.nio.charset.StandardCharsets.UTF_8);
        return arquivo;
    }

    @Test
    void leANaturezaDaDivLogoDepoisDoRotulo() throws java.io.IOException {
        var aba = chrome.abrir(paginaComNatureza(
                "<label for=\"natureza-despesa\">Natureza de Despesa</label><div> 3.3.90.30 - MATERIAL DE CONSUMO </div>"), null);
        assertEquals("3.3.90.30 - MATERIAL DE CONSUMO", ConneReader.lerNatureza(aba.navegador()));
    }

    @Test
    void leANaturezaSoComSeisDigitosSemOsEspacosDasPontas() throws java.io.IOException {
        var aba = chrome.abrir(paginaComNatureza(
                "<label for=\"natureza-despesa\">Natureza de Despesa</label><div> 339015 </div>"), null);
        assertEquals("339015", ConneReader.lerNatureza(aba.navegador()));
    }

    @Test
    void semANaturezaNaTelaParaComMensagemClara() throws java.io.IOException {
        var aba = chrome.abrir(paginaComNatureza("<p>sem natureza</p>"), null, java.time.Duration.ofMillis(300));
        var e = assertThrows(ParadaNoSiafiException.class, () -> ConneReader.lerNatureza(aba.navegador()));
        assertTrue(e.getMessage().contains("Natureza"), e.getMessage());
    }
}
