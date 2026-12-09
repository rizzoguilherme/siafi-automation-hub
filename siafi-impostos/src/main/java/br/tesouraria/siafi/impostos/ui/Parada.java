package br.tesouraria.siafi.impostos.ui;

/** Onde o cartão parou e o que o SIAFI respondeu (guardado como veio). */
public record Parada(String tela, String passo, String mensagem) { }
