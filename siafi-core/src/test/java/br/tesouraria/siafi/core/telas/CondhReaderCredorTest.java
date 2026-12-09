package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Espelha scripts/tests/core/test_condh.py (busca das NPs realizadas de um credor). FALTA uma tela real do CONDH por
 * credor com várias linhas e várias páginas (só existem a de erro ER0022 e a de "página 1 de 1"): as telas sintéticas
 * abaixo usam os ids reais de condh-pesquisado.html.
 */
class CondhReaderCredorTest {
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

    private static final String FORM = """
            <input id="frmMenu:acessoRapido"><button id="frmMenu:botaoAcessoRapidoVerificaTipoTransacao">ir</button>
            <div id="mensagens"></div>
            <input type="radio" id="formConsultarDH:rbtTipoConsulta:0">
            <input id="formConsultarDH:credorDevedor_input"><input id="formConsultarDH:tipoDH_input">
            <input id="formConsultarDH:anoDH_input"><input type="checkbox" id="formConsultarDH:chkRealizado">
            <button id="formConsultarDH:btnConsultar" onclick="@@PESQUISAR@@">Pesquisar</button>
            <div id="lista"></div>
            <input id="formConsultarDH:inputPagina1_input"><button id="formConsultarDH:btnPagina1" onclick="mostrar(+document.getElementById('formConsultarDH:inputPagina1_input').value)">ir</button>
            <script>
            const PAGINAS = @@PAGINAS@@;
            const TOTAL = @@TOTAL@@ || PAGINAS.length;
            function mostrar(n) {
              const linhas = PAGINAS[n - 1].map((l, i) => `<tr><td id="formConsultarDH:elementList:${i}:tb_doc_habil"><a>${l[0]}</a></td>`
                + `<td id="formConsultarDH:elementList:${i}:tb_estado">${l[1]}</td><td id="formConsultarDH:elementList:${i}:tb_vlr_liquido">${l[2]}</td></tr>`).join('');
              document.getElementById('lista').innerHTML = `<table><tbody id="formConsultarDH:elementList:tb">${linhas}</tbody></table>`
                + `<table class="rich-dtascroller-table"><tbody><tr><td>página ${n} de ${TOTAL}</td></tr></tbody></table>`;
            }
            </script>
            """;

    /** Cada página é uma lista de {NP, estado, valor}. */
    private static String tela(String paginasJson, String pesquisar, int total) {
        return FORM.replace("@@PAGINAS@@", paginasJson).replace("@@PESQUISAR@@", pesquisar)
                .replace("@@TOTAL@@", String.valueOf(total));
    }

    private static String tela(String paginasJson) {
        return tela(paginasJson, "mostrar(1)", 0);
    }

    private static NavegadorDeTeste.Aba html(String html) {
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoesDarf());
    }

    private static String mensagem(ParadaNoSiafiException e) {
        return e.getMessage();
    }

    @Test
    void leAListaEOrdenaDoMaiorNumeroParaOMenor() {
        var aba = html(tela("""
                [[["2026NP000100", "Realizado", "1.000,00"], ["2026NP000300", "Realizado", "3.075,40"]],
                 [["2026NP000200", "Realizado", "2,50"], ["2025NP000900", "Realizado", "9,00"],
                  ["2026NP000400", "Em andamento", "4,00"]]]"""));
        List<NpCondh> nps = CondhReader.npsDoCredor(aba.navegador(), "170010", 2026);
        assertEquals(List.of(new NpCondh(300, 2026, 307540, 1, 1), new NpCondh(200, 2026, 250, 2, 0),
                new NpCondh(100, 2026, 100000, 1, 0)), nps);
        assertEquals("página 1 de 2", aba.pagina().locator("table.rich-dtascroller-table").innerText().strip());
        assertEquals("170010", aba.pagina().locator("[id='formConsultarDH:credorDevedor_input']").inputValue());
        assertEquals("NP", aba.pagina().locator("[id='formConsultarDH:tipoDH_input']").inputValue());
        assertEquals("2026", aba.pagina().locator("[id='formConsultarDH:anoDH_input']").inputValue());
        assertTrue(aba.pagina().locator("[id='formConsultarDH:chkRealizado']").isChecked());
    }

    @Test
    void leATelaRealSalvaDeUmaPagina() {
        var aba = chrome.fixture("condh-pesquisado.html");
        // Esta tela é de "contendo documento": não tem os campos Tipo do DH e Ano do DH (existem em
        // condh-falha-credor.html); entram aqui à mão.
        aba.pagina().evaluate("document.body.insertAdjacentHTML('beforeend', "
                + "'<input id=\"formConsultarDH:tipoDH_input\"><input id=\"formConsultarDH:anoDH_input\">')");
        // Os cliques reais chamariam o A4J do SIAFI (inexistente aqui) e apagariam a lista salva.
        aba.pagina().evaluate("document.querySelectorAll('#formConsultarDH input, #formConsultarDH button')"
                + ".forEach(e => { e.onclick = null; e.onchange = null; });"
                + "document.getElementById('formConsultarDH').addEventListener('submit', e => e.preventDefault())");
        assertEquals(List.of(new NpCondh(555, 2026, 307540, 1, 0)),
                CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
    }

    @Test
    void mensagemDoSiafiParaEMostraOTexto() {
        var aba = chrome.fixture("condh-falha-credor.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("ER0022"), mensagem(e));
        assertTrue(mensagem(e).contains("não cadastrado"), mensagem(e));
    }

    @Test
    void semResultadoPara() {
        String aviso = "document.getElementById('mensagens').innerHTML = "
                + "'<span class=rich-messages-label>(AT0053) Nenhum registro encontrado.</span>'";
        var aba = html(tela("[[[\"2026NP000100\", \"Realizado\", \"1,00\"]]]", aviso, 0));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("AT0053"), mensagem(e));
        assertTrue(mensagem(e).contains("não achou NP realizada do credor no ano 2026"), mensagem(e));
    }

    @Test
    void soNpsDeOutroAnoPara() {
        var aba = html(tela("[[[\"2025NP000100\", \"Realizado\", \"1,00\"]]]"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("ano 2026"), mensagem(e));
    }

    @Test
    void linhaQueNaoENpPara() {
        var aba = html(tela("[[[\"2026NE000100\", \"Realizado\", \"1,00\"]]]"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("sem NP"), mensagem(e));
        // a forma lida (sem expor o conteúdo): dígitos viram 9, letras X
        assertTrue(mensagem(e).contains("9999XX999999"), mensagem(e));
    }

    @Test
    void valorForaDoFormatoPara() {
        var aba = html(tela("[[[\"2026NP000100\", \"Realizado\", \"abc\"]]]"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("Valor da linha 1 da página 1 em formato inesperado (XXX)"), mensagem(e));
    }

    @Test
    void listaComMaisPaginasQueOLimiteParaSemPercorrer() {
        var aba = html(tela("[[[\"2026NP000100\", \"Realizado\", \"1,00\"]]]", "mostrar(1)", 31));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("31 páginas (limite: 30)"), mensagem(e));
    }

    @Test
    void listaQueNaoApareceParaPorTempo() throws IOException {
        // Sem mensagem do SIAFI e sem lista (ex.: o SIAFI demorou): para, nunca devolve vazio.
        Path arquivo = Files.createTempFile("condh", ".html");
        Files.writeString(arquivo, tela("[[[\"2026NP000100\", \"Realizado\", \"1,00\"]]]", "", 0),
                StandardCharsets.UTF_8);
        var aba = chrome.abrir(arquivo, null, Duration.ofSeconds(1));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.npsDoCredor(aba.navegador(), "170010", 2026));
        assertTrue(mensagem(e).contains("não respondeu a tempo"), mensagem(e));
    }
}
