package br.tesouraria.siafi.app.ui.impostos;

/** As perguntas que a tela Impostos faz ao usuário no painel da própria janela (só na thread da interface). */
interface Confirmador {
    /**
     * Pergunta "executar mesmo assim?"; só chama {@code aoConfirmar} se o usuário confirmar (Cancelar é o padrão) e
     * {@code aoResolver} sempre, depois de qualquer resposta (o cartão usa para liberar o clique seguinte).
     */
    default void perguntar(String titulo, String corpo, Runnable aoConfirmar, Runnable aoResolver) {
        perguntar(titulo, corpo, "Executar mesmo assim", aoConfirmar, aoResolver);
    }

    /** Como a de cima, com outro rótulo no botão que confirma (o outro é sempre Cancelar, o padrão). */
    void perguntar(String titulo, String corpo, String rotuloConfirmar, Runnable aoConfirmar, Runnable aoResolver);

    /** Mostra uma mensagem com um botão OK. */
    void avisar(String titulo, String corpo);
}
