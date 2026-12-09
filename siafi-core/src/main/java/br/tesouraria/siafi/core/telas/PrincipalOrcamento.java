package br.tesouraria.siafi.core.telas;

import java.util.List;

/** O que se lê da aba Principal Com Orçamento da DH. A ferramenta só lê e exibe; nada aqui é alterado. */
public record PrincipalOrcamento(String situacao, String temContrato, List<ItemEmpenho> itens) {}
