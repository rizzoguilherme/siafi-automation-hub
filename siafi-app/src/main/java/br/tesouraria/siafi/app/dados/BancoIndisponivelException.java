package br.tesouraria.siafi.app.dados;

/** O banco local não pôde ser aberto ou usado. A ferramenta segue funcionando sem ele; a mensagem é para o usuário. */
public final class BancoIndisponivelException extends RuntimeException {
    public BancoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
