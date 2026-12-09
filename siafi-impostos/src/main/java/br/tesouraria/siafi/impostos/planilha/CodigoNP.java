package br.tesouraria.siafi.impostos.planilha;

/** Código de recolhimento (DARF) de uma dedução de NP, com o valor e o CNPJ do recolhedor. */
public record CodigoNP(int np, String codigo, long valorCentavos, String cnpj) {}
