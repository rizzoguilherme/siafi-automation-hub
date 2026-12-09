package br.tesouraria.siafi.dh.deducao;

/**
 * Dados da dedução do Não Optante informados no Pedido. O percentual é guardado na forma canônica
 * da lista fechada (ex.: "2,2"). Código (4 dígitos) e natureza (5 dígitos) podem ficar vazios: vale então o da NP de
 * origem, desde que seja do mesmo CNPJ do pedido (a conferência fica em {@code DhService} e no preenchimento da aba).
 * Preenchidos, têm que ter exatamente o número de dígitos.
 * Vencimento e pagamento são opcionais: nulos, valem o dia 20 do mês seguinte (ver {@link DatasDeducao}); só o
 * pagamento nulo, vale o vencimento.
 */
public record DadosDeducao(String percentual, String codigo, String natureza, java.time.LocalDate vencimento,
                           java.time.LocalDate pagamento) {

    public DadosDeducao(String percentual, String codigo, String natureza) {
        this(percentual, codigo, natureza, null, null);
    }

    public DadosDeducao {
        percentual = TributosDeducao.normalizarPercentual(percentual);
        codigo = codigo == null ? "" : codigo.strip();
        natureza = natureza == null ? "" : natureza.strip();
        if (!codigo.isEmpty() && !codigo.matches("\\d{4}")) {
            throw new IllegalArgumentException("O Código de Recolhimento deve ter exatamente 4 dígitos (ou ficar vazio para usar o da NP de origem).");
        }
        if (!natureza.isEmpty() && !natureza.matches("\\d{5}")) {
            throw new IllegalArgumentException("A Natureza de Rendimento deve ter exatamente 5 dígitos (ou ficar vazia para usar a da NP de origem).");
        }
    }

    /** O Código ficou vazio: vale o da NP de origem. */
    public boolean codigoDaOrigem() {
        return codigo.isEmpty();
    }

    /** A Natureza ficou vazia: vale a da NP de origem. */
    public boolean naturezaDaOrigem() {
        return natureza.isEmpty();
    }

    /** Algum dos dois vale o da NP de origem (a origem então precisa ser do mesmo CNPJ do pedido). */
    public boolean usaDadosDaOrigem() {
        return codigoDaOrigem() || naturezaDaOrigem();
    }
}
