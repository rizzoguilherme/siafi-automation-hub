package br.tesouraria.siafi.core.conexao;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Espelha os casos de conexão/aba de tests/core/test_receita.py e test_conexao.py (Python). */
class SessaoReceitaTest {
    private static final String LOGADO = "<html><body><span id='avatar-iniciais'>GR</span></body></html>";
    // Página de login: conta qualquer clique, tecla, digitação ou envio (sessionStorage sobrevive ao recarregar).
    private static final String LOGIN = "<html><body><input id='usuario'><input id='senha' type='password'>"
            + "<button id='entrar'>Entrar</button><script>"
            + "for (const t of ['click','keydown','input','submit']) document.addEventListener(t, () =>"
            + " sessionStorage.setItem('eventos', String(+(sessionStorage.getItem('eventos')||0)+1)), true);"
            + "</script></body></html>";

    HttpServer servidor;
    String base;
    Process chrome;
    Path perfil;
    Playwright pw;
    int porta;
    SessaoReceita.Alvo alvo;

    static boolean chromeDisponivel() {
        return NavegadorDeTeste.chromeDisponivel();
    }

    @BeforeEach
    void iniciar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        pagina("/siafi-teste/", "<html><body>siafi</body></html>");
        pagina("/receita-teste/", LOGADO);
        pagina("/receita-login/", LOGIN);
        servidor.start();
        base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        alvo = new SessaoReceita.Alvo(url -> url.contains("/receita-"), base + "/receita-teste/", "#avatar-iniciais");
    }

    private void pagina(String caminho, String html) {
        servidor.createContext(caminho, troca -> {
            byte[] corpo = html.getBytes(StandardCharsets.UTF_8);
            troca.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
    }

    @AfterEach
    void encerrar() throws Exception {
        servidor.stop(0);
        if (pw != null) {
            pw.close();
        }
        if (chrome != null) {
            chrome.descendants().forEach(ProcessHandle::destroyForcibly);
            chrome.destroyForcibly();
            chrome.waitFor(5, TimeUnit.SECONDS);
        }
        if (perfil != null) {
            try (var arquivos = Files.walk(perfil)) {
                arquivos.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private static int portaLivre() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /** Chrome headless com depuração, aberto na url inicial; devolve o contexto para o teste abrir outras abas. */
    private BrowserContext chromeAbertoEm(String urlInicial) throws Exception {
        porta = portaLivre();
        perfil = Files.createTempDirectory("siafi-automation-hub-teste");
        Path exe = ChromeLocator.localizar(NavegadorDeTeste.candidatos(System.getenv())).orElseThrow();
        chrome = ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, porta, perfil,
                List.of("--headless=new", "--no-sandbox", urlInicial)));
        assertTrue(ChromeLauncher.aguardarPorta(porta, Duration.ofSeconds(20)));
        pw = Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        Browser browser = pw.chromium().connectOverCDP("http://127.0.0.1:" + porta,
                new BrowserType.ConnectOverCDPOptions().setTimeout(5000));
        return browser.contexts().get(0);
    }

    private static long comPagina(BrowserContext contexto) {
        return contexto.pages().stream().filter(p -> p.url().startsWith("http")).count();
    }

    // ---- decisão pura (sem Chrome) ----

    @Test
    void decideUsarAAbaDaReceita() {
        var d = SessaoReceita.decidir(List.of(new AbaInfo("https://servicos.receitafederal.gov.br/x", null)),
                SessaoReceita::urlDaFamiliaReceita);
        assertEquals(new SessaoReceita.Decisao(0, false), d);
    }

    @Test
    void decideLevarAAbaDoSiafiAoPortal() {
        var d = SessaoReceita.decidir(List.of(new AbaInfo("https://siafi.tesouro.gov.br/siafi/x", null)),
                SessaoReceita::urlDaFamiliaReceita);
        assertEquals(new SessaoReceita.Decisao(0, true), d);
    }

    @Test
    void loginDoGovBrEmAndamentoNaoEhNavegadoDeNovo() {
        var d = SessaoReceita.decidir(List.of(new AbaInfo("https://sso.acesso.gov.br/login", null)),
                SessaoReceita::urlDaFamiliaReceita);
        assertFalse(d.levar());
    }

    @Test
    void abaEmBrancoNaoContaNaDecisao() {
        var d = SessaoReceita.decidir(List.of(new AbaInfo("about:blank", null), new AbaInfo("chrome://newtab/", null),
                new AbaInfo("https://servicos.receitafederal.gov.br/", null)), SessaoReceita::urlDaFamiliaReceita);
        assertEquals(2, d.indice());
    }

    @Test
    void duasAbasComPaginaParam() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> SessaoReceita.decidir(List.of(
                new AbaInfo("https://servicos.receitafederal.gov.br/", null),
                new AbaInfo("https://www.exemplo.com/pesquisa?q=dado", null)), SessaoReceita::urlDaFamiliaReceita));
        assertTrue(e.getMessage().contains("Deixe só uma aba"), e.getMessage());
        assertFalse(e.getMessage().contains("pesquisa"), "só o site, nunca o caminho: " + e.getMessage());
    }

    @Test
    void semAbaComPaginaParaComAviso() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> SessaoReceita.decidir(
                List.of(new AbaInfo("about:blank", null)), SessaoReceita::urlDaFamiliaReceita));
        assertTrue(e.getMessage().contains("nenhuma aba"), e.getMessage());
    }

    @Test
    void siafiNaoEhConfundidoComReceitaPeloGovBr() {
        assertFalse(SessaoReceita.urlDaFamiliaReceita("https://siafi.tesouro.gov.br/siafi/"));
        assertTrue(SessaoReceita.urlDaFamiliaReceita("https://servicos.receitafederal.gov.br/"));
        assertTrue(SessaoReceita.urlDaFamiliaReceita("https://cav.receita.fazenda.gov.br/x"));
    }

    // ---- aba do EFD-Reinf já aberta (retomar o cartão 2 sem passar pela Receita) ----

    private static final String EFD = "https://www3.cav.receita.fazenda.gov.br/reinfweb/#/4020/formulario?tipoEvento=4020";
    private static final String PORTAL = "https://servicos.receitafederal.gov.br/";

    private static java.util.Optional<Integer> decidirReinf(String... urls) {
        return SessaoReceita.decidirAbaDoReinf(java.util.Arrays.stream(urls).map(u -> new AbaInfo(u, null)).toList(),
                SessaoReceita::ehAbaDoReinf, SessaoReceita::ehDaReceitaEstrito);
    }

    @Test
    void reconheceAAbaDoReinfSoPeloSiteExatoEPeloCaminho() {
        assertTrue(SessaoReceita.ehAbaDoReinf("https://www3.cav.receita.fazenda.gov.br/reinfweb/#/home"));
        assertTrue(SessaoReceita.ehAbaDoReinf(EFD));
        assertTrue(SessaoReceita.ehAbaDoReinf("https://cav.receita.fazenda.gov.br/reinfweb/"));
        for (String parecido : List.of(
                "https://www3.cav.receita.fazenda.gov.br.evil.com/reinfweb/#/home",
                "https://evilcav.receita.fazenda.gov.br/reinfweb/",
                "https://www3.evil-cav.receita.fazenda.gov.br/reinfweb/",
                "https://evil.com/www3.cav.receita.fazenda.gov.br/reinfweb/",
                "https://evil.com/?u=https://www3.cav.receita.fazenda.gov.br/reinfweb/",
                "http://www3.cav.receita.fazenda.gov.br/reinfweb/#/home",
                "https://www3.cav.receita.fazenda.gov.br/reinfwebx/",
                "https://www3.cav.receita.fazenda.gov.br/outro/reinfweb/",
                PORTAL, "https://siafi.tesouro.gov.br/siafi/", "about:blank", "", "não é url")) {
            assertFalse(SessaoReceita.ehAbaDoReinf(parecido), parecido);
        }
        assertFalse(SessaoReceita.ehAbaDoReinf(null));
    }

    @Test
    void receitaEstritaNaoAceitaSiteParecido() {
        assertTrue(SessaoReceita.ehDaReceitaEstrito(PORTAL));
        assertTrue(SessaoReceita.ehDaReceitaEstrito("https://sso.acesso.gov.br/login"));
        assertFalse(SessaoReceita.ehDaReceitaEstrito("https://evilreceitafederal.gov.br/"));
        assertFalse(SessaoReceita.ehDaReceitaEstrito("https://evilreceita.fazenda.gov.br/"));
        assertFalse(SessaoReceita.ehDaReceitaEstrito("https://servicos.receitafederal.gov.br.evil.com/"));
        assertFalse(SessaoReceita.ehDaReceitaEstrito("https://siafi.tesouro.gov.br/siafi/"));
    }

    @Test
    void achaAAbaDoReinfAoLadoDaAbaDaReceita() {
        assertEquals(java.util.Optional.of(1), decidirReinf(PORTAL, EFD));
        assertEquals(java.util.Optional.of(0), decidirReinf(EFD));
        assertEquals(java.util.Optional.of(2), decidirReinf("about:blank", PORTAL, EFD, "chrome://newtab/"));
    }

    @Test
    void semAbaDoReinfDevolveVazioSemParar() {
        assertEquals(java.util.Optional.empty(), decidirReinf(PORTAL));
        assertEquals(java.util.Optional.empty(), decidirReinf("about:blank"));
    }

    @Test
    void duasAbasDoReinfParam() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> decidirReinf(PORTAL, EFD, EFD));
        assertTrue(e.getMessage().contains("mais de uma aba do EFD-Reinf"), e.getMessage());
    }

    @Test
    void outraAbaComPaginaAoLadoDoReinfParaSemMostrarOCaminho() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> decidirReinf(PORTAL, EFD, "https://www.exemplo.com/pesquisa?q=dado"));
        assertTrue(e.getMessage().contains("www.exemplo.com"), e.getMessage());
        assertFalse(e.getMessage().contains("pesquisa"), "só o site, nunca o caminho: " + e.getMessage());
        // o SIAFI também conta como outra aba (na retomada só ficam a da Receita e a do Reinf)
        assertThrows(ParadaNoSiafiException.class, () -> decidirReinf("https://siafi.tesouro.gov.br/siafi/x", EFD));
        // um site parecido com o da Receita não passa por ela
        assertThrows(ParadaNoSiafiException.class, () -> decidirReinf("https://evilreceita.fazenda.gov.br/", EFD));
    }

    @Test
    void abaParecidaComADoReinfNaoEhUsada() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> decidirReinf(PORTAL, "https://www3.cav.receita.fazenda.gov.br.evil.com/reinfweb/#/home"));
        assertTrue(e.getMessage().contains("evil.com"), e.getMessage());
    }

    // ---- com Chrome (headless) ----

    @Test
    @EnabledIf("chromeDisponivel")
    void retomarSeLigaNaAbaDoReinfSemAbrirFecharNemNavegar() throws Exception {
        pagina("/reinfweb-teste/", "<html><body>reinf</body></html>");
        BrowserContext contexto = chromeAbertoEm(base + "/receita-teste/");
        aguardarAba(contexto, "/receita-teste/");
        contexto.newPage().navigate(base + "/reinfweb-teste/#/4020/formulario");
        contexto.pages().get(0).bringToFront(); // a da Receita na frente: não precisa ser a ativa
        try (SessaoReceita sessao = SessaoReceita.abrirNaAbaDoReinf(porta, url -> url.contains("/reinfweb-teste/"),
                url -> url.contains("/receita-"))) {
            Page reinf = sessao.abaDoReinf().orElseThrow();
            assertTrue(reinf.url().contains("/reinfweb-teste/#/4020/formulario"), reinf.url());
        }
        assertEquals(2, comPagina(contexto), "nenhuma aba aberta nem fechada");
        assertTrue(contexto.pages().stream().anyMatch(p -> p.url().contains("/receita-teste/")), "a da Receita não navegou");
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void retomarSemAbaDoReinfNaoNavegaNada() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/siafi-teste/");
        aguardarAba(contexto, "/siafi-teste/");
        try (SessaoReceita sessao = SessaoReceita.abrirNaAbaDoReinf(porta, url -> url.contains("/reinfweb-teste/"),
                url -> url.contains("/siafi-teste/"))) {
            assertTrue(sessao.abaDoReinf().isEmpty());
            ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, sessao::pagina);
            assertTrue(e.getMessage().contains("Não achei a aba do EFD-Reinf aberta"), e.getMessage());
        }
        assertEquals(1, comPagina(contexto));
        assertTrue(contexto.pages().get(0).url().contains("/siafi-teste/"), "não pode levar a aba ao portal");
    }

    @Test
    void semChromeParaComAviso() throws Exception {
        pw = Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> SessaoReceita.conectar(pw, portaLivre(), alvo));
        assertTrue(e.getMessage().contains("atalho"), e.getMessage());
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void levaAMesmaAbaDoSiafiAoPortalSemAbrirOutra() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/siafi-teste/");
        aguardarAba(contexto, "/siafi-teste/");
        Page pagina = SessaoReceita.conectar(pw, porta, alvo);
        assertTrue(pagina.url().contains("/receita-teste/"), pagina.url());
        assertEquals(1, comPagina(contexto), "nenhuma aba nova");
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void jaNaReceitaNaoNavega() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-login/");
        aguardarAba(contexto, "/receita-login/");
        Page pagina = SessaoReceita.conectar(pw, porta, alvo);
        assertTrue(pagina.url().contains("/receita-login/"), "não deve ter sido levada ao portal: " + pagina.url());
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void abaExtraComPaginaParaNaReceita() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-teste/");
        aguardarAba(contexto, "/receita-teste/");
        contexto.newPage().navigate(base + "/siafi-teste/"); // qualquer outra página conta
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> SessaoReceita.conectar(pw, porta, alvo));
        assertTrue(e.getMessage().contains("Deixe só uma aba"), e.getMessage());
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void abaEmBrancoPermitida() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-teste/");
        aguardarAba(contexto, "/receita-teste/");
        contexto.newPage(); // nova aba em branco
        Page pagina = SessaoReceita.conectar(pw, porta, alvo);
        assertTrue(pagina.url().contains("/receita-teste/"), pagina.url());
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void naoFazLogin() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-login/");
        aguardarAba(contexto, "/receita-login/");
        // portal sem sessão: a "página inicial" do alvo é a própria tela de login
        SessaoReceita.Alvo semSessao = new SessaoReceita.Alvo(alvo.ehReceita(), base + "/receita-login/", "#avatar-iniciais");
        Page pagina = SessaoReceita.conectar(pw, porta, semSessao);
        assertFalse(SessaoReceita.estaLogado(pagina, semSessao));

        ResultadoLogin resultado = SessaoReceita.garantirLogin(pagina, semSessao, Duration.ofMillis(800));

        ResultadoLogin.Aguarda aguarda = assertInstanceOf(ResultadoLogin.Aguarda.class, resultado);
        assertTrue(aguarda.aviso().mensagem().contains("login") && aguarda.aviso().mensagem().contains("Continuar"),
                aguarda.aviso().mensagem());
        assertEquals("", pagina.inputValue("#usuario"));
        assertEquals("", pagina.inputValue("#senha"));
        Object eventos = pagina.evaluate("sessionStorage.getItem('eventos')");
        assertNull(eventos, "a ferramenta não pode clicar, digitar nem enviar nada na tela de login");
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void logadoDevolveALogado() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-teste/");
        aguardarAba(contexto, "/receita-teste/");
        Page pagina = SessaoReceita.conectar(pw, porta, alvo);
        assertTrue(SessaoReceita.estaLogado(pagina, alvo));
        assertInstanceOf(ResultadoLogin.Logado.class, SessaoReceita.garantirLogin(pagina, alvo, Duration.ofSeconds(2)));
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void sessaoAbertaFechaSemFecharOChrome() throws Exception {
        BrowserContext contexto = chromeAbertoEm(base + "/receita-teste/");
        aguardarAba(contexto, "/receita-teste/");
        SessaoReceita sessao = SessaoReceita.abrir(porta, alvo);
        assertTrue(sessao.pagina().url().contains("/receita-teste/"));
        sessao.close();
        assertTrue(ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2)));
    }

    private static void aguardarAba(BrowserContext contexto, String trecho) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            if (contexto.pages().stream().anyMatch(p -> p.url().contains(trecho))) {
                return;
            }
            Thread.sleep(100);
        }
        fail("o Chrome de teste não abriu " + trecho);
    }
}
