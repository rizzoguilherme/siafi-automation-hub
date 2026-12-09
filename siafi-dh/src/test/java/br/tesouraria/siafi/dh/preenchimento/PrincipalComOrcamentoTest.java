package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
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
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

/**
 * Principal Com Orcamento contra as telas ficticias do incdh. A pagina de partida e a 02d (Encargo): o metodo
 * comeca clicando a aba, que leva a tela 03. As telas salvas nunca sao editadas: as variacoes sao copias numa
 * pasta temporaria.
 */
class PrincipalComOrcamentoTest {
    private static final Path TELAS = Path.of("docs", "telas-siafi");
    private static final Duration LIMITE_CURTO = Duration.ofMillis(300);
    private static final String PREFIXO = "form_manterDocumentoHabil:";
    private static final String VALOR = "[id='" + PREFIXO + "lista_PCO:0:PCO_item_valor_item_input']";
    private static final String CONTA_A =
            "[id='" + PREFIXO + "lista_PCO:0:PCO_item_campoClassificacaoA_input_classificacao_contabil']";
    private static final String CONTA_B =
            "[id='" + PREFIXO + "lista_PCO:0:PCO_item_campoClassificacaoB_input_classificacao_contabil']";
    private static final String CONFIRMAR_ID = "id=\"" + PREFIXO + "lista_PCO_painel_confirmar\"";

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

    // ---- apoio ---------------------------------------------------------------------------------------------

    private static String trocar(String html, String de, String para) {
        assertTrue(html.contains(de), "a tela salva nao tem o trecho a trocar: " + de);
        return html.replace(de, para);
    }

    /** Faz o onclick do controle injetar uma mensagem do SIAFI no bloco "mensagens" antes do resto do clique. */
    private static UnaryOperator<String> comMensagemNoClique(String idDoControle, String texto) {
        String script = "onclick=\"var s=document.createElement('span');s.className='rich-messages-label';"
                + "s.textContent='" + texto + "';document.getElementById('mensagens').appendChild(s); ";
        return html -> {
            Matcher m = Pattern.compile("(" + Pattern.quote(idDoControle) + "[^>]*?)onclick=\"").matcher(html);
            assertTrue(m.find(), "o onclick de " + idDoControle + " nao foi encontrado");
            return html.substring(0, m.end(1)) + script + html.substring(m.end());
        };
    }

    private static PedidoDh pedido(NumeroNE ne, String subelemento) {
        return new PedidoDh(ne, "2026NP000555", "11222333000181", "ACME", "DESCRICAO DA NE", subelemento,
                List.of(new NotaFiscal("5070", LocalDate.parse("2026-10-01"), new BigDecimal("3075.40"))),
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 7));
    }

    private static PedidoDh pedido() {
        return pedido(new NumeroNE(2026, 999), "17");
    }

    /** Copia as telas incdh-* para uma pasta nova, aplicando as trocas do teste (por nome do arquivo, sem .html). */
    private Aba abrir(Map<String, UnaryOperator<String>> extras) throws IOException {
        return abrir(extras, LIMITE_CURTO);
    }

    private Aba abrir(Map<String, UnaryOperator<String>> extras, Duration limite) throws IOException {
        Path pasta = Files.createTempDirectory(tmp, "cadeia");
        List<Path> telas;
        try (var lista = Files.list(TELAS)) {
            telas = lista.filter(f -> f.getFileName().toString().matches("incdh-0.*\\.html")).toList();
        }
        for (Path tela : telas) {
            String nome = tela.getFileName().toString().replace(".html", "");
            String html = Files.readString(tela, StandardCharsets.UTF_8);
            if (extras.containsKey(nome)) {
                html = extras.get(nome).apply(html);
            }
            Files.writeString(pasta.resolve(tela.getFileName()), html, StandardCharsets.UTF_8);
        }
        return chrome.abrir(pasta.resolve("incdh-02d-encargo.html"), null, limite);
    }

    private Aba abrirTela03(UnaryOperator<String> troca) throws IOException {
        return abrir(Map.of("incdh-03-principal", troca));
    }

    private static String janela(Aba aba) {
        return (String) aba.pagina().evaluate("window.name");
    }

    private static String valor(Aba aba, String seletor) {
        return aba.pagina().inputValue(seletor);
    }

    private static PreenchimentoDhService preenchedor(Aba aba, PedidoDh pedido) {
        return new PreenchimentoDhService(aba.navegador(), pedido);
    }

    /** O campo do valor segue como a tela o trouxe (0,00) e nem o Confirmar do item foi clicado. */
    private static void assertNadaDigitadoNemConfirmado(Aba aba) {
        assertEquals("0,00", valor(aba, VALOR));
        assertFalse(janela(aba).endsWith("|Confirmar"), janela(aba));
    }

    private static Conferencia item(ResultadoTela resultado, String campo) {
        return resultado.itens().stream().filter(c -> c.campo().equals(campo)).findFirst()
                .orElseThrow(() -> new AssertionError("faltou " + campo + " em " + resultado));
    }

    // ---- caminho feliz -------------------------------------------------------------------------------------

    @Test
    void digitaOValorTotalEConfirma() throws IOException {
        Aba aba = abrir(Map.of());
        ResultadoTela resultado = preenchedor(aba, pedido()).preencherPrincipalComOrcamento();

        assertEquals("3.075,40", valor(aba, VALOR));
        assertTrue(janela(aba).endsWith("|Principal Com Orçamento|Confirmar"), janela(aba));
        assertEquals("Principal Com Orçamento", resultado.tela());
        assertTrue(resultado.avisos().isEmpty(), resultado.toString());
        assertEquals("3.075,40", item(resultado, "Valor total").lido());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Valor total").nivel());
    }

    @Test
    void naoClicaAAbaSeguinte() throws IOException {
        Aba aba = abrir(Map.of());
        preenchedor(aba, pedido()).preencherPrincipalComOrcamento();

        assertFalse(janela(aba).contains("Dados de Pagamento"), janela(aba));
        assertTrue(aba.pagina().url().endsWith("incdh-03-principal.html"), aba.pagina().url());
    }

    @Test
    void leESituacaoSemCompararComCodigo() throws IOException {
        for (String codigo : List.of("DSP101", "XYZ999")) {
            Aba aba = abrirTela03(html -> trocar(html, ">DSP001<", ">" + codigo + "<"));
            ResultadoTela resultado = preenchedor(aba, pedido()).preencherPrincipalComOrcamento();

            Conferencia situacao = item(resultado, "Situação");
            assertEquals(Conferencia.Nivel.INFO, situacao.nivel());
            assertTrue(situacao.lido().contains(codigo), situacao.lido());
            assertTrue(situacao.lido().contains("AQUISI"), situacao.lido());
            assertEquals("3.075,40", valor(aba, VALOR));
        }
    }

    @Test
    void exibeContasDeEstoqueEAPagarSemAlteraLas() throws IOException {
        Aba aba = abrir(Map.of());
        ResultadoTela resultado = preenchedor(aba, pedido()).preencherPrincipalComOrcamento();

        Conferencia estoque = item(resultado, "Conta Variação Patrimonial Diminutiva");
        Conferencia aPagar = item(resultado, "Contas a Pagar");
        assertEquals(Conferencia.Nivel.INFO, estoque.nivel());
        assertEquals(Conferencia.Nivel.INFO, aPagar.nivel());
        assertEquals("3.3.2.3.1.99.00", estoque.lido());
        assertEquals("2.1.3.1.1.04.00", aPagar.lido());
        assertEquals("3.3.2.3.1.99.00", valor(aba, CONTA_A));
        assertEquals("2.1.3.1.1.04.00", valor(aba, CONTA_B));
    }

    // ---- divergencias: param antes de digitar o valor ------------------------------------------------------

    @Test
    void temContratoSimPara() throws IOException {
        Aba aba = abrirTela03(html -> trocar(html,
                "<option value=\"true\">SIM</option><option value=\"false\" selected=\"selected\">",
                "<option value=\"true\" selected=\"selected\">SIM</option><option value=\"false\">"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("Tem Contrato"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void liquidadoNaoPara() throws IOException {
        Aba aba = abrirTela03(html -> trocar(html,
                "<option value=\"true\" selected=\"selected\">SIM</option><option value=\"false\">",
                "<option value=\"true\">SIM</option><option value=\"false\" selected=\"selected\">"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("Liquidado"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void neDiferentePara() throws IOException {
        Aba aba = abrir(Map.of());
        PedidoDh outraNe = pedido(new NumeroNE(2026, 123), "17");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, outraNe).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("2026NE000123"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void origemInformadaDeOutraNeEhCorrigidaComAvisoQuandoHaTipoDeDespesa() throws IOException {
        Aba aba = abrir(Map.of());
        PedidoDh outraNe = pedido(new NumeroNE(2026, 998), "17");
        ResultadoTela resultado = new PreenchimentoDhService(aba.navegador(), outraNe,
                br.tesouraria.siafi.dh.regras.TipoDespesa.SERVICO, false).preencherPrincipalComOrcamento();

        assertEquals("2026NE000998", valor(aba, "[id$=':PCO_item_num_empenho_input']").strip());
        assertEquals(Conferencia.Nivel.AVISO, item(resultado, "Origem de outra NE").nivel());
        assertTrue(item(resultado, "Origem de outra NE").lido().contains("2026NE000999"), resultado.toString());
        assertEquals(Conferencia.Nivel.AVISO, item(resultado, "NE (empenho)").nivel());
    }

    @Test
    void subelementoDiferentePara() throws IOException {
        Aba aba = abrir(Map.of());
        PedidoDh outroSub = pedido(new NumeroNE(2026, 999), "18");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, outroSub).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("subelemento"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void maisDeUmItemPara() throws IOException {
        Aba aba = abrirTela03(html -> trocar(html, "</body>", "<input id=\"" + PREFIXO
                + "lista_PCO:1:PCO_item_num_empenho_input\" type=\"text\" value=\"2026NE000999\"></body>"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("2"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void valorMaiorQueOLimiteDoCampoParaSemTruncar() throws IOException {
        Aba aba = abrirTela03(html -> trocar(html, "maxlength=\"22\" onblur=\"\" onchange=\"\" onfocus=",
                "maxlength=\"5\" onblur=\"\" onchange=\"\" onfocus="));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertTrue(e.getMessage().contains("3.075,40"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    // ---- o que o SIAFI responde ----------------------------------------------------------------------------

    @Test
    void mensagemDoSiafiAoTrocarDeAbaParaComOTextoSemDigitar() throws IOException {
        // A fixture navega ao clicar a aba (o SIAFI real fica na mesma pagina): a mensagem ja esta na tela 03.
        Aba aba = abrirTela03(html -> trocar(html, "<dl id=\"j_id143\" class=\"rich-messages\" style=\"display: none;\"><dt></dt></dl>",
                "<dl id=\"j_id143\" class=\"rich-messages\" style=\"display: none;\"><dt><span class=\"rich-messages-label\">"
                        + "AT0048 dados nao confirmados</span></dt></dl>"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("AT0048"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void mensagemTardiaDepoisDaAbaTambemParaSemDigitar() throws IOException {
        // A situacao ja apareceu quando a mensagem chega: a espera de assentar da tela precisa pega-la antes de digitar.
        String atrasada = "<script>setTimeout(function(){var s=document.createElement('span');"
                + "s.className='rich-messages-label';s.textContent='AT0048 dados nao confirmados';"
                + "document.getElementById('mensagens').appendChild(s);}, 300);</script></body>";
        Aba aba = abrir(Map.of("incdh-03-principal", html -> trocar(html, "</body>", atrasada)), Duration.ofSeconds(2));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("AT0048"), e.getMessage());
        assertNadaDigitadoNemConfirmado(aba);
    }

    @Test
    void mensagemDoSiafiDepoisDoConfirmarParaComOTexto() throws IOException {
        Aba aba = abrirTela03(comMensagemNoClique(CONFIRMAR_ID, "ER9999 valor invalido"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("ER9999"), e.getMessage());
        assertEquals("3.075,40", valor(aba, VALOR));
    }

    @Test
    void dialogoDepoisDoConfirmarParaComOTextoSemFecharNemAceitar() throws IOException {
        // Limite maior que o dos outros testes: o evento do dialogo precisa chegar antes de a espera do clique acabar.
        Aba aba = abrir(Map.of("incdh-03-principal", html -> {
            String saida = html.replaceFirst("(" + CONFIRMAR_ID + "[^>]*?)onclick=\"", "$1onclick=\"alert('Item invalido'); ");
            assertTrue(!saida.equals(html), "o onclick do Confirmar nao foi encontrado");
            return saida;
        }), Duration.ofSeconds(2));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPrincipalComOrcamento());

        assertEquals("Item invalido", e.respostaSiafi());
        assertEquals("Item invalido", aba.dialogos().pendente().orElseThrow());
    }
}
