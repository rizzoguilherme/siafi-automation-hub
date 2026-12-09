package br.tesouraria.siafi.core.telas;

/** O que a regra de origem precisa do detalhe da DH. A Observação vai como a tela mostra, sem normalizar. */
public record DetalheDh(String numero, String observacao, boolean temAbaDeducao) {}
