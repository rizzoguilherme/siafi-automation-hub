package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.Aba;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;

class PrincipalPorCnpjTest {
    private static final Path TELA = Path.of("docs", "telas-siafi", "incdh-03-principal.html");
    private static final Duration LIMITE_CURTO = Duration.ofMillis(500);
    static NavegadorDeTeste chrome;

    @TempDir
    Path tmp;

    @BeforeAll
    static void iniciar() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void encerrar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static PedidoDh pedido(int numeroNe, String subelemento) {
        return new PedidoDh(new NumeroNE(2026, numeroNe), "2026NP000555", "11222333000181", "ACME", "DESCRICAO DA NE",
                subelemento, List.of(new NotaFiscal("5070", LocalDate.parse("2026-10-01"), new BigDecimal("100.00"))),
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 7));
    }

    private Aba abrirCom(String de, String para) throws IOException {
        String html = Files.readString(TELA, StandardCharsets.UTF_8);
        if (de != null) {
            assertTrue(html.contains(de), "a tela salva não tem o trecho a trocar: " + de);
            html = html.replace(de, para);
        }
        Path copia = tmp.resolve("principal.html");
        Files.writeString(copia, html, StandardCharsets.UTF_8);
        return chrome.abrir(copia, null, LIMITE_CURTO);
    }

    @Test
    void situacaoEContasJaCorretasNaoGeramCorrecaoNemAviso() throws IOException {
        Aba aba = abrirCom(null, null);
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(999, "17"), TipoDespesa.SERVICO, true)
                .verificarECorrigirPrincipal();
        assertFalse(itens.stream().anyMatch(c -> c.nivel() == Conferencia.Nivel.AVISO), itens.toString());
        assertEquals("2026NE000999", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }

    @Test
    void empenhoEContaADivergentesSaoCorrigidosEReavisados() throws IOException {
        Aba aba = abrirCom("value=\"3.3.2.3.1.99.00\"", "value=\"1.1.5.6.1.01.00\"");
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(998, "17"), TipoDespesa.SERVICO, true)
                .verificarECorrigirPrincipal();
        assertEquals("2026NE000998", aba.navegador().valor("incdh.principal.ne", 0).strip());
        assertEquals("3.3.2.3.1.99.00", aba.navegador().valor("incdh.principal.conta_estoque", 0).strip());
        long avisos = itens.stream().filter(c -> c.nivel() == Conferencia.Nivel.AVISO).count();
        assertEquals(2, avisos, itens.toString());
    }

    @Test
    void situacaoDivergenteSemOBotaoLimparTelaParaSemAlterarOResto() throws IOException {
        Aba aba = abrirCom(null, null);
        assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(998, "17"), TipoDespesa.CONSUMO, true)
                        .verificarECorrigirPrincipal());
        assertEquals("2026NE000999", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }

    @Test
    void modoMesmaNeSoAvisaENaoAlteraNada() throws IOException {
        Aba aba = abrirCom(null, null);
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(999, "17"), TipoDespesa.CONSUMO, false)
                .avisarDivergenciasDaTabela();
        long avisos = itens.stream().filter(c -> c.nivel() == Conferencia.Nivel.AVISO).count();
        assertEquals(2, avisos, itens.toString());
        assertEquals("3.3.2.3.1.99.00", aba.navegador().valor("incdh.principal.conta_estoque", 0).strip());
    }

    @Test
    void paradaNoMeioDasCorrecoesRelataOQueJaFoiCorrigido() throws IOException {
        Aba aba = abrirCom("value=\"3.3.2.3.1.99.00\" class=\"monospace",
                "value=\"1.1.5.6.1.01.00\" readonly class=\"monospace");
        var e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(998, "17"), TipoDespesa.SERVICO, true)
                        .verificarECorrigirPrincipal());
        assertTrue(e.getMessage().contains("Campos já corrigidos"), e.getMessage());
        assertTrue(e.getMessage().contains("NE (empenho)"), e.getMessage());
        assertEquals("2026NE000998", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }
}
