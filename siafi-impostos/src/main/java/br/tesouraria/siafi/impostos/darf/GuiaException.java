package br.tesouraria.siafi.impostos.darf;

/** A guia não pôde ser lida ou não passou numa conferência. A mensagem diz o campo. */
public class GuiaException extends RuntimeException {
    public GuiaException(String mensagem) {
        super(mensagem);
    }

    public GuiaException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }

    /** O CNPJ da guia é diferente do da unidade escolhida. A mensagem não traz o número. */
    public static final class DeOutroCnpj extends GuiaException {
        private final String cnpjDaGuia;

        public DeOutroCnpj(String cnpjDaGuia) {
            super("a guia não é do CNPJ da unidade escolhida");
            this.cnpjDaGuia = cnpjDaGuia;
        }

        /** Os 14 números do CNPJ lido da guia (para achar a outra unidade; nunca vai para mensagem ou log). */
        public String cnpjDaGuia() {
            return cnpjDaGuia;
        }
    }
}
