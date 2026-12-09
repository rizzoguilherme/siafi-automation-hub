package br.tesouraria.siafi.core.conexao;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import br.tesouraria.siafi.core.navegacao.GuardaDialogos;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Segundo site (Receita/EFD-Reinf) no MESMO Chrome e na MESMA aba do SIAFI. Espelha {@code conectar_receita},
 * {@code esta_logado} e {@code garantir_login} do laboratório Python.
 *
 * <p>Regras: uma sessão do Chrome por vez; uma única aba com página (abas em branco são permitidas, qualquer outra aba
 * com página para a ferramenta); se essa aba ainda não é da Receita, ela mesma é levada ao portal (não abre aba nova);
 * a ferramenta NUNCA faz login no gov.br: sem sessão iniciada, devolve {@link AguardaUsuario}.
 * Não digita nem clica: só navega a aba.
 */
public final class SessaoReceita implements AutoCloseable {

    /** O que é "a Receita" (para achar a aba) e para onde levar a aba. Os testes trocam por um servidor local. */
    public record Alvo(Predicate<String> ehReceita, String urlInicial, String seletorLogado) {
        public static Alvo padrao() {
            Seletores s = Seletores.padrao();
            return new Alvo(SessaoReceita::urlDaFamiliaReceita, s.get("receita.url_inicial"), s.get("receita.logado"));
        }
    }

    /** O que fazer com as abas encontradas: usar a aba {@code indice}, levando-a ao portal se {@code levar}. */
    record Decisao(int indice, boolean levar) {}

    static final String AVISO_LOGIN = "Faça o login no gov.br nesta aba do Chrome da ferramenta e aperte Continuar. "
            + "A ferramenta não faz login.";

    private static final Duration IR_AO_PORTAL = Duration.ofSeconds(30);

    private final Playwright playwright;
    private final Page pagina;
    private final Alvo alvo;

    /** Retomada do cartão 2: a aba do EFD-Reinf já aberta (vazia se não há). */
    private final Optional<Page> abaDoReinf;

    /** Endereço do EFD-Reinf: o site (ou um subdomínio dele, com o ponto) e o começo do caminho. */
    private static final String SITE_REINF = Seletores.padrao().get("reinf.url_site").toLowerCase(Locale.ROOT);
    private static final String CAMINHO_REINF = Seletores.padrao().get("reinf.url_caminho");
    /** Sites da Receita e do gov.br que podem ficar abertos ao lado do Reinf na retomada (com o ponto, sem parecidos). */
    private static final List<String> SITES_RECEITA = List.of(
            "receitafederal.gov.br", "receita.fazenda.gov.br", "acesso.gov.br");

    static final String SEM_ABA_DO_REINF = "Não achei a aba do EFD-Reinf aberta. Use Iniciar, que passa pela Receita.";

    private SessaoReceita(Playwright playwright, Page pagina, Alvo alvo) {
        this(playwright, pagina, alvo, Optional.empty());
    }

    private SessaoReceita(Playwright playwright, Page pagina, Alvo alvo, Optional<Page> abaDoReinf) {
        this.playwright = playwright;
        this.pagina = pagina;
        this.alvo = alvo;
        this.abaDoReinf = abaDoReinf;
    }

    /** Abre uma conexão própria (como {@code SessaoSiafi}) e deixa a aba única na Receita. Fechar só desconecta. */
    public static SessaoReceita abrir(int porta, Alvo alvo) {
        Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        try {
            return new SessaoReceita(playwright, conectar(playwright, porta, alvo), alvo);
        } catch (RuntimeException e) {
            playwright.close();
            throw e;
        }
    }

    public static SessaoReceita abrir(int porta) {
        return abrir(porta, Alvo.padrao());
    }

    /**
     * A aba de trabalho. Na sessão de retomada ({@link #abrirNaAbaDoReinf}) é a aba do Reinf; sem ela, para (a retomada
     * nunca leva aba nenhuma ao portal).
     */
    public Page pagina() {
        if (pagina == null) {
            throw new ParadaNoSiafiException(SEM_ABA_DO_REINF, null);
        }
        return pagina;
    }

    /** Só na sessão de retomada: a aba do EFD-Reinf que já estava aberta (vazia se não havia). */
    public Optional<Page> abaDoReinf() {
        return abaDoReinf;
    }

    /**
     * Retomada do cartão 2: conecta ao Chrome da ferramenta e procura a aba do EFD-Reinf que já está aberta. Não abre,
     * não fecha e não navega aba nenhuma (nem leva a aba ao portal); a da Receita não precisa ser a ativa. Ao lado do
     * Reinf só podem estar abas da Receita (ou do gov.br) e abas em branco; qualquer outra aba com página, ou mais de
     * uma aba do Reinf, para. Sem aba do Reinf, {@link #abaDoReinf} fica vazia (quem chama para com a mensagem clara).
     */
    public static SessaoReceita abrirNaAbaDoReinf(int porta) {
        return abrirNaAbaDoReinf(porta, SessaoReceita::ehAbaDoReinf, SessaoReceita::ehDaReceitaEstrito);
    }

    static SessaoReceita abrirNaAbaDoReinf(int porta, Predicate<String> ehReinf, Predicate<String> ehReceita) {
        Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        try {
            Optional<Page> reinf = acharAbaDoReinf(playwright, porta, ehReinf, ehReceita);
            return new SessaoReceita(playwright, reinf.orElse(null), Alvo.padrao(), reinf);
        } catch (RuntimeException e) {
            playwright.close();
            throw e;
        }
    }

    private static Optional<Page> acharAbaDoReinf(Playwright playwright, int porta, Predicate<String> ehReinf,
                                                  Predicate<String> ehReceita) {
        if (!ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2))) {
            throw new ParadaNoSiafiException("Não achei o Chrome da ferramenta. Abra o Chrome pelo atalho da ferramenta, "
                    + "faça o login e tente de novo (porta " + porta + " sem resposta).", null);
        }
        Browser browser = playwright.chromium().connectOverCDP("http://127.0.0.1:" + porta,
                new BrowserType.ConnectOverCDPOptions().setTimeout(5000));
        GuardaDialogos dialogos = new GuardaDialogos();
        List<Page> paginas = new ArrayList<>();
        List<AbaInfo> abas = new ArrayList<>();
        for (BrowserContext contexto : browser.contexts()) {
            dialogos.vigiar(contexto); // diálogo fica aberto para o usuário, nunca é respondido
            for (Page p : contexto.pages()) {
                paginas.add(p);
                abas.add(new AbaInfo(p.url(), null));
            }
        }
        return decidirAbaDoReinf(abas, ehReinf, ehReceita).map(paginas::get);
    }

    /**
     * Qual aba é a do EFD-Reinf, sem tocar no navegador. Vazio se não há nenhuma. Para se há mais de uma aba do Reinf ou
     * alguma aba com página que não é nem do Reinf nem da Receita (só o site aparece na mensagem, nunca o caminho).
     */
    static Optional<Integer> decidirAbaDoReinf(List<AbaInfo> abas, Predicate<String> ehReinf, Predicate<String> ehReceita) {
        List<AbaInfo> comPagina = SelecaoAba.comPagina(abas);
        List<AbaInfo> doReinf = comPagina.stream().filter(a -> ehReinf.test(a.url())).toList();
        List<String> alheias = comPagina.stream()
                .filter(a -> !ehReinf.test(a.url()) && !ehReceita.test(a.url()))
                .map(a -> enderecoResumido(a.url())).toList();
        if (!alheias.isEmpty()) {
            throw new ParadaNoSiafiException("Para continuar de onde parou, deixe abertas só a aba da Receita e a do EFD-Reinf "
                    + "(abas em branco podem ficar). Há outra aba com página no Chrome da ferramenta ("
                    + String.join(", ", alheias) + "): feche-a e tente de novo.", null);
        }
        if (doReinf.size() > 1) {
            throw new ParadaNoSiafiException("Há mais de uma aba do EFD-Reinf aberta no Chrome da ferramenta. Deixe só uma (a que "
                    + "parou) e tente de novo.", null);
        }
        return doReinf.isEmpty() ? Optional.empty() : Optional.of(abas.indexOf(doReinf.get(0)));
    }

    /**
     * Endereço do EFD-Reinf: https, o site {@code reinf.url_site} exato ou um subdomínio dele (com o ponto, nunca um
     * site parecido) e o caminho começando por {@code reinf.url_caminho}.
     */
    public static boolean ehAbaDoReinf(String url) {
        URI uri = uri(url);
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || !noSite(uri.getHost(), SITE_REINF)) {
            return false;
        }
        String caminho = uri.getRawPath() == null ? "" : uri.getRawPath();
        return caminho.equals(CAMINHO_REINF) || caminho.startsWith(CAMINHO_REINF + "/");
    }

    /** Site da Receita ou do gov.br, exato ou subdomínio (com o ponto): para as abas que podem ficar ao lado do Reinf. */
    public static boolean ehDaReceitaEstrito(String url) {
        URI uri = uri(url);
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        return SITES_RECEITA.stream().anyMatch(site -> noSite(uri.getHost(), site));
    }

    private static boolean noSite(String host, String site) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals(site) || h.endsWith("." + site);
    }

    private static URI uri(String url) {
        if (url == null) {
            return null;
        }
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public ResultadoLogin conferirLogin(Duration espera) {
        return garantirLogin(pagina, alvo, espera);
    }

    @Override
    public void close() {
        playwright.close();
    }

    /**
     * Conecta ao Chrome da ferramenta e devolve a aba da Receita. Nunca abre o Chrome nem faz login.
     * Se a única aba com página não é da Receita (o SIAFI), leva essa mesma aba ao portal.
     */
    public static Page conectar(Playwright playwright, int porta, Alvo alvo) {
        if (!ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2))) {
            throw new ParadaNoSiafiException("Não achei o Chrome da ferramenta. Abra o Chrome pelo atalho da ferramenta, "
                    + "faça o login e tente de novo (porta " + porta + " sem resposta).", null);
        }
        Browser browser = playwright.chromium().connectOverCDP("http://127.0.0.1:" + porta,
                new BrowserType.ConnectOverCDPOptions().setTimeout(5000));
        GuardaDialogos dialogos = new GuardaDialogos();
        List<Page> paginas = new ArrayList<>();
        List<AbaInfo> abas = new ArrayList<>();
        for (BrowserContext contexto : browser.contexts()) {
            dialogos.vigiar(contexto); // diálogo (beforeunload do SIAFI) fica aberto para o usuário, nunca é respondido
            for (Page p : contexto.pages()) {
                paginas.add(p);
                abas.add(new AbaInfo(p.url(), null));
            }
        }
        Decisao decisao = decidir(abas, alvo.ehReceita());
        Page escolhida = paginas.get(decisao.indice());
        if (decisao.levar()) {
            levarAoPortal(escolhida, alvo, dialogos);
        }
        return escolhida;
    }

    /** Decide qual aba é a da Receita, sem tocar no navegador. Para se há aba de página demais. */
    static Decisao decidir(List<AbaInfo> abas, Predicate<String> ehReceita) {
        List<AbaInfo> comPagina = SelecaoAba.comPagina(abas);
        if (comPagina.isEmpty()) {
            throw new ParadaNoSiafiException("Não achei a aba da Receita: nenhuma aba de página aberta no Chrome da ferramenta. "
                    + "Abra o SIAFI e tente de novo.", null);
        }
        if (comPagina.size() > 1) {
            List<String> sites = comPagina.stream().map(a -> enderecoResumido(a.url())).toList();
            throw new ParadaNoSiafiException("Não achei a aba da Receita: há mais de uma aba com página no Chrome da ferramenta "
                    + "(" + String.join(", ", sites) + "). Deixe só uma aba aberta (a da Receita ou a do SIAFI; "
                    + "abas em branco podem ficar) e tente de novo.", null);
        }
        AbaInfo unica = comPagina.get(0);
        return new Decisao(abas.indexOf(unica), !ehReceita.test(unica.url()));
    }

    private static void levarAoPortal(Page aba, Alvo alvo, GuardaDialogos dialogos) {
        try {
            aba.navigate(alvo.urlInicial(), new Page.NavigateOptions().setTimeout(IR_AO_PORTAL.toMillis()));
        } catch (PlaywrightException e) {
            String aviso = dialogos.pendente()
                    .map(d -> " O Chrome mostrou um aviso: \"" + d + "\". Responda a ele na tela e tente de novo.")
                    .orElse("");
            throw new ParadaNoSiafiException("Não consegui levar a aba até o portal da Receita." + aviso, null);
        }
    }

    public static boolean estaLogado(Page pagina, Alvo alvo) {
        return pagina.locator(alvo.seletorLogado()).count() > 0;
    }

    /**
     * Confere a sessão iniciada. Se a aba não mostra a sessão, recarrega o portal uma vez e espera; se ainda assim não
     * há sessão, devolve {@link AguardaUsuario} (a ferramenta nunca faz login). Com o login do gov.br em andamento
     * (aba em acesso.gov.br) não navega, para não derrubar o que o usuário está fazendo.
     */
    public static ResultadoLogin garantirLogin(Page aba, Alvo alvo, Duration espera) {
        if (estaLogado(aba, alvo)) {
            return new ResultadoLogin.Logado(aba);
        }
        if (!hostDe(aba.url()).contains("acesso.gov.br")) {
            try {
                aba.navigate(alvo.urlInicial());
                aba.waitForSelector(alvo.seletorLogado(), new Page.WaitForSelectorOptions()
                        .setState(com.microsoft.playwright.options.WaitForSelectorState.ATTACHED)
                        .setTimeout(espera.toMillis()));
                return new ResultadoLogin.Logado(aba);
            } catch (PlaywrightException e) {
                // sem sessão: cai no aviso abaixo
            }
        }
        return new ResultadoLogin.Aguarda(new AguardaUsuario(AVISO_LOGIN));
    }

    static boolean urlDaFamiliaReceita(String url) {
        String host = hostDe(url);
        return host.endsWith("receitafederal.gov.br") || host.endsWith("receita.fazenda.gov.br")
                || host.endsWith("acesso.gov.br");
    }

    private static String hostDe(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host.toLowerCase();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** Só o site da aba (sem caminho nem parâmetros, que podem ter dados do usuário). */
    private static String enderecoResumido(String url) {
        if (url.startsWith("file:")) {
            return "arquivo local";
        }
        int inicio = url.indexOf("://");
        String semEsquema = inicio >= 0 ? url.substring(inicio + 3) : url;
        int fim = semEsquema.indexOf('/');
        return fim >= 0 ? semEsquema.substring(0, fim) : semEsquema;
    }
}
