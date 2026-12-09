package br.tesouraria.siafi.core.navegacao;

/**
 * Não foi possível abrir ou reabrir a sessão com o Chrome da ferramenta (Chrome fechado, aba fechada...). A janela
 * volta a Desconectada para o usuário reconectar, sem apagar o que ele digitou. A mensagem é para o usuário.
 */
public final class SessaoIndisponivelException extends RuntimeException {
    public SessaoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
