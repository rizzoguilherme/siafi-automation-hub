package br.tesouraria.siafi.impostos.planilha;

import java.util.List;

/** Resultado da comparação de uma NP do GERCOMP com a planilha. {@code linhas} são números de linha (1 = cabeçalho). */
public record Resultado(Lancamento lancamento, List<Integer> linhas, boolean confere, String motivo) {}
