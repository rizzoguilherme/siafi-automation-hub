package br.tesouraria.siafi.impostos.planilha;

/** Falha ao ler ou gravar a planilha de impostos. A mensagem já é para o usuário. */
public class PlanilhaException extends RuntimeException {
    public PlanilhaException(String mensagem) {
        super(mensagem);
    }

    public PlanilhaException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
