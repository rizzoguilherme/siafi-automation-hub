package br.tesouraria.siafi.core.conexao;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class SiafiConnection {
    private SiafiConnection() {}

    /** Conecta uma vez, lê só o título da primeira aba de página e desconecta. Não navega, não clica, não digita. */
    public static ResultadoConexao lerTitulo(int porta) {
        try {
            return ler(porta);
        } catch (RuntimeException e) {
            return new ResultadoConexao.Falha("Não foi possível conectar ao Chrome da ferramenta. "
                    + "Feche o Chrome aberto pela ferramenta e clique em Abrir Chrome de novo. ("
                    + e.getClass().getSimpleName() + ")", e);
        }
    }

    private static ResultadoConexao ler(int porta) {
        if (!ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2))) {
            return new ResultadoConexao.Falha(
                    "O Chrome da ferramenta não está aberto (porta " + porta + " sem resposta). Use \"Abrir Chrome\".",
                    null);
        }
        Playwright.CreateOptions opcoes = new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
        try (Playwright playwright = Playwright.create(opcoes)) {
            Browser browser = playwright.chromium().connectOverCDP(
                    "http://127.0.0.1:" + porta,
                    new BrowserType.ConnectOverCDPOptions().setTimeout(5000));
            List<Page> paginas = new ArrayList<>();
            List<AbaInfo> abas = new ArrayList<>();
            for (BrowserContext contexto : browser.contexts()) {
                // Sem ouvinte, o Playwright aceita/descarta diálogos JavaScript sozinho (inclusive beforeunload),
                // o que responderia ao SIAFI no lugar do usuário. O ouvinte vazio deixa o diálogo aberto.
                contexto.onDialog(d -> { });
                for (Page pagina : contexto.pages()) {
                    paginas.add(pagina);
                    abas.add(new AbaInfo(pagina.url(), null));
                }
            }
            Optional<AbaInfo> escolhida = SelecaoAba.escolher(abas);
            if (escolhida.isEmpty()) {
                return new ResultadoConexao.Falha(
                        "Nenhuma aba de página aberta no Chrome da ferramenta. Abra o SIAFI e tente de novo.", null);
            }
            // title() só na aba escolhida: uma aba interna fechando não pode derrubar a leitura.
            String titulo = paginas.get(abas.indexOf(escolhida.get())).title();
            return new ResultadoConexao.Conectado(titulo == null || titulo.isBlank() ? "(sem título)" : titulo);
        }
    }
}
