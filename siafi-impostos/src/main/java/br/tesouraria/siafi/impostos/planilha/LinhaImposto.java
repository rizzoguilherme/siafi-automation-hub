package br.tesouraria.siafi.impostos.planilha;

/** Uma linha da planilha de impostos. {@code np} é nulo em linhas que não são NP (ex.: "FL"). Valor em centavos. */
public record LinhaImposto(int linha, Integer conta, Integer np, String cnpj, long valorCentavos, String obs, String nome) {}
