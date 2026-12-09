package br.tesouraria.siafi.core.conexao;

/** A ferramenta não pode seguir sem o usuário (por exemplo, o login no gov.br): diz o que fazer e espera o Continuar. */
public record AguardaUsuario(String mensagem) {}
