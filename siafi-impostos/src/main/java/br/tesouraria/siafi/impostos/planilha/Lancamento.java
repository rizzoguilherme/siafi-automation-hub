package br.tesouraria.siafi.impostos.planilha;

/** Uma NP lida do GERCOMP. {@code pagina} e {@code indice} dizem onde reabri-la no resultado. */
public record Lancamento(int np, int ano, String cnpj, long valorCentavos, String codigo, int pagina, int indice) {
    public Lancamento(int np, int ano, String cnpj, long valorCentavos, String codigo) {
        this(np, ano, cnpj, valorCentavos, codigo, 1, 0);
    }
}
