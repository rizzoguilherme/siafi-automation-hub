package br.tesouraria.siafi.dh.preenchimento;

/** O usuário cancelou na escolha da origem. Não é parada do SIAFI: nada foi preenchido. */
public final class CanceladoPeloUsuarioException extends RuntimeException {
    public CanceladoPeloUsuarioException() {
        super("Cancelado. Nada foi preenchido.");
    }
}
