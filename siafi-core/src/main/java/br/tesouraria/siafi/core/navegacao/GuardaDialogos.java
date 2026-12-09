package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.BrowserContext;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Registra o texto do último diálogo JavaScript (alert/confirm/beforeunload) sem responder a ele.
 * Com um ouvinte registrado, o Playwright não aceita nem descarta o diálogo: ele fica aberto até o usuário agir.
 * O texto vale até a próxima operação que der certo (se deu certo, não há diálogo bloqueando).
 */
public final class GuardaDialogos {
    private final AtomicReference<String> ultimo = new AtomicReference<>();

    public void vigiar(BrowserContext contexto) {
        contexto.onDialog(dialogo -> registrar(dialogo.message()));
    }

    void registrar(String mensagem) {
        ultimo.set(mensagem == null || mensagem.isBlank() ? "(aviso sem texto)" : mensagem);
    }

    public Optional<String> pendente() {
        return Optional.ofNullable(ultimo.get());
    }

    public void limpar() {
        ultimo.set(null);
    }
}
