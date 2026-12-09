package br.tesouraria.siafi.impostos.conferencia;

import java.util.function.Consumer;

/**
 * O que a conferência conta enquanto trabalha (para a tela mostrar o andamento). Sem CNPJ: só número da NP,
 * nome do favorecido da planilha e valor, que a tela já mostra ao usuário.
 */
public interface Andamento {
    Andamento NENHUM = new Andamento() {
        @Override public void etapa(String texto) {}
        @Override public void total(int nps) {}
        @Override public void npLida(NpLida lida) {}
    };

    /** Uma frase do que está sendo feito agora. */
    void etapa(String texto);

    /**
     * Um aviso pontual que o usuário precisa ver até o fim (por exemplo, por que o progresso foi descartado). A tela o
     * mantém visível; por padrão cai na etapa.
     */
    default void aviso(String texto) { etapa(texto); }

    /** Quantas NPs distintas o GERCOMP trouxe (chamado uma vez, antes de ler a primeira). */
    void total(int nps);

    /** O usuário pediu para parar: a conferência confere isto entre uma NP e outra (nunca no meio de um passo). */
    default boolean interrompido() { return false; }

    /**
     * Quanto levou a leitura de uma NP no SIAFI e de cada etapa dela (abrir NP, aba Dedução, Pré-Doc, voltar). Só para
     * NPs lidas de fato; as reaproveitadas da retomada não geram este evento. Só tempos, sem dado da NP.
     */
    default void tempoNp(int np, long duracaoMs, java.util.Map<String, Long> msPorEtapa) {}

    /**
     * Em que passo da conferência está (ids de {@code ConferenciaImpostosService.PASSO_*}); {@code detalhe} pode ser vazio.
     * Por padrão não faz nada: quem não mostra passos não precisa implementar.
     */
    default void passo(String id, String detalhe) {}

    /** Uma NP acabou de ser lida no SIAFI e comparada com a planilha. */
    void npLida(NpLida lida);

    /** Só as frases (comportamento antigo de {@code Consumer<String>}). */
    static Andamento deAvisos(Consumer<String> avisar) {
        return new Andamento() {
            @Override public void etapa(String texto) { avisar.accept(texto); }
            @Override public void total(int nps) {}
            @Override public void npLida(NpLida lida) {}
        };
    }

    /** {@code favorecido} é o nome da linha da planilha casada com a NP (vazio se nenhuma). */
    record NpLida(int np, int ano, String favorecido, long valorCentavos, Situacao situacao, String motivo) {
        public enum Situacao { CONFERE, DIVERGE, OUTRO_ANO }
    }
}
