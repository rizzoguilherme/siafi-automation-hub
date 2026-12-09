package br.tesouraria.siafi.dh.regras;

import java.util.List;

public record Avaliacao(boolean aceita, List<String> motivos) {}
