package br.tesouraria.siafi.core.calendario;

/** Falta o arquivo de feriados do ano: assumir "sem feriados" daria um vencimento errado. */
public class FeriadosAusentesException extends RuntimeException {
    private final int ano;

    public FeriadosAusentesException(int ano) {
        super("Não há arquivo de feriados de " + ano + ". Crie " + ano + ".txt na pasta de feriados.");
        this.ano = ano;
    }

    public int ano() {
        return ano;
    }
}
