package br.tesouraria.siafi.core.conexao;

public sealed interface ResultadoConexao {
    record Conectado(String titulo) implements ResultadoConexao {}

    record Falha(String motivo, Throwable causa) implements ResultadoConexao {}
}
