package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem.Decisao;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FerramentasSiafiTest {
    private final List<Permissions> sessoes = new ArrayList<>();
    private final FerramentasSiafi.Siafi siafi = new FerramentasSiafi.Siafi() {
        @Override public String usar(Permissions permissoes, Function<Navegador, String> acao) {
            sessoes.add(permissoes);
            return "lido";
        }
    };
    private final FerramentasSiafi.Historico semHistorico = new FerramentasSiafi.Historico() {
        @Override public Optional<String> alertaDeOptante(Resumo r) {
            return Optional.empty();
        }

        @Override public List<String> notasJaLancadas(Resumo r) {
            return List.of();
        }

        @Override public void registrarPreenchida(Resumo r) { }
    };

    private List<Ferramenta> ferramentas(boolean comPreenchimento, LocalDate hoje) {
        return new FerramentasSiafi(siafi, semHistorico, comPreenchimento, () -> hoje).todas();
    }

    private String usar(boolean comPreenchimento, LocalDate hoje, String nome, String argumentos) {
        JsonObject a = JsonParser.parseString(argumentos).getAsJsonObject();
        return ferramentas(comPreenchimento, hoje).stream().filter(f -> f.nome().equals(nome)).findFirst().orElseThrow()
                .acao().executar(a);
    }

    @Test
    void semOArgumentoDePreencherSoOfereceConsulta() {
        assertTrue(ferramentas(false, LocalDate.of(2026, 11, 3)).stream().allMatch(Ferramenta::soLeitura));
        assertEquals(List.of("preencher_liquidacao"), ferramentas(true, LocalDate.of(2026, 11, 3)).stream()
                .filter(f -> !f.soLeitura()).map(Ferramenta::nome).toList());
    }

    @Test
    void nenhumaFerramentaVerificaSalvaOuRegistra() {
        for (Ferramenta f : ferramentas(true, LocalDate.of(2026, 11, 3))) {
            assertFalse(f.nome().matches(".*(registrar|salvar|rascunho|verificar).*"), f.nome());
        }
    }

    @Test
    void asConsultasAbremOSiafiSemNenhumaPermissaoDeEscrita() {
        usar(true, LocalDate.of(2026, 11, 3), "consultar_ne", "{\"ne\":\"333\"}");
        Permissions p = sessoes.get(0);
        assertFalse(p.transacoes().contains("incdh"));
        assertTrue(p.transacoes().contains("conne") && p.transacoes().contains("condh"));
        assertEquals(FerramentasSiafi.soLeitura(), p);
    }

    @Test
    void noComecoDoAnoExigeOAnoNaNeAntesDeAbrirOSiafi() {
        LocalDate janeiro = LocalDate.of(2027, 1, 8);
        var e = assertThrows(IllegalArgumentException.class, () -> usar(false, janeiro, "consultar_ne", "{\"ne\":\"333\"}"));
        assertTrue(e.getMessage().contains("2026NE000333"), e.getMessage());
        assertTrue(sessoes.isEmpty());
        assertEquals("lido", usar(false, janeiro, "consultar_ne", "{\"ne\":\"2026NE000333\"}"));
    }

    @Test
    void preencherSemConferenciaNaoAbreOSiafi() {
        assertThrows(IllegalArgumentException.class,
                () -> usar(true, LocalDate.of(2026, 11, 3), "preencher_liquidacao", "{\"codigo\":\"L0\"}"));
        assertTrue(sessoes.isEmpty());
    }

    @Test
    void liquidacaoIncompletaNaoAbreOSiafi() {
        LocalDate hoje = LocalDate.of(2026, 11, 3);
        assertThrows(IllegalArgumentException.class, () -> usar(false, hoje, "conferir_liquidacao", "{\"ne\":\"333\"}"));
        assertThrows(IllegalArgumentException.class, () -> usar(false, hoje, "conferir_liquidacao", "{\"ne\":\"333\","
                + "\"cnpj\":\"11222333000181\",\"apelido\":\"ACME\",\"ateste\":\"01/11/2026\",\"notas\":[]}"));
        assertTrue(sessoes.isEmpty());
    }

    @Test
    void dadosBancariosNaoSaemNaResposta() {
        String t = FerramentasSiafi.telas(List.of(new ResultadoTela("Pré-Doc", List.of(
                info("Banco (favorecido)", "banco-x"), info("Agência (favorecido)", "agencia-x"),
                info("Conta (favorecido)", "conta-x"), info("Conta (pagador)", "conta-y"),
                info("Contas a Pagar", "2.1.3.1.1.04.00"), info("Valor", "92,00")))));
        assertFalse(t.contains("banco-x") || t.contains("agencia-x") || t.contains("conta-x") || t.contains("conta-y"), t);
        assertTrue(t.contains("2.1.3.1.1.04.00") && t.contains("92,00") && t.contains("confira na tela do SIAFI"), t);
    }

    @Test
    void oQueNaJanelaSeriaPerguntaAquiERecusa() {
        var c = new FerramentasSiafi.SemDecisaoDoUsuario();
        assertEquals(Decisao.USAR, c.decidir(new BuscaOrigemService.Origem("2026NP000555", List.of(), false)));
        assertEquals(Decisao.CANCELAR, c.decidir(new BuscaOrigemService.Origem("2026NP000555", List.of(), true)));
        assertFalse(c.autorizarOutroCredor("") || c.confirmarAviso("") || c.confirmarClassificacao("")
                || c.confirmarTrocaDeUg("167777", "160777"));
    }

    private static Conferencia info(String campo, String lido) {
        return new Conferencia(campo, "", lido, Conferencia.Nivel.INFO);
    }
}
