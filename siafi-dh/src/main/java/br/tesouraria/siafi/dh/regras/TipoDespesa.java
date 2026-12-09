package br.tesouraria.siafi.dh.regras;

public enum TipoDespesa {
    CONSUMO("DSP101", "1.1.5.6.1.01.00", "Conta de Estoque"),
    PERMANENTE("DSP201", "1.2.3.1.1.08.01", "Conta de Estoque"),
    SERVICO("DSP001", "3.3.2.3.1.99.00", "Conta de Variação Patrimonial Diminutiva");

    public static final String CONTA_A_PAGAR = "2.1.3.1.1.04.00";

    private final String situacao;
    private final String contaA;
    private final String rotuloContaA;

    TipoDespesa(String situacao, String contaA, String rotuloContaA) {
        this.situacao = situacao;
        this.contaA = contaA;
        this.rotuloContaA = rotuloContaA;
    }

    /** O nome que o usuário vê: Consumo, Permanente ou Serviço. */
    public String rotulo() {
        return switch (this) {
            case CONSUMO -> "Consumo";
            case PERMANENTE -> "Permanente";
            case SERVICO -> "Serviço";
        };
    }

    /** O tipo cuja situação (DSP101, DSP201, DSP001) abre o texto dado; vazio se não é nenhuma delas. */
    public static java.util.Optional<TipoDespesa> daSituacao(String situacao) {
        String limpa = situacao == null ? "" : situacao.strip().toUpperCase(java.util.Locale.ROOT);
        for (TipoDespesa t : values()) {
            if (limpa.startsWith(t.situacao)) {
                return java.util.Optional.of(t);
            }
        }
        return java.util.Optional.empty();
    }

    public String situacao() {
        return situacao;
    }

    public String contaA() {
        return contaA;
    }

    public String rotuloContaA() {
        return rotuloContaA;
    }
}
