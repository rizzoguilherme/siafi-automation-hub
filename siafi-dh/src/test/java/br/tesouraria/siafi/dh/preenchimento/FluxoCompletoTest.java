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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

/**
 * As cinco telas do incdh de ponta a ponta contra as telas fictícias (da 01 à 05). As telas salvas nunca são
 * editadas: as variações são cópias numa pasta temporária, com espera curta.
 */
class FluxoCompletoTest {
    private static final Path TELAS = Path.of("docs", "telas-siafi");
    private static final Duration LIMITE_CURTO = Duration.ofMillis(300);
    private static final String CNPJ = "11222333000181";
    private static final List<String> ROTULOS_PERMITIDOS = List.of("Copiar de", "Incluir", "Confirmar",
            "Confirmar Dados Básicos", "Principal Com Orçamento", "Dados de Pagamento", "Pré-Doc");
    private static final List<String> NUNCA_CLICADOS = List.of("Registrar", "Salvar", "Verificar", "Descartar",
            "Alterar", "Cancelar", "Excluir");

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

    private static NotaFiscal nf(String numero, String emissao, String valor) {
        return new NotaFiscal(numero, LocalDate.parse(emissao), new BigDecimal(valor));
    }

    /** 100,00 + 11,02 = 111,02: bate com o Valor do Documento da tela 02c. Vencimento 13/10 bate com a tela 04. */
    private static PedidoDh pedido(String subelemento) {
        return new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", CNPJ, "ACME", "DESCRICAO DA NE", subelemento,
                List.of(nf("5070", "2026-10-01", "100.00"), nf("5071", "2026-10-02", "11.02")),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 7));
    }

    private static String trocar(String html, String de, String para) {
        assertTrue(html.contains(de), "a tela salva nao tem o trecho a trocar: " + de);
        return html.replace(de, para);
    }

    /** O Pré-Doc salvo mostra um valor fictício (1,11): vira o total do pedido. */
    private static String predocComTotal(String html) {
        return trocar(html, "unitData\">1,11<", "unitData\">111,02<");
    }

    /** Pasta com as telas incdh-*: trocas base do DadosBasicosTest (segunda NF) + Pré-Doc com o total + extras. */
    private Path cadeia(Map<String, UnaryOperator<String>> extras) throws IOException {
        Path pasta = Files.createTempDirectory(tmp, "cadeia");
        List<Path> telas;
        try (var lista = Files.list(TELAS)) {
            telas = lista.filter(f -> f.getFileName().toString().matches("incdh-0.*\\.html")).toList();
        }
        Map<String, UnaryOperator<String>> base = new HashMap<>(DadosBasicosTest.BASE);
        base.put("incdh-05-predoc", FluxoCompletoTest::predocComTotal);
        for (Path tela : telas) {
            String nome = tela.getFileName().toString().replace(".html", "");
            String html = Files.readString(tela, StandardCharsets.UTF_8);
            if (base.containsKey(nome)) {
                html = base.get(nome).apply(html);
            }
            if (extras.containsKey(nome)) {
                html = extras.get(nome).apply(html);
            }
            Files.writeString(pasta.resolve(tela.getFileName()), html, StandardCharsets.UTF_8);
        }
        return pasta;
    }

    private Aba abrir(String tela, Map<String, UnaryOperator<String>> extras) throws IOException {
        return chrome.abrir(cadeia(extras).resolve(tela + ".html"), null, LIMITE_CURTO);
    }

    private static String janela(Aba aba) {
        return (String) aba.pagina().evaluate("window.name");
    }

    private static PreenchimentoDhService preenchedor(Aba aba, PedidoDh pedido) {
        return new PreenchimentoDhService(aba.navegador(), pedido);
    }

    // ---- fluxo ---------------------------------------------------------------------------------------------

    @Test
    void percorreAsCincoTelasEParaNoPreDoc() throws IOException {
        Aba aba = abrir("incdh-01-inicial", Map.of());
        List<String> exibidas = new ArrayList<>();
        List<ResultadoTela> resultados = preenchedor(aba, pedido("17")).preencherTudo(r -> exibidas.add(r.tela()));

        List<String> telas = List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento", "Dados de Pagamento", "Pré-Doc");
        assertEquals(telas, resultados.stream().map(ResultadoTela::tela).toList());
        assertEquals(telas, exibidas);
        assertTrue(resultados.stream().allMatch(r -> r.avisos().isEmpty()), resultados.toString());

        String janela = janela(aba);
        assertTrue(janela.endsWith("|Dados de Pagamento|Confirmar|Pré-Doc|Confirmar"), janela);
        for (String rotulo : janela.split("\\|")) {
            if (!rotulo.isEmpty()) {
                assertTrue(ROTULOS_PERMITIDOS.contains(rotulo), "rotulo clicado fora do previsto: " + rotulo + " em " + janela);
            }
        }
        for (String proibido : NUNCA_CLICADOS) {
            assertFalse(janela.contains(proibido), janela);
        }
        assertTrue(aba.pagina().url().endsWith("incdh-05-predoc.html"), aba.pagina().url());
    }

    @Test
    void exibirRecebeCadaTelaAntesDeSeguirParaAProxima() throws IOException {
        Aba aba = abrir("incdh-01-inicial", Map.of());
        List<String> janelasNaHora = new ArrayList<>();
        preenchedor(aba, pedido("17")).preencherTudo(r -> janelasNaHora.add(janela(aba)));

        assertEquals(5, janelasNaHora.size());
        // Quando a 1a tela foi exibida, ainda nao havia Incluir; quando a 3a foi, ainda nao havia aba de pagamento.
        assertFalse(janelasNaHora.get(0).contains("Incluir"), janelasNaHora.get(0));
        assertFalse(janelasNaHora.get(2).contains("Dados de Pagamento"), janelasNaHora.get(2));
        assertFalse(janelasNaHora.get(3).endsWith("|Pré-Doc|Confirmar"), janelasNaHora.get(3));
    }

    @Test
    void paradaNoMeioNaoSeguePraProximaTela() throws IOException {
        // Subelemento esperado diferente do da tela 03 (17): a tela 3 diverge e nada da tela 4 acontece.
        Aba aba = abrir("incdh-01-inicial", Map.of());
        List<String> exibidas = new ArrayList<>();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> preenchedor(aba, pedido("99")).preencherTudo(r -> exibidas.add(r.tela())));

        assertFalse(e.getMessage().isBlank());
        assertEquals(List.of("Copiar de", "Dados Básicos"), exibidas);
        String janela = janela(aba);
        assertTrue(janela.endsWith("|Principal Com Orçamento"), janela);
        assertFalse(janela.contains("Dados de Pagamento"), janela);
        assertFalse(janela.contains("Pré-Doc"), janela);
        assertEquals("0,00", aba.pagina().inputValue(
                "[id='form_manterDocumentoHabil:lista_PCO:0:PCO_item_valor_item_input']"));
    }

    @Test
    void abaExtraDurantePreencherTudoParaAntesDoProximoCampo() throws IOException {
        Path pasta = cadeia(Map.of());
        Aba aba = chrome.abrir(pasta.resolve("incdh-01-inicial.html"), null, LIMITE_CURTO);
        List<String> exibidas = new ArrayList<>();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido("17")).preencherTudo(r -> {
            exibidas.add(r.tela());
            // O usuario abre outra aba do SIAFI logo depois da primeira tela.
            aba.pagina().context().newPage().navigate(pasta.resolve("incdh-01-inicial.html").toUri().toString());
        }));

        assertTrue(e.getMessage().contains("outra aba com página aberta"), e.getMessage());
        assertEquals(List.of("Copiar de"), exibidas);
        assertFalse(janela(aba).contains("Incluir"), janela(aba));
    }

    @Test
    void seletorApontandoParaRegistrarERecusadoSemClicar() throws IOException {
        Path pasta = cadeia(Map.of());
        // Alguem reescreve o seletor do Confirmar do Pre-Doc para o botao Registrar da mesma tela.
        Aba aba = chrome.abrirComSeletores(pasta.resolve("incdh-05-predoc.html"),
                Map.of("incdh.predoc.botao_confirmar", "[id='form_manterDocumentoHabil:btnRegistrar']"), LIMITE_CURTO);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido("17")).preencherPreDoc());

        assertTrue(e.getMessage().contains("controle proibido"), e.getMessage());
        assertFalse(janela(aba).contains("Registrar"), janela(aba));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    // ---- dados sensiveis fora de toString --------------------------------------------------------------------

    @Test
    void toStringDosResultadosNaoExpoeBancoAgenciaContaNemCnpj() {
        Conferencia conta = new Conferencia("Conta (favorecido)", "", "56789-0", Conferencia.Nivel.INFO);
        Conferencia emitente = new Conferencia("Emitente", CNPJ, CNPJ, Conferencia.Nivel.OK);
        ResultadoTela resultado = new ResultadoTela("Pré-Doc", List.of(conta, emitente));

        for (String texto : List.of(conta.toString(), emitente.toString(), resultado.toString())) {
            assertFalse(texto.contains("56789"), texto);
            assertFalse(texto.contains(CNPJ), texto);
        }
        assertTrue(resultado.toString().contains("Conta (favorecido)"));
    }

    @Test
    void toStringDoPreDocLidoNaoTrazOsDadosBancariosDaTela() throws IOException {
        Aba aba = abrir("incdh-05-predoc", Map.of());
        PedidoDh pedido = new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", CNPJ, "ACME", "DESCRICAO DA NE", "17",
                List.of(nf("5070", "2026-10-01", "111.02")), LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 7));
        ResultadoTela resultado = preenchedor(aba, pedido).preencherPreDoc();

        Conferencia conta = resultado.itens().stream().filter(c -> c.campo().equals("Conta (favorecido)"))
                .findFirst().orElseThrow();
        assertFalse(conta.lido().isBlank());
        assertFalse(resultado.toString().contains(conta.lido()), resultado.toString());
        assertFalse(resultado.toString().contains("56789"), resultado.toString());
    }
}
