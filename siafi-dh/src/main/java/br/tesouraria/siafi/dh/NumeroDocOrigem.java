package br.tesouraria.siafi.dh;

public final class NumeroDocOrigem {
    /** Limite (maxlength) do campo na tela real; na hora de preencher vale o limite lido do próprio campo. */
    public static final int LIMITE_PADRAO = 17;

    private NumeroDocOrigem() {}

    /** NF.número.APELIDO. Se passar do limite do campo, lança: truncar mudaria o apelido sem o usuário ver. */
    public static String montar(String numeroNf, String apelido, int limite) {
        String numero = "NF." + numeroNf + "." + apelido;
        if (numero.length() > limite) {
            throw new IllegalArgumentException("O número " + numero + " tem " + numero.length()
                    + " caracteres e o campo aceita " + limite + "; encurte o apelido.");
        }
        return numero;
    }
}
