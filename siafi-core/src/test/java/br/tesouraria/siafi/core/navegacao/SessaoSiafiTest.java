package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.ChromeLocator;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessaoSiafiTest {
    private static final Permissions SEM_PERMISSOES =
            new Permissions(java.util.Set.of(), java.util.Set.of(), java.util.Set.of(), java.util.Set.of(),
                    java.util.Map.of(), java.util.Set.of(), java.util.Set.of());

    Process chrome;
    Path perfil;

    static boolean chromeDisponivel() {
        return ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).isPresent();
    }

    private static int portaLivre() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @AfterEach
    void encerrar() throws Exception {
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

    @Test
    void portaFechadaParaComAviso() throws IOException {
        int livre = portaLivre();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> SessaoSiafi.abrir(livre, Duration.ofSeconds(2), SEM_PERMISSOES));
        assertTrue(e.getMessage().contains("não está aberto"), e.getMessage());
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void conectaEFecharASessaoNaoFechaOChrome() throws Exception {
        int porta = portaLivre();
        perfil = Files.createTempDirectory("siafi-automation-hub-teste");
        Path exe = ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).orElseThrow();
        chrome = ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, porta, perfil, List.of(
                "--headless=new", "data:text/html;charset=utf-8,%3Cp%3Eola%3C/p%3E")));
        assertTrue(ChromeLauncher.aguardarPorta(porta, Duration.ofSeconds(20)));

        // O laço espera a aba carregar; só existe no teste, a ferramenta real não repete sozinha.
        SessaoSiafi sessao = null;
        for (int i = 0; i < 20 && sessao == null; i++) {
            try {
                sessao = SessaoSiafi.abrir(porta, Duration.ofSeconds(3), SEM_PERMISSOES);
            } catch (ParadaNoSiafiException ainda) {
                Thread.sleep(300);
            }
        }
        assertNotNull(sessao, "não conectou ao Chrome de teste");
        try (SessaoSiafi aberta = sessao) {
            assertNotNull(aberta.navegador());
        }
        assertTrue(ChromeLauncher.portaResponde(porta, Duration.ofSeconds(2)),
                "a ferramenta não pode fechar o Chrome do usuário");
    }

    @Test
    @EnabledIf("chromeDisponivel")
    void conectadaDeixaDeSerVerdadeiraQuandoOChromeMorre() throws Exception {
        int porta = portaLivre();
        perfil = Files.createTempDirectory("siafi-automation-hub-teste");
        Path exe = ChromeLocator.localizar(br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.candidatos(System.getenv())).orElseThrow();
        chrome = ChromeLauncher.iniciar(ChromeLauncher.montarComando(exe, porta, perfil, List.of(
                "--headless=new", "data:text/html;charset=utf-8,%3Cp%3Eola%3C/p%3E")));
        assertTrue(ChromeLauncher.aguardarPorta(porta, Duration.ofSeconds(20)));

        SessaoSiafi sessao = null;
        for (int i = 0; i < 20 && sessao == null; i++) {
            try {
                sessao = SessaoSiafi.abrir(porta, Duration.ofSeconds(3), SEM_PERMISSOES);
            } catch (ParadaNoSiafiException ainda) {
                Thread.sleep(300);
            }
        }
        assertNotNull(sessao, "não conectou ao Chrome de teste");
        try (SessaoSiafi aberta = sessao) {
            assertTrue(aberta.conectada());
            chrome.descendants().forEach(ProcessHandle::destroyForcibly);
            chrome.destroyForcibly();
            long fim = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (aberta.conectada() && System.nanoTime() < fim) {
                Thread.sleep(200);
            }
            org.junit.jupiter.api.Assertions.assertFalse(aberta.conectada(),
                    "com o Chrome morto a sessão não pode continuar parecendo viva");
        }
    }
}
