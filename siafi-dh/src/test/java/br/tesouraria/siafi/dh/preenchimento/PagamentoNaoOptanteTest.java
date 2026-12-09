package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste.Aba;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Dados de Pagamento e Pré-Doc final do Não Optante, sobre as telas salvas com dados fictícios. O valor do favorecido é o
 * líquido (NF 240,00 a 2,2%: 234,72), e não o total, que a Optante usaria.
 */
class PagamentoNaoOptanteTest {
    private static final Path TELAS = Path.of("docs", "telas-siafi");
    private static final Duration LIMITE_ABA = Duration.ofSeconds(1);
    private static NavegadorDeTeste chrome;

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

    private static PedidoDh pedido() {
        return new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", "11222333000181", "ACME",
                "DESCRICAO DA NE", "17", List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("240.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 7), new DadosDeducao("2,2", "6147", "17001"));
    }

    private static Conferencia item(ResultadoTela resultado, String campo) {
        return resultado.itens().stream().filter(c -> c.campo().equals(campo)).findFirst()
                .orElseThrow(() -> new AssertionError("faltou " + campo + " em " + resultado));
    }

    /** Copia as telas incdh-* (a cadeia do pagamento) para uma pasta nova e abre a inicial. As salvas não mudam. */
    private Aba abrirCadeia(String inicio) throws IOException {
        Path pasta = Files.createTempDirectory(tmp, "cadeia");
        try (var lista = Files.list(TELAS)) {
            for (Path tela : lista.filter(f -> f.getFileName().toString().matches("incdh-0.*\\.html")).toList()) {
                Files.copy(tela, pasta.resolve(tela.getFileName()));
            }
        }
        return chrome.abrir(pasta.resolve(inicio + ".html"), null, LIMITE_ABA);
    }

    @Test
    void valorDoFavorecidoEOLiquidoEConfirmaParaOPredoc() throws IOException {
        Aba aba = abrirCadeia("incdh-03-principal");
        ResultadoTela resultado = new PreenchimentoDhService(aba.navegador(), pedido()).preencherDadosDePagamentoNaoOptante();

        assertEquals("234,72", item(resultado, "Valor do favorecido").lido());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Valor do favorecido").nivel());
        assertTrue(aba.pagina().url().endsWith("incdh-05-predoc.html"), aba.pagina().url());
    }

    /** A fixture do Pré-Doc da Não Optante traz 794,14 (fictício): o valor certo para o Não Optante é o líquido. */
    private Aba preDocComValor(String valor) throws IOException {
        String html = Files.readString(TELAS.resolve("incdh_nao_optante_pre_doc.html"), StandardCharsets.UTF_8);
        assertTrue(html.contains("unitData\">794,14<"), "a fixture precisa ter o valor de teste");
        Path arquivo = Files.createTempFile(tmp, "predoc", ".html");
        Files.writeString(arquivo, html.replace("unitData\">794,14<", "unitData\">" + valor + "<"), StandardCharsets.UTF_8);
        return chrome.abrir(arquivo, null, LIMITE_ABA);
    }

    @Test
    void preDocFinalConfereOLiquidoEOFavorecidoEConfirma() throws IOException {
        Aba aba = preDocComValor("234,72");
        ResultadoTela resultado = new PreenchimentoDhService(aba.navegador(), pedido()).preencherPreDocNaoOptante();

        assertEquals(Conferencia.Nivel.OK, item(resultado, "Valor do Pré-Doc").nivel());
        assertEquals("234,72", item(resultado, "Valor do Pré-Doc").lido());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Observação").nivel());
    }

    @Test
    void preDocFinalRecusaOValorDoTotalEmVezDoLiquido() throws IOException {
        Aba aba = preDocComValor("794,14");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido()).preencherPreDocNaoOptante());
        assertTrue(e.getMessage().contains("não bate com o valor do favorecido"), e.getMessage());
    }
}
