package br.tesouraria.siafi.core.telas;

/** Uma linha da lista "Documentos Hábeis encontrados" do CONDH, com os textos como a tela mostra. */
public record LinhaDh(String ugEmitente, String documentoHabil, String credor, String documentoOrigem,
                      String estado, String valorLiquido, String deducoes, String encargos) {}
