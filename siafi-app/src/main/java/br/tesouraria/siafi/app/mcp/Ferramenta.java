package br.tesouraria.siafi.app.mcp;

import com.google.gson.JsonObject;

/** Uma ferramenta oferecida pelo servidor MCP: nome, explicação, formato dos argumentos e a ação, que devolve texto. */
public record Ferramenta(String nome, String descricao, JsonObject argumentos, boolean soLeitura, Acao acao) {
    @FunctionalInterface
    public interface Acao {
        String executar(JsonObject argumentos);
    }
}
