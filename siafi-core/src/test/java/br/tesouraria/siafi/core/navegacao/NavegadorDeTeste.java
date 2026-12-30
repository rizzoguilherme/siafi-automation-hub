package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import br.tesouraria.siafi.core.conexao.ChromeLocator;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import br.tesouraria.siafi.core.navegacao.GuardaDialogos;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.seletores.Seletores;

/** Chrome headless para os testes. Abre as telas salvas do SIAFI sem executar os scripts externos delas. */
public final class NavegadorDeTeste implements AutoCloseable {
    public record Aba(Page pagina, Navegador navegador, GuardaDialogos dialogos) {}

    private final Playwright playwright;
    private final Browser browser;
    /** O que as telas salvas (fixture, abrir) podem fazer: cada automação passa as suas. */
    private final Permissions permissoesPadrao;

    private NavegadorDeTeste(Playwright playwright, Browser browser, Permissions permissoesPadrao) {
        this.permissoesPadrao = permissoesPadrao;
        this.playwright = playwright;
        this.browser = browser;
    }

    /** Candidatos a Chrome: o caminho de SIAFI_TESTE_CHROME (se houver) vem primeiro, depois os padrões. */
    public static List<Path> candidatos(Map<String, String> ambiente) {
        List<Path> lista = new ArrayList<>();
        String configurado = ambiente.get("SIAFI_TESTE_CHROME");
        if (configurado != null && !configurado.isBlank()) {
            lista.add(Path.of(configurado));
        }
        lista.addAll(ChromeLocator.candidatosPadrao());
        return lista;
    }

    public static boolean chromeDisponivel() {
        return ChromeLocator.localizar(candidatos(System.getenv())).isPresent();
    }

    /** Sem permissões: só serve para páginas abertas com {@link #html(String, Properties, Permissions)}. */
    public static NavegadorDeTeste iniciar() {
        return iniciar(new Permissions(Set.of(), Set.of(), Set.of(), Set.of(), Map.of(), Set.of(), Set.of()));
    }

    public static NavegadorDeTeste iniciar(Permissions permissoesPadrao) {
        Path exe = ChromeLocator.localizar(candidatos(System.getenv())).orElseThrow();
        Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        Browser browser = playwright.chromium().launch(
                new BrowserType.LaunchOptions().setExecutablePath(exe).setHeadless(true));
        return new NavegadorDeTeste(playwright, browser, permissoesPadrao);
    }

    /** Abre docs/telas-siafi/arquivo com os seletores padrão da ferramenta. */
    public Aba fixture(String arquivo) {
        Aba aba = novaAba(Seletores.padrao(), permissoesPadrao);
        aba.pagina().navigate(Path.of("docs", "telas-siafi", arquivo).toAbsolutePath().toUri().toString(),
                new Page.NavigateOptions().setTimeout(30_000));
        return aba;
    }

    /**
     * Abre um arquivo HTML qualquer (por exemplo uma cópia modificada de uma tela salva) com os seletores padrão.
     * O script inicial, se houver, roda em toda página carregada na aba, antes dos scripts dela.
     */
    public Aba abrir(Path arquivo, String scriptInicial) {
        return abrir(arquivo, scriptInicial, Duration.ofSeconds(3));
    }

    /** Como {@link #abrir(Path, String)}, com o limite de espera do Navegador (curto para os caminhos de falha). */
    public Aba abrir(Path arquivo, String scriptInicial, Duration limite) {
        Aba aba = novaAba(Seletores.padrao(), permissoesPadrao, limite);
        if (scriptInicial != null) {
            aba.pagina().context().addInitScript(scriptInicial);
        }
        // A carga da tela salva nao depende do limite de espera do Navegador (que pode ser curto).
        aba.pagina().navigate(arquivo.toAbsolutePath().toUri().toString(),
                new Page.NavigateOptions().setTimeout(30_000));
        return aba;
    }

    /**
     * Como {@link #abrir(Path, String, Duration)}, mas com seletores da configuração padrão trocados por outros
     * (para provar que um seletor reescrito para um controle proibido é recusado).
     */
    public Aba abrirComSeletores(Path arquivo, Map<String, String> trocas, Duration limite) {
        Seletores padrao = Seletores.padrao();
        Properties propriedades = new Properties();
        for (String chave : padrao.chaves()) {
            propriedades.setProperty(chave, padrao.get(chave));
        }
        propriedades.putAll(trocas);
        Aba aba = novaAba(Seletores.de(propriedades), permissoesPadrao, limite);
        aba.pagina().navigate(arquivo.toAbsolutePath().toUri().toString(),
                new Page.NavigateOptions().setTimeout(30_000));
        return aba;
    }

    /** Abre uma página sintética com seletores de teste. */
    public Aba html(String html, Properties seletores) {
        return html(html, seletores, permissoesPadrao);
    }

    public Aba html(String html, Properties seletores, Permissions permissoes) {
        Aba aba = novaAba(Seletores.de(seletores), permissoes);
        aba.pagina().setContent(html);
        return aba;
    }

    private Aba novaAba(Seletores seletores, Permissions permissoes) {
        return novaAba(seletores, permissoes, Duration.ofSeconds(3));
    }

    private Aba novaAba(Seletores seletores, Permissions permissoes, Duration limite) {
        BrowserContext contexto = browser.newContext();
        // Scripts externos das telas salvas (Angular, A4J) não rodam: o DOM salvo já é a tela renderizada.
        contexto.route("**/*", rota -> {
            // Nada sai para a internet (Google Tag Manager, favicon do SIAFI...): so atrasaria as telas locais.
            String url = rota.request().url();
            boolean externa = url.startsWith("http://") || url.startsWith("https://");
            // Estilos locais também não: ficam em pastas *_files fora do Git e só existem no computador de quem salvou a
            // tela. Com eles, o mesmo teste mudaria de resultado de máquina para máquina (classe "hidden" etc.).
            String tipo = rota.request().resourceType();
            if (externa || "script".equals(tipo) || "stylesheet".equals(tipo)) {
                rota.abort();
            } else {
                rota.resume();
            }
        });
        GuardaDialogos dialogos = new GuardaDialogos();
        dialogos.vigiar(contexto);
        Page pagina = contexto.newPage();
        return new Aba(pagina, new Navegador(pagina, seletores, dialogos, limite, permissoes), dialogos);
    }

    @Override
    public void close() {
        browser.close();
        playwright.close();
    }
}
