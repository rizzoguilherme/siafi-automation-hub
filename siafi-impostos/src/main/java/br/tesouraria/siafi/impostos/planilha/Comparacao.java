package br.tesouraria.siafi.impostos.planilha;

import java.util.List;

/** Saída de {@link PlanilhaImpostos#comparar}: um resultado por NP do GERCOMP e as linhas da planilha que não são NP. */
public record Comparacao(List<Resultado> resultados, List<LinhaImposto> linhasNaoNp) {}
