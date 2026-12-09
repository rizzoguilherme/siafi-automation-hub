package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import br.tesouraria.siafi.core.conexao.AbaInfo;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.SelecaoAba;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import br.tesouraria.siafi.core.seletores.Seletores;

/** Conexão com o Chrome da ferramenta. Fechar a sessão só desconecta: o Chrome do usuário continua aberto. */
public final class SessaoSiafi implements AutoCloseable {
    private final Playwright playwright;
    private final int porta;
    private final String idAoAbrir;
    private final Page pagina;
    private final Navegador navegador;

    private SessaoSiafi(Playwright playwright, int porta, String idAoAbrir, Page pagina, Navegador navegador) {
        this.playwright = playwright;
        this.porta = porta;
        this.idAoAbrir = idAoAbrir;
        this.pagina = pagina;
        this.navegador = navegador;
    }

    public static SessaoSiafi abrir(int porta, Duration limite, Permissions permissoes) {
        if (!ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2))) {
            throw new ParadaNoSiafiException("O Chrome da ferramenta não está aberto (porta " + porta
                    + " sem resposta). Use \"Abrir Chrome\".", null);
        }
        Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        try {
            Browser browser = playwright.chromium().connectOverCDP(
                    "http://127.0.0.1:" + porta,
                    new BrowserType.ConnectOverCDPOptions().setTimeout(5000));
            GuardaDialogos dialogos = new GuardaDialogos();
            List<Page> paginas = new ArrayList<>();
            List<AbaInfo> abas = new ArrayList<>();
            for (BrowserContext contexto : browser.contexts()) {
                dialogos.vigiar(contexto);
                for (Page pagina : contexto.pages()) {
                    paginas.add(pagina);
                    abas.add(new AbaInfo(pagina.url(), null));
                }
            }
            Optional<AbaInfo> escolhida = SelecaoAba.escolher(abas);
            if (escolhida.isEmpty()) {
                throw new ParadaNoSiafiException("Nenhuma aba de página aberta no Chrome da ferramenta. Abra o SIAFI e tente de novo.",
                        null);
            }
            Page pagina = paginas.get(abas.indexOf(escolhida.get()));
            String id = ChromeLauncher.idDoNavegador(porta, Duration.ofSeconds(2)).orElse("");
            return new SessaoSiafi(playwright, porta, id, pagina,
                    new Navegador(pagina, Seletores.padrao(), dialogos, limite, permissoes));
        } catch (RuntimeException e) {
            playwright.close();
            throw e;
        }
    }

    public Navegador navegador() {
        return navegador;
    }

    /**
     * Verdadeiro enquanto o Chrome da ferramenta continua o mesmo de quando a sessão abriu e a aba escolhida não foi
     * fechada. Compara o endereço de depuração do Chrome na porta (muda se o Chrome foi fechado e reaberto, mesmo na
     * mesma porta); é só HTTP com limite de tempo, então nunca trava, ao contrário de uma chamada ao Playwright sobre
     * um Chrome que morreu.
     */
    public boolean conectada() {
        try {
            return ChromeLauncher.idDoNavegador(porta, Duration.ofSeconds(1)).filter(idAoAbrir::equals).isPresent()
                    && !pagina.isClosed();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void close() {
        playwright.close();
    }
}
