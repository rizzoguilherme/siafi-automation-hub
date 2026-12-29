package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServidorMcpTest {
    private final List<Throwable> falhas = new ArrayList<>();
    private final ServidorMcp servidor = new ServidorMcp(List.of(
            new Ferramenta("eco", "Repete", new JsonObject(), true, a -> "Olá, " + a.get("nome").getAsString() + "\nção"),
            new Ferramenta("para", "Para", new JsonObject(), true, a -> {
                throw new ParadaNoSiafiException("A tela mudou.", null);
            }),
            new Ferramenta("quebra", "Quebra", new JsonObject(), false, a -> {
                throw new IllegalStateException("CNPJ 11222333000181");
            })), "instruções", falhas::add);

    private JsonObject pedir(String metodo, String parametros) {
        return servidor.responder("{\"jsonrpc\":\"2.0\",\"id\":7,\"method\":\"" + metodo + "\",\"params\":" + parametros + "}");
    }

    private JsonObject chamar(String nome) {
        return pedir("tools/call", "{\"name\":\"" + nome + "\",\"arguments\":{\"nome\":\"Ana\"}}");
    }

    private static String texto(JsonObject resposta) {
        return resposta.getAsJsonObject("result").getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
    }

    @Test
    void apresentaSeNaVersaoPedidaOuNaMaisNovaQueConhece() {
        JsonObject r = pedir("initialize", "{\"protocolVersion\":\"2025-06-18\"}").getAsJsonObject("result");
        assertEquals("2025-06-18", r.get("protocolVersion").getAsString());
        assertTrue(r.getAsJsonObject("capabilities").has("tools"));
        assertEquals("instruções", r.get("instructions").getAsString());
        assertEquals("2025-11-25", pedir("initialize", "{\"protocolVersion\":\"1999-01-01\"}").getAsJsonObject("result")
                .get("protocolVersion").getAsString());
    }

    @Test
    void listaAsFerramentasDizendoQuaisSoLeem() {
        var lista = pedir("tools/list", "{}").getAsJsonObject("result").getAsJsonArray("tools");
        assertEquals(3, lista.size());
        assertTrue(lista.get(0).getAsJsonObject().getAsJsonObject("annotations").get("readOnlyHint").getAsBoolean());
        assertFalse(lista.get(2).getAsJsonObject().getAsJsonObject("annotations").get("readOnlyHint").getAsBoolean());
    }

    @Test
    void paradaDoSiafiVoltaComoErroDaFerramentaComOMotivo() {
        JsonObject r = chamar("para");
        assertTrue(r.getAsJsonObject("result").get("isError").getAsBoolean());
        assertTrue(texto(r).startsWith("PAROU: ") && texto(r).contains("A tela mudou."), texto(r));
        assertEquals(List.of(), falhas);
    }

    @Test
    void falhaInesperadaVaiParaOLogESemDetalheNaResposta() {
        JsonObject r = chamar("quebra");
        assertTrue(r.getAsJsonObject("result").get("isError").getAsBoolean());
        assertFalse(r.toString().contains("11222333000181"), r.toString());
        assertEquals(1, falhas.size());
    }

    @Test
    void metodoOuFerramentaDesconhecidaEErroDoProtocolo() {
        assertEquals(-32601, pedir("server/discover", "{}").getAsJsonObject("error").get("code").getAsInt());
        assertEquals(-32602, chamar("registrar").getAsJsonObject("error").get("code").getAsInt());
        assertEquals(-32700, servidor.responder("isto não é json").getAsJsonObject("error").get("code").getAsInt());
        assertNull(servidor.responder("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"));
    }

    @Test
    void falaUmaMensagemPorLinhaEmUtf8() throws Exception {
        String entrada = "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}\n\n"
                + "{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"tools/call\",\"params\":{\"name\":\"eco\",\"arguments\":"
                + "{\"nome\":\"José\"}}}\n{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"ping\"}\n";
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        servidor.atender(new ByteArrayInputStream(entrada.getBytes(StandardCharsets.UTF_8)), saida);
        String[] linhas = saida.toString(StandardCharsets.UTF_8).split("\n");
        assertEquals(2, linhas.length);
        assertEquals("Olá, José\nção", texto(JsonParser.parseString(linhas[0]).getAsJsonObject()));
        assertEquals(2, JsonParser.parseString(linhas[1]).getAsJsonObject().get("id").getAsInt());
    }
}
