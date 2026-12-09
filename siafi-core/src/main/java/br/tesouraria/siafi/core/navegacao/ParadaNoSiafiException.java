package br.tesouraria.siafi.core.navegacao;

/** A ferramenta parou: diz onde parou e o que o SIAFI respondeu (pode ser nulo). Nunca é repetida sozinha. */
public final class ParadaNoSiafiException extends RuntimeException {
    private final String onde;
    private final String respostaSiafi;
    private final boolean semEfeito;
    private final boolean cliqueSemResposta;

    public ParadaNoSiafiException(String onde, String respostaSiafi) {
        this(onde, respostaSiafi, false, false);
    }

    private ParadaNoSiafiException(String onde, String respostaSiafi, boolean semEfeito, boolean cliqueSemResposta) {
        super(respostaSiafi == null || respostaSiafi.isBlank() ? onde : onde + " O SIAFI respondeu: " + respostaSiafi);
        this.onde = onde;
        this.respostaSiafi = respostaSiafi;
        this.semEfeito = semEfeito;
        this.cliqueSemResposta = cliqueSemResposta;
    }

    /** O clique foi dado, mas a tela não respondeu a tempo: o SIAFI pode já ter aceitado, então o clique nunca se repete. */
    public static ParadaNoSiafiException cliqueSemResposta(String onde, String respostaSiafi) {
        return new ParadaNoSiafiException(onde, respostaSiafi, false, true);
    }

    /** Esta mesma parada, marcada como "nada foi escrito no SIAFI": o usuário pode corrigir e tentar de novo. */
    public ParadaNoSiafiException comoSemEfeito() {
        return new ParadaNoSiafiException(onde, respostaSiafi, true, cliqueSemResposta);
    }

    /** Parada por clique sem resposta a tempo: quem retoma só espera e lê a tela, sem clicar de novo. */
    public boolean cliqueSemResposta() {
        return cliqueSemResposta;
    }

    public boolean semEfeito() {
        return semEfeito;
    }

    public String onde() {
        return onde;
    }

    public String respostaSiafi() {
        return respostaSiafi;
    }
}
