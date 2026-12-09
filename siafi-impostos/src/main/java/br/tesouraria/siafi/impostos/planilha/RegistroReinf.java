package br.tesouraria.siafi.impostos.planilha;

/** Um pagamento a declarar no Reinf R-4020: sai de uma linha do Pré-Doc da Dedução de uma NP. */
public record RegistroReinf(int np, String cnpj, String natureza, String dataEmissao, String observacao,
                            long baseCentavos, long totalCentavos, String nome) {
    public RegistroReinf comNome(String novoNome) {
        return new RegistroReinf(np, cnpj, natureza, dataEmissao, observacao, baseCentavos, totalCentavos, novoNome);
    }
}
