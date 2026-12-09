package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;

import java.util.List;
import java.util.function.Consumer;

/** O que o coordenador precisa da tela. Todas as chamadas chegam na thread da interface. */
public interface LiquidacaoView {
    /** Como uma mensagem deve aparecer: neutra, de sucesso ou de parada. */
    enum Tom { NEUTRO, OK, ERRO }

    /** Lê o formulário; lança IllegalArgumentException com o texto para o usuário. */
    EntradaDh lerEntrada();

    boolean naoOptante();

    /** Os três campos da dedução do Não Optante. Padrão vazio: quem só cuida de Optante não precisa implementar. */
    default String percentual() { return ""; }

    default String codigoRecolhimento() { return ""; }

    default String naturezaRendimento() { return ""; }

    /** O Conferir leu uma NE com vários subelementos: a tela abre a divisão do valor, para o usuário ajustar. */
    default void divisaoNecessaria(br.tesouraria.siafi.dh.fluxo.DivisaoNecessariaException divisao) {
    }

    void confirmarEdicao();

    void limparFormulario();

    void mensagemEntrada(String texto, Tom tom);

    void mensagemConexao(String texto, Tom tom);

    /**
     * O apelido que os dados locais lembram para este CNPJ. A tela só o põe no campo se o CNPJ digitado ainda for esse
     * e o campo do apelido estiver vazio: é sugestão, nunca sobrescreve o que o usuário digitou.
     */
    void sugerirApelido(String cnpj, String apelido);

    /**
     * O que os dados locais lembram da NE digitada (só informação; o Conferir sempre relê o CONNE). Texto vazio
     * esconde a dica. A tela ignora a resposta se a NE do campo já mudou.
     */
    void mostrarNeLembrada(String neFormatada, String texto);

    /**
     * O CNPJ do favorecido desta NE, como o CONNE mostrou numa leitura anterior. A tela só o põe no campo do CNPJ se a NE
     * do campo ainda é essa e o CNPJ está vazio: nunca sobrescreve o que o usuário digitou.
     */
    default void sugerirCnpj(String neFormatada, String cnpj) {
    }

    /**
     * A NP da última DH registrada que os dados locais conhecem para esta NE (ou, sem ela, para este CNPJ). Só sugestão,
     * com botão "Usar": nunca preenche o campo sozinha. NP vazia esconde a dica; a tela ignora a resposta se a NE ou o
     * CNPJ do campo já mudaram.
     */
    default void sugerirOrigem(String neFormatada, String cnpj, String np) {
    }

    /**
     * Até 3 NPs já feitas do mesmo CNPJ, cada uma com o tipo (Consumo, Permanente, Serviço) e a origem (feita pela ferramenta
     * ou varrida do SIAFI), para o usuário escolher com o botão "Usar". Por padrão, só a primeira, pelo método antigo.
     */
    default void sugerirOrigens(String neFormatada, String cnpj, List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origens) {
        sugerirOrigem(neFormatada, cnpj, origens.isEmpty() ? "" : origens.get(0).np());
    }

    /** Aviso fixo no rodapé, visível em qualquer etapa. Texto vazio apaga. */
    void avisoRodape(String texto, Tom tom);

    void resumoAoVivo(String linha);

    void resumoPronto(Resumo resumo, List<String> leitura);

    void limparResumo();

    void detalheDeTela(String texto);

    /**
     * O que a ferramenta conferiu numa tela do incdh, item por item. A janela mostra cada item com selo e cor; quem só
     * sabe mostrar texto recebe o texto corrido de sempre.
     */
    default void resultadoDeTela(br.tesouraria.siafi.dh.preenchimento.ResultadoTela resultado) {
        detalheDeTela(resultado.paraTexto());
    }

    void limparDetalhes();

    /** O Chrome da ferramenta está abrindo: Abrir Chrome e Conectar ficam desabilitados até acabar. */
    void conexaoOcupada(boolean ocupada);

    /** O {@code JanelaController} mudou: a tela reaplica botões, etapa e andamento. */
    void estadoMudou();

    void pedirConfirmacaoDoPreencher(Consumer<Boolean> resposta);

    ConfirmadorOrigem confirmador();

    /** A linha de "Registrar n° NP" (vazia apaga). */
    default void mensagemRegistro(String texto, Tom tom) {}

    /** Uma pergunta no painel da tela; {@code resposta} recebe o índice do botão. */
    default void perguntar(String titulo, String corpo, List<String> botoes, int padrao, Consumer<Integer> resposta) {
        resposta.accept(padrao);
    }
}
