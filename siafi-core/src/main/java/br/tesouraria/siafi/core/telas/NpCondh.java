package br.tesouraria.siafi.core.telas;

/**
 * Uma NP realizada na lista do CONDH por credor. {@code pagina} (a partir de 1) e {@code indice} (a partir de 0, dentro
 * da página) dizem onde ela está na lista. Espelha {@code NpCondh} de scripts/siafi_core/telas/condh.py.
 */
public record NpCondh(int numero, int ano, long valorCentavos, int pagina, int indice) {}
