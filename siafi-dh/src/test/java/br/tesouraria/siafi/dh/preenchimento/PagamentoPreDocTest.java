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
import java.util.HashMap;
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
 * Dados de Pagamento e Pre-Doc contra as telas ficticias do incdh. Dados de Pagamento comeca na tela 03 (o metodo
 * clica a aba) e o Pre-Doc na 05. As telas salvas nunca sao editadas: as variacoes sao copias numa pasta temporaria.
 */
class PagamentoPreDocTest {
    private static final Path TELAS = Path.of("docs", "telas-siafi");
    private static final Duration LIMITE_CURTO = Duration.ofMillis(300);
    private static final Duration LIMITE_ABA = Duration.ofSeconds(1); // Clique de aba + respond
    private static final String PREFIXO = "form_manterDocumentoHabil:";
    private static final String VALOR_FAVORECIDO = "[id='" + PREFIXO + "lista_DPgtoOB:0:valorPredoc_input']";
    private static final String OBSERVACAO = "[id='" + PREFIXO + "observacaoPredoc']";
    private static final String SEM_MENSAGEM =
            "<dl id=\"j_id143\" class=\"rich-messages\" style=\"display: none;\"><dt></dt></dl>";
    private static final String CONFIRMAR_PREDOC_ID = "id=\"" + PREFIXO + "btnConfirmarPredoc\"";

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

    /** Faz o onclick do controle executar um trecho de script antes do resto do clique. */
    private static UnaryOperator<String> comScriptNoClique(String idDoControle, String script) {
        return html -> {
            Matcher m = Pattern.compile("(" + Pattern.quote(idDoControle) + "[^>]*?)onclick=\"").matcher(html);
            assertTrue(m.find(), "o onclick de " + idDoControle + " nao foi encontrado");
            return html.substring(0, m.end(1)) + "onclick=\"" + script + " " + html.substring(m.end());
        };
    }

    private static String injetarMensagem(String texto) {
        return "var s=document.createElement('span');s.className='rich-messages-label';s.textContent='" + texto
                + "';document.getElementById('mensagens').appendChild(s);";
    }

    private static PedidoDh pedido(LocalDate vencimento) {
        return new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", "11222333000181", "ACME", "DESCRICAO DA NE", "17",
                List.of(new NotaFiscal("5070", LocalDate.parse("2026-10-01"), new BigDecimal("3075.40"))),
                vencimento, LocalDate.of(2026, 10, 7));
    }

    /** A tela 04 salva traz a data de pagamento 13/10/2026: com esse vencimento nao ha divergencia. */
    private static PedidoDh pedido() {
        return pedido(LocalDate.of(2026, 10, 13));
    }

    /** O Pre-Doc salvo mostra um valor ficticio (1,11): para o caminho feliz ele vira o total do pedido. */
    private static String comValorDoPredocIgualAoTotal(String html) {
        return trocar(html, "unitData\">1,11<", "unitData\">3.075,40<");
    }

    /** Copia as telas incdh-* para uma pasta nova, aplicando as trocas do teste (por nome do arquivo, sem .html). */
    private Aba abrir(String inicio, Map<String, UnaryOperator<String>> extras, Duration limite) throws IOException {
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
        return chrome.abrir(pasta.resolve(inicio + ".html"), null, limite);
    }

    private Aba abrirPagamento(Map<String, UnaryOperator<String>> extras) throws IOException {
        return abrir("incdh-03-principal", extras, LIMITE_ABA);
    }

    private Aba abrirPreDoc(Map<String, UnaryOperator<String>> extras) throws IOException {
        return abrir("incdh-05-predoc", extras, LIMITE_ABA);
    }

    /** Pre-Doc com o valor da tela igual ao total; a troca extra (se houver) roda depois dessa. */
    private Aba abrirPreDocComValorCerto(UnaryOperator<String> extra) throws IOException {
        Map<String, UnaryOperator<String>> trocas = new HashMap<>();
        trocas.put("incdh-05-predoc", html -> extra.apply(comValorDoPredocIgualAoTotal(html)));
        return abrirPreDoc(trocas);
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

    private static Conferencia item(ResultadoTela resultado, String campo) {
        return resultado.itens().stream().filter(c -> c.campo().equals(campo)).findFirst()
                .orElseThrow(() -> new AssertionError("faltou " + campo + " em " + resultado));
    }

    /** O valor do favorecido segue como a tela o trouxe (0,00) e nem o Confirmar do pagamento foi clicado. */
    private static void assertNadaDigitadoNemConfirmadoNoPagamento(Aba aba) {
        assertEquals("0,00", valor(aba, VALOR_FAVORECIDO));
        assertFalse(janela(aba).contains("|Confirmar"), janela(aba));
        assertFalse(janela(aba).contains("Pré-Doc"), janela(aba));
    }

    // ---- Dados de Pagamento --------------------------------------------------------------------------------

    @Test
    void valorDoFavorecidoFicaIgualASomaEConfirma() throws IOException {
        Aba aba = abrirPagamento(Map.of());
        ResultadoTela resultado = preenchedor(aba, pedido()).preencherDadosDePagamento();

        // A tela 05 ja foi aberta pelo Pre-Doc; o valor do favorecido foi lido de volta antes de confirmar.
        assertEquals("3.075,40", item(resultado, "Valor do favorecido").lido());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Valor do favorecido").nivel());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Data de Pagamento").nivel());
        assertTrue(resultado.avisos().isEmpty(), resultado.toString());
        assertTrue(janela(aba).endsWith("|Dados de Pagamento|Confirmar|Pré-Doc"), janela(aba));
        assertTrue(aba.pagina().url().endsWith("incdh-05-predoc.html"), aba.pagina().url());
    }

    private static final String BOTAO_PREDOC = "form_manterDocumentoHabil:lista_DPgtoOB:0:btnPredoc";

    /** O botão Pré-Doc nasce desabilitado; se {@code habilitaEmMs} >= 0, o SIAFI o troca por um novo habilitado depois disso. */
    private static UnaryOperator<String> predocDesabilitado(int habilitaEmMs) {
        String troca = habilitaEmMs < 0 ? "" : "setTimeout(function(){var n=b.cloneNode(true);n.disabled=false;b.replaceWith(n);},"
                + habilitaEmMs + ");";
        return html -> trocar(html, "</body>", "<script>(function(){var b=document.getElementById('" + BOTAO_PREDOC
                + "');b.disabled=true;" + troca + "})();</script></body>");
    }

    @Test
    void preDocSoEClicadoDepoisDeHabilitadoEComOBotaoTrocado() throws IOException {
        Aba aba = abrir("incdh-03-principal", Map.of("incdh-04-pagamento", predocDesabilitado(700)), Duration.ofSeconds(3));
        preenchedor(aba, pedido()).preencherDadosDePagamento();

        assertTrue(aba.pagina().url().endsWith("incdh-05-predoc.html"), aba.pagina().url());
        assertTrue(janela(aba).endsWith("|Dados de Pagamento|Confirmar|Pré-Doc"), janela(aba));
    }

    @Test
    void preDocQueNuncaHabilitaParaSemClicar() throws IOException {
        Aba aba = abrir("incdh-03-principal", Map.of("incdh-04-pagamento", predocDesabilitado(-1)), Duration.ofSeconds(1));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertTrue(e.getMessage().contains("não ficou pronto a tempo"), e.getMessage());
        assertFalse(janela(aba).endsWith("|Pré-Doc"), janela(aba));
    }

    @Test
    void dataDePagamentoDivergenteAvisaENaoPara() throws IOException {
        Aba aba = abrirPagamento(Map.of());
        ResultadoTela resultado = preenchedor(aba, pedido(LocalDate.of(2026, 10, 14))).preencherDadosDePagamento();

        Conferencia data = item(resultado, "Data de Pagamento");
        assertEquals(Conferencia.Nivel.AVISO, data.nivel());
        assertTrue(data.lido().startsWith("13/10/2026"), data.lido());
        assertEquals("14/10/2026", data.esperado());
        assertEquals(1, resultado.avisos().size());
        // O aviso nao bloqueia: o valor foi digitado e confirmado e o Pre-Doc foi aberto.
        assertTrue(janela(aba).endsWith("|Dados de Pagamento|Confirmar|Pré-Doc"), janela(aba));
    }

    @Test
    void mensagemDoSiafiAoEntrarEmPagamentoParaComOTextoSemDigitar() throws IOException {
        // A fixture navega ao clicar a aba (o SIAFI real fica na mesma pagina): a mensagem ja esta na tela 04.
        Aba aba = abrirPagamento(Map.of("incdh-04-pagamento", html -> trocar(html, SEM_MENSAGEM,
                "<dl id=\"j_id143\" class=\"rich-messages\" style=\"display: none;\"><dt><span class=\"rich-messages-label\">"
                        + "ER0287 vencimento obrigatorio</span></dt></dl>")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("ER0287"), e.getMessage());
        assertNadaDigitadoNemConfirmadoNoPagamento(aba);
    }

    @Test
    void mensagemTardiaDepoisDaAbaTambemParaSemDigitar() throws IOException {
        // A aba ja apareceu quando a mensagem chega: a espera de assentar da tela precisa pega-la antes de digitar.
        String atrasada = "<script>setTimeout(function(){" + injetarMensagem("ER0287 vencimento obrigatorio")
                + "}, 300);</script></body>";
        Aba aba = abrir("incdh-03-principal", Map.of("incdh-04-pagamento", html -> trocar(html, "</body>", atrasada)),
                Duration.ofSeconds(2));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("ER0287"), e.getMessage());
        assertNadaDigitadoNemConfirmadoNoPagamento(aba);
    }

    @Test
    void dialogoAoEntrarEmPagamentoParaComOTextoSemFecharNemAceitar() throws IOException {
        // Limite maior que o dos outros testes: o evento do dialogo precisa chegar antes de a espera do clique acabar.
        Aba aba = abrir("incdh-03-principal", Map.of("incdh-03-principal",
                comScriptNoClique(PREFIXO + "abaDadosPagRecId\"", "alert('ER0287 vencimento obrigatorio');")),
                Duration.ofSeconds(2));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertEquals("ER0287 vencimento obrigatorio", e.respostaSiafi());
        assertEquals("ER0287 vencimento obrigatorio", aba.dialogos().pendente().orElseThrow());
    }

    @Test
    void valorMaiorQueOLimiteDoCampoParaSemTruncar() throws IOException {
        Aba aba = abrirPagamento(Map.of("incdh-04-pagamento", html -> trocar(html,
                "maxlength=\"22\" onblur=\"\" onchange=\"\" onfocus=", "maxlength=\"5\" onblur=\"\" onchange=\"\" onfocus=")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertTrue(e.getMessage().contains("3.075,40"), e.getMessage());
        assertNadaDigitadoNemConfirmadoNoPagamento(aba);
    }

    @Test
    void maisDeUmFavorecidoPara() throws IOException {
        Aba aba = abrirPagamento(Map.of("incdh-04-pagamento", html -> trocar(html, "</body>", "<input id=\"" + PREFIXO
                + "lista_DPgtoOB:1:valorPredoc_input\" type=\"text\" value=\"0,00\"></body>")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertTrue(e.getMessage().contains("2"), e.getMessage());
        assertNadaDigitadoNemConfirmadoNoPagamento(aba);
    }

    @Test
    void mensagemDepoisDoConfirmarDoPagamentoParaSemAbrirOPreDoc() throws IOException {
        Aba aba = abrirPagamento(Map.of("incdh-04-pagamento",
                comScriptNoClique(PREFIXO + "lista_DPgtoOB_painel_confirmar\"", injetarMensagem("ER9999 valor invalido"))));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherDadosDePagamento());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("ER9999"), e.getMessage());
        assertEquals("3.075,40", valor(aba, VALOR_FAVORECIDO));
        assertFalse(janela(aba).contains("Pré-Doc"), janela(aba));
    }

    // ---- Pre-Doc -------------------------------------------------------------------------------------------

    @Test
    void preDocRecebeAMesmaObservacaoDosDadosBasicos() throws IOException {
        Aba aba = abrirPreDocComValorCerto(UnaryOperator.identity());
        PedidoDh pedido = pedido();
        ResultadoTela resultado = preenchedor(aba, pedido).preencherPreDoc();

        assertEquals(pedido.observacao(), valor(aba, OBSERVACAO));
        assertEquals(pedido.observacao(), item(resultado, "Observação").lido());
        assertEquals("Pré-Doc", resultado.tela());
        assertTrue(janela(aba).endsWith("|Confirmar"), janela(aba));
    }

    @Test
    void exibeFavorecidoEValorComoConferencia() throws IOException {
        Aba aba = abrirPreDocComValorCerto(UnaryOperator.identity());
        ResultadoTela resultado = preenchedor(aba, pedido()).preencherPreDoc();

        Conferencia favorecido = item(resultado, "Favorecido");
        assertEquals(Conferencia.Nivel.INFO, favorecido.nivel());
        assertTrue(favorecido.lido().contains("11222333000181"), favorecido.lido());
        assertTrue(favorecido.lido().contains("EMPRESA EXEMPLO"), favorecido.lido());
        assertEquals(Conferencia.Nivel.OK, item(resultado, "Valor do Pré-Doc").nivel());
        assertEquals("3.075,40", item(resultado, "Valor do Pré-Doc").lido());
    }

    @Test
    void exibeDadosBancariosSemDigitarNemLogar() throws IOException {
        Aba aba = abrirPreDocComValorCerto(UnaryOperator.identity());
        List<String> ids = List.of("favorecido_banco_input", "favorecido_agencia_input", "favorecido_conta_input",
                "pagador_banco_input", "pagador_agencia_input", "pagador_conta_input");
        List<String> antes = ids.stream().map(id -> valor(aba, "[id='" + PREFIXO + id + "']")).toList();
        ResultadoTela resultado = preenchedor(aba, pedido()).preencherPreDoc();

        assertEquals("001", item(resultado, "Banco (favorecido)").lido());
        assertEquals("1234", item(resultado, "Agência (favorecido)").lido());
        assertEquals("56789", item(resultado, "Conta (favorecido)").lido());
        assertEquals("UNICA", item(resultado, "Conta (pagador)").lido());
        for (String campo : List.of("Banco (favorecido)", "Agência (favorecido)", "Conta (favorecido)",
                "Banco (pagador)", "Agência (pagador)", "Conta (pagador)")) {
            assertEquals(Conferencia.Nivel.INFO, item(resultado, campo).nivel(), campo);
        }
        // Nenhum campo bancario foi alterado.
        List<String> depois = ids.stream().map(id -> valor(aba, "[id='" + PREFIXO + id + "']")).toList();
        assertEquals(antes, depois);
    }

    @Test
    void falhaNaLeituraDeCampoBancarioParaSemOValorNaMensagem() throws IOException {
        // O campo da conta do favorecido some da tela: a leitura falha. O banco e a agencia ja tinham sido lidos.
        Aba aba = abrirPreDocComValorCerto(html -> trocar(html,
                "id=\"" + PREFIXO + "favorecido_conta_input\"", "id=\"outro_id\""));
        String observacaoInicial = valor(aba, OBSERVACAO);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPreDoc());

        for (String texto : List.of(e.getMessage(), String.valueOf(e.respostaSiafi()), e.toString())) {
            assertFalse(texto.contains("56789"), texto);
            assertFalse(texto.contains("1234"), texto);
            assertFalse(texto.contains("001"), texto);
        }
        // Parou antes de digitar a Observacao e de confirmar.
        assertEquals(observacaoInicial, valor(aba, OBSERVACAO));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void valorDoPreDocDiferentePara() throws IOException {
        // A tela salva traz 1,11, diferente do total do pedido.
        Aba aba = abrirPreDoc(Map.of());
        String observacaoInicial = valor(aba, OBSERVACAO);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPreDoc());

        assertTrue(e.getMessage().contains("1,11"), e.getMessage());
        assertTrue(e.getMessage().contains("3.075,40"), e.getMessage());
        assertEquals(observacaoInicial, valor(aba, OBSERVACAO));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void observacaoMaiorQueOLimiteDoPreDocParaSemTruncar() throws IOException {
        Aba aba = abrirPreDocComValorCerto(html -> trocar(html, "textAreaMaxLength(this, 468)", "textAreaMaxLength(this, 10)"));
        String observacaoInicial = valor(aba, OBSERVACAO);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPreDoc());

        assertTrue(e.getMessage().contains("10"), e.getMessage());
        assertEquals(observacaoInicial, valor(aba, OBSERVACAO));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void mensagemDepoisDoConfirmarDoPreDocParaComOTexto() throws IOException {
        Aba aba = abrirPreDocComValorCerto(comScriptNoClique(CONFIRMAR_PREDOC_ID, injetarMensagem("ER0001 observacao invalida")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido()).preencherPreDoc());

        assertNotNull(e.respostaSiafi());
        assertTrue(e.respostaSiafi().contains("ER0001"), e.getMessage());
    }

    /** Pedido de outro credor: o favorecido da tela salva (11222333000181) não é o CNPJ dele. */
    private static PedidoDh pedidoDeOutroCnpj() {
        return new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", "62018948000121", "ACME", "DESCRICAO DA NE", "17",
                List.of(new NotaFiscal("5070", LocalDate.parse("2026-10-01"), new BigDecimal("3075.40"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 7));
    }

    @Test
    void porCnpjFavorecidoDeOutroCredorPreencheAObservacaoMasParaSemConfirmar() throws IOException {
        Aba aba = abrirPreDocComValorCerto(UnaryOperator.identity());
        PedidoDh pedido = pedidoDeOutroCnpj();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido, TipoDespesa.CONSUMO, true).preencherPreDoc());

        assertTrue(e.getMessage().contains("favorecido"), e.getMessage());
        assertEquals(pedido.observacao(), valor(aba, OBSERVACAO));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void mesmaNeNaoConfereOFavorecidoComOCnpjDoPedido() throws IOException {
        Aba aba = abrirPreDocComValorCerto(UnaryOperator.identity());
        PedidoDh pedido = pedidoDeOutroCnpj();
        new PreenchimentoDhService(aba.navegador(), pedido, TipoDespesa.CONSUMO, false).preencherPreDoc();

        assertEquals(pedido.observacao(), valor(aba, OBSERVACAO));
        assertTrue(janela(aba).endsWith("|Confirmar"), janela(aba));
    }

    // ---- parar ---------------------------------------------------------------------------------------------

    @Test
    void naoHaCliqueDepoisDoPreDoc() throws IOException {
        Aba aba = abrir("incdh-03-principal", Map.of("incdh-05-predoc", PagamentoPreDocTest::comValorDoPredocIgualAoTotal),
                LIMITE_CURTO);
        PreenchimentoDhService preenchedor = preenchedor(aba, pedido());
        preenchedor.preencherDadosDePagamento();
        preenchedor.preencherPreDoc();

        String janela = janela(aba);
        assertTrue(janela.endsWith("|Dados de Pagamento|Confirmar|Pré-Doc|Confirmar"), janela);
        for (String proibido : List.of("Registrar", "Salvar", "Verificar", "Descartar")) {
            assertFalse(janela.contains(proibido), janela);
        }
    }
}
