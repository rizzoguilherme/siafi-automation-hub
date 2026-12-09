package br.tesouraria.siafi.core.conexao;

import com.microsoft.playwright.Page;

/** Resultado de conferir o login da Receita: a ferramenta nunca faz login, só confere. */
public sealed interface ResultadoLogin {
    record Logado(Page pagina) implements ResultadoLogin {}

    record Aguarda(AguardaUsuario aviso) implements ResultadoLogin {}
}
