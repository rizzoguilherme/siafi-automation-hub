package br.tesouraria.siafi.dh.preenchimento;

/** Decide o que fazer com cada origem que a regra de Optante aceitou: o terminal pergunta no console, a janela num diálogo. */
public interface ConfirmadorOrigem {
    enum Decisao { USAR, PROXIMA, CANCELAR }

    Decisao decidir(BuscaOrigemService.Origem origem);

    /**
     * O credor não tem NP Optante que sirva: o usuário autoriza explicitamente a busca entre as NPs de outros credores?
     * {@code motivo} diz por que a busca no credor terminou sem origem. O padrão autoriza (testes e terminal).
     */
    default boolean autorizarOutroCredor(String motivo) {
        return true;
    }

    /**
     * Um aviso que o usuário precisa ver antes de a conferência continuar (favorecido da NE diferente do CNPJ, valor a
     * liquidar zerado). Falso cancela o Conferir. O padrão segue em frente (testes e terminal).
     */
    default boolean confirmarAviso(String aviso) {
        return true;
    }

    /**
     * A trava de Optante e Não Optante: o histórico do CNPJ contradiz a caixa marcada. Verdadeiro = o usuário confirma que a
     * marcação está certa e o Conferir segue; falso (o padrão da janela) cancela antes de ler qualquer tela do SIAFI. O
     * padrão daqui segue em frente (testes e terminal).
     */
    default boolean confirmarClassificacao(String alerta) {
        return true;
    }

    /**
     * O SIAFI está numa UG diferente da "UG da nota": o usuário autoriza trocar? O padrão **não** troca (testes e
     * terminal): a ferramenta nunca troca a UG sozinha.
     */
    default boolean confirmarTrocaDeUg(String ugAtual, String ugDesejada) {
        return false;
    }

    /** Cada passo da busca, em texto, para a janela mostrar em tempo real. O padrão ignora. */
    default void andamento(String texto) {}

    ConfirmadorOrigem SEMPRE_USAR = origem -> Decisao.USAR;
}
