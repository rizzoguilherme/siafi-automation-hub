package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * O mínimo do protocolo MCP por entrada e saída padrão: uma mensagem JSON por linha, com initialize, ping, tools/list e
 * tools/call. Atende um pedido por vez, na mesma thread (o Playwright não aceita outra). Não abre porta de rede.
 */
public final class ServidorMcp {
    /** Versões com o initialize, da mais nova para a mais antiga. */
    static final List<String> VERSOES = List.of("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05");

    private static final int JSON_INVALIDO = -32700;
    private static final int PEDIDO_INVALIDO = -32600;
    private static final int METODO_DESCONHECIDO = -32601;
    private static final int ARGUMENTO_INVALIDO = -32602;

    private final Map<String, Ferramenta> ferramentas = new LinkedHashMap<>();
    private final String instrucoes;
    private final Consumer<Throwable> aoFalhar;

    public ServidorMcp(List<Ferramenta> ferramentas, String instrucoes, Consumer<Throwable> aoFalhar) {
        ferramentas.forEach(f -> this.ferramentas.put(f.nome(), f));
        this.instrucoes = instrucoes;
        this.aoFalhar = aoFalhar;
    }

    /** Atende até a entrada fechar. */
    public void atender(InputStream entrada, OutputStream saida) throws IOException {
        BufferedReader leitor = new BufferedReader(new InputStreamReader(entrada, StandardCharsets.UTF_8));
        for (String linha = leitor.readLine(); linha != null; linha = leitor.readLine()) {
            if (linha.isBlank()) {
                continue;
            }
            JsonObject resposta = responder(linha);
            if (resposta != null) {
                saida.write((resposta + "\n").getBytes(StandardCharsets.UTF_8));
                saida.flush();
            }
        }
    }

    /** A resposta a uma mensagem; nulo se for uma notificação (sem id), que não se responde. */
    JsonObject responder(String linha) {
        JsonElement lido;
        try {
            lido = JsonParser.parseString(linha);
        } catch (JsonParseException e) {
            return erro(JsonNull.INSTANCE, JSON_INVALIDO, "A mensagem não é um JSON válido.");
        }
        if (!lido.isJsonObject() || !ehTexto(lido.getAsJsonObject().get("method"))) {
            return erro(JsonNull.INSTANCE, PEDIDO_INVALIDO, "Falta o método.");
        }
        JsonObject pedido = lido.getAsJsonObject();
        JsonElement id = pedido.get("id");
        if (id == null || id.isJsonNull()) {
            return null;
        }
        JsonObject parametros = objeto(pedido.get("params"));
        return switch (pedido.get("method").getAsString()) {
            case "initialize" -> sucesso(id, inicio(parametros));
            case "ping" -> sucesso(id, new JsonObject());
            case "tools/list" -> sucesso(id, lista());
            case "tools/call" -> chamar(id, parametros);
            default -> erro(id, METODO_DESCONHECIDO, "Método desconhecido.");
        };
    }

    private JsonObject inicio(JsonObject parametros) {
        String pedida = ehTexto(parametros.get("protocolVersion")) ? parametros.get("protocolVersion").getAsString() : "";
        JsonObject capacidades = new JsonObject();
        capacidades.add("tools", new JsonObject());
        JsonObject servidor = new JsonObject();
        servidor.addProperty("name", "siafi-automation-hub");
        servidor.addProperty("version", "1");
        JsonObject r = new JsonObject();
        r.addProperty("protocolVersion", VERSOES.contains(pedida) ? pedida : VERSOES.get(0));
        r.add("capabilities", capacidades);
        r.add("serverInfo", servidor);
        r.addProperty("instructions", instrucoes);
        return r;
    }

    private JsonObject lista() {
        JsonArray todas = new JsonArray();
        for (Ferramenta f : ferramentas.values()) {
            JsonObject notas = new JsonObject();
            notas.addProperty("readOnlyHint", f.soLeitura());
            JsonObject j = new JsonObject();
            j.addProperty("name", f.nome());
            j.addProperty("description", f.descricao());
            j.add("inputSchema", f.argumentos());
            j.add("annotations", notas);
            todas.add(j);
        }
        JsonObject r = new JsonObject();
        r.add("tools", todas);
        return r;
    }

    private JsonObject chamar(JsonElement id, JsonObject parametros) {
        Ferramenta f = ehTexto(parametros.get("name")) ? ferramentas.get(parametros.get("name").getAsString()) : null;
        if (f == null) {
            return erro(id, ARGUMENTO_INVALIDO, "Ferramenta desconhecida.");
        }
        try {
            return sucesso(id, resultado(f.acao().executar(objeto(parametros.get("arguments"))), false));
        } catch (ParadaNoSiafiException | IllegalArgumentException e) {
            return sucesso(id, resultado("PAROU: " + e.getMessage(), true));
        } catch (RuntimeException e) {
            aoFalhar.accept(e);
            return sucesso(id, resultado("PAROU: erro inesperado (" + e.getClass().getSimpleName()
                    + "). Confira a tela do SIAFI e o log técnico antes de tentar de novo.", true));
        }
    }

    private static JsonObject resultado(String texto, boolean falhou) {
        JsonObject parte = new JsonObject();
        parte.addProperty("type", "text");
        parte.addProperty("text", texto);
        JsonArray conteudo = new JsonArray();
        conteudo.add(parte);
        JsonObject r = new JsonObject();
        r.add("content", conteudo);
        r.addProperty("isError", falhou);
        return r;
    }

    private static JsonObject sucesso(JsonElement id, JsonObject resultado) {
        JsonObject r = envelope(id);
        r.add("result", resultado);
        return r;
    }

    private static JsonObject erro(JsonElement id, int codigo, String mensagem) {
        JsonObject e = new JsonObject();
        e.addProperty("code", codigo);
        e.addProperty("message", mensagem);
        JsonObject r = envelope(id);
        r.add("error", e);
        return r;
    }

    private static JsonObject envelope(JsonElement id) {
        JsonObject r = new JsonObject();
        r.addProperty("jsonrpc", "2.0");
        r.add("id", id);
        return r;
    }

    private static JsonObject objeto(JsonElement e) {
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
    }

    private static boolean ehTexto(JsonElement e) {
        return e instanceof JsonPrimitive p && p.isString();
    }
}
