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
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

/**
 * Copiar de e Dados Básicos contra as telas ficticias navegaveis do incdh. As telas salvas nunca sao editadas:
 * as variacoes sao copias gravadas numa pasta temporaria.
 */
class DadosBasicosTest {
    private static final Path TELAS = Path.of("docs", "telas-siafi");
    private static final Duration LIMITE_CURTO = Duration.ofMillis(300);
    private static final String CNPJ = "11222333000181";

    /**
     * Guarda, a cada clique, o valor dos campos que a ferramenta digita (a pagina muda ao confirmar e o valor se
     * perderia). Fica no sessionStorage para nao mexer no window.name, que a fixture usa para listar os cliques.
     */
    private static final String REGISTRA_DIGITADOS = """
            document.addEventListener('click', function () {
              try {
                var r = [];
                document.querySelectorAll('input, textarea').forEach(function (e) {
                  if (e.id && /numeroDocumentoHabilCopiarDe_input|anoExercicioSiafiCopiarDe_input|codigoTipoDocHabil_input|tableDocsOrigem:\\d+:(emitenteDocOrigem|dataEmissaoDocOrigem|numeroDocOrigem|valorDocOrigem)|observacao$|dataVencimento|dataAteste/.test(e.id)) {
                    r.push(e.id.replace('form_manterDocumentoHabil:', '') + '=' + e.value);
                  }
                });
                sessionStorage.setItem('digitados', (sessionStorage.getItem('digitados') || '') + '\\n' + r.join(';'));
              } catch (x) {}
            }, true);
            """;

    /** Segunda NF: a linha em edicao e a de indice 1 (a primeira ja confirmada ocupa o 0). */
    private static final String SEGUNDA_LINHA_EM_EDICAO = """
            <script>(function () {
              if ((window.name.match(/Incluir/g) || []).length < 2) return;
              document.querySelectorAll('[id*="tableDocsOrigem:0:"], [name*="tableDocsOrigem:0:"]').forEach(function (e) {
                if (e.id) e.id = e.id.replace('tableDocsOrigem:0:', 'tableDocsOrigem:1:');
                if (e.name) e.name = e.name.replace('tableDocsOrigem:0:', 'tableDocsOrigem:1:');
              });
            })();</script>
            """;

    /** Segunda NF confirmada: a tabela passa a ter a linha 0 e a linha 1 (copia da primeira). */
    private static final String SEGUNDA_LINHA_CONFIRMADA = """
            <script>(function () {
              if ((window.name.match(/Incluir/g) || []).length < 2) return;
              var celula = document.getElementById('form_manterDocumentoHabil:tableDocsOrigem:0:numeroDocOrigem_outputText');
              var linha = celula && celula.closest('tr');
              if (!linha) return;
              var copia = document.createElement('table');
              copia.innerHTML = '<tbody>' + linha.outerHTML.split('tableDocsOrigem:0:').join('tableDocsOrigem:1:') + '</tbody>';
              linha.parentNode.appendChild(copia.querySelector('tr'));
            })();</script>
            """;

    static final Map<String, UnaryOperator<String>> BASE = Map.of(
            "incdh-02b-origem-em-edicao", html -> trocar(html, "</body>", SEGUNDA_LINHA_EM_EDICAO + "</body>"),
            // A tela 02c salva traz o erro ER0272 do SIAFI (Valor do Documento diferente da soma): nas copias dos
            // testes de caminho feliz ele e retirado; o teste mensagemDoSiafiNaTelaPara usa a tela salva como esta.
            "incdh-02c-basicos-preenchidos", html -> trocar(
                    html.replaceFirst("(?s)<dt class=\"errorFatalMessage\">.*?</dt>", ""),
                    "</body>", SEGUNDA_LINHA_CONFIRMADA + "</body>"));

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

    private static NotaFiscal nf(String numero, String emissao, String valor) {
        return new NotaFiscal(numero, LocalDate.parse(emissao), new BigDecimal(valor));
    }

    private static PedidoDh pedido(String descricao, NotaFiscal... nfs) {
        return new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", CNPJ, "ACME", descricao, "01",
                List.of(nfs), LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 7));
    }

    /** 100,00 + 11,02: bate com o Valor do Documento da tela 02c (111,02). */
    private static PedidoDh pedidoDuasNfs() {
        return pedido("DESCRICAO DA NE", nf("5070", "2026-10-01", "100.00"), nf("5071", "2026-10-02", "11.02"));
    }

    private static PedidoDh pedidoUmaNf() {
        return pedido("DESCRICAO DA NE", nf("5070", "2026-10-01", "111.02"));
    }

    /** Copia as telas incdh-* para uma pasta nova, com as trocas base e as do teste (por nome do arquivo, sem .html). */
    private Path cadeia(Map<String, UnaryOperator<String>> extras) throws IOException {
        Path pasta = Files.createTempDirectory(tmp, "cadeia");
        List<Path> telas;
        try (var lista = Files.list(TELAS)) {
            telas = lista.filter(f -> f.getFileName().toString().matches("incdh-0.*\\.html")).toList();
        }
        for (Path tela : telas) {
            String nome = tela.getFileName().toString().replace(".html", "");
            String html = Files.readString(tela, StandardCharsets.UTF_8);
            if (BASE.containsKey(nome)) {
                html = BASE.get(nome).apply(html);
            }
            if (extras.containsKey(nome)) {
                html = extras.get(nome).apply(html);
            }
            Files.writeString(pasta.resolve(tela.getFileName()), html, StandardCharsets.UTF_8);
        }
        return pasta;
    }

    /** As telas sao arquivos locais: a espera curta basta, e o que nao existe so e descoberto depois dela. */
    private Aba abrirCadeiaRapida(String tela, Map<String, UnaryOperator<String>> extras) throws IOException {
        return chrome.abrir(cadeia(extras).resolve(tela + ".html"), REGISTRA_DIGITADOS, LIMITE_CURTO);
    }

    private static String janela(Aba aba) {
        return (String) aba.pagina().evaluate("window.name");
    }

    private static String digitados(Aba aba) {
        Object log = aba.pagina().evaluate("sessionStorage.getItem('digitados')");
        return log == null ? "" : log.toString();
    }

    private static PreenchimentoDhService preenchedor(Aba aba, PedidoDh pedido) {
        return new PreenchimentoDhService(aba.navegador(), pedido);
    }

    // ---- Copiar de -----------------------------------------------------------------------------------------

    @Test
    void copiarDeSelecionaNpDigitaAOrigemEConfirma() {
        Aba aba = chrome.abrir(TELAS.resolve("incdh-01-inicial.html"), REGISTRA_DIGITADOS, LIMITE_CURTO);
        ResultadoTela resultado = preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe();

        assertTrue(janela(aba).endsWith("|Copiar de|Confirmar"), janela(aba));
        String log = digitados(aba);
        assertTrue(log.contains("numeroDocumentoHabilCopiarDe_input=555"), log);
        assertFalse(log.contains("2026NP"), log);
        assertTrue(log.contains("codigoTipoDocHabil_input=NP"), log);
        assertEquals("Copiar de", resultado.tela());
        assertTrue(resultado.avisos().isEmpty());
    }

    @Test
    void tipoDeDocumentoQueNaoLeNpEDigitadoELidoDeVolta() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-01-inicial",
                html -> trocar(html, "value=\"NP\" class=\"focoInicial_0", "value=\"\" class=\"focoInicial_0")));
        preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe();

        assertTrue(digitados(aba).contains("codigoTipoDocHabil_input=NP"), digitados(aba));
        assertTrue(janela(aba).endsWith("|Copiar de|Confirmar"), janela(aba));
    }

    @Test
    void painelDoCopiarDeQueNaoAbreParaSemDigitar() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-01-inicial",
                html -> html.replaceFirst("(id=\"form_manterDocumentoHabil:btnCopiarDe\"[^>]*?)onclick=\"[^\"]*\"",
                        "$1onclick=\"window.name+='|Copiar de'; return false;\"")));
        assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe());
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void anoDoCopiarDeDiferenteDaOrigemParaSemDigitarNada() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-01b-copiar-de",
                html -> trocar(html, "anoExercicioSiafiCopiarDe_input\" type=\"text\" name=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"2026\"",
                        "anoExercicioSiafiCopiarDe_input\" type=\"text\" name=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"2025\"")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe());

        assertTrue(e.getMessage().contains("2025") && e.getMessage().contains("2026"), e.getMessage());
        assertFalse(digitados(aba).contains("numeroDocumentoHabilCopiarDe_input=555"), digitados(aba));
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void anoDoCopiarDeEDigitadoQuandoAOrigemEDoExercicioAnterior() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-01b-copiar-de",
                html -> trocar(html, "anoExercicioSiafiCopiarDe_input\" type=\"text\" name=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"2026\"",
                        "anoExercicioSiafiCopiarDe_input\" type=\"text\" name=\"form_manterDocumentoHabil:anoExercicioSiafiCopiarDe_input\" value=\"2027\"")));
        ResultadoTela resultado = preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe();

        String log = digitados(aba);
        assertTrue(log.contains("numeroDocumentoHabilCopiarDe_input=555"), log);
        assertTrue(log.contains("anoExercicioSiafiCopiarDe_input=2026"), log); // valor no clique do Confirmar
        assertTrue(janela(aba).endsWith("|Copiar de|Confirmar"), janela(aba));
        assertTrue(resultado.avisos().isEmpty());
    }

    @Test
    void numeroDaOrigemTruncadoPeloCampoParaAntesDeConfirmar() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-01b-copiar-de",
                html -> trocar(html, "size=\"6\" style=\"text-align:right;padding-right:1px;\" tabindex=\"\">",
                        "size=\"6\" maxlength=\"2\" style=\"text-align:right;padding-right:1px;\" tabindex=\"\">")));
        assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe());
        assertFalse(janela(aba).contains("Confirmar"), janela(aba));
    }

    @Test
    void painelModalDeErroDepoisDoConfirmarDoCopiarDeParaComOTexto() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-01-inicial", Map.of("incdh-02-basicos", this::comPainelDeErroVisivel));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe());

        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("ER9999"), String.valueOf(e.respostaSiafi()));
        assertTrue(janela(aba).endsWith("|Copiar de|Confirmar"), janela(aba));
    }

    @Test
    void painelModalEscondidoDasTelasSalvasNaoParaOFluxo() {
        Aba aba = chrome.abrir(TELAS.resolve("incdh-01-inicial.html"), REGISTRA_DIGITADOS, LIMITE_CURTO);
        preenchedor(aba, pedidoUmaNf()).iniciarComCopiarDe();
    }

    /** Mostra o painel de erro do DH (pai e container) com um texto de erro, como o RichFaces faz ao abrir. */
    private String comPainelDeErroVisivel(String html) {
        String visivel = trocar(html, "<div id=\"modal_erro_DH\" style=\"display: none;\">", "<div id=\"modal_erro_DH\">");
        visivel = trocar(visivel, "id=\"modal_erro_DHContainer\" style=\"position: absolute; display: none;",
                "id=\"modal_erro_DHContainer\" style=\"position: absolute; display: block;");
        return trocar(visivel, "<span id=\"modal_erro_DH_mensagem\">", "<span id=\"modal_erro_DH_mensagem\">ER9999 teste ");
    }

    // ---- Dados Básicos -------------------------------------------------------------------------------------

    @Test
    void umaLinhaDeOrigemPorNfComNumeroNoPadrao() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of());
        PedidoDh pedido = pedidoDuasNfs();
        ResultadoTela resultado = preenchedor(aba, pedido).preencherDadosBasicos();

        String log = digitados(aba);
        for (String esperado : List.of(
                "tableDocsOrigem:0:emitenteDocOrigem_input=" + CNPJ,
                "tableDocsOrigem:0:dataEmissaoDocOrigem_calendarInputDate=01/10/2026",
                "tableDocsOrigem:0:numeroDocOrigem_input=NF.5070.ACME",
                "tableDocsOrigem:0:valorDocOrigem_input=100,00",
                "tableDocsOrigem:1:emitenteDocOrigem_input=" + CNPJ,
                "tableDocsOrigem:1:dataEmissaoDocOrigem_calendarInputDate=02/10/2026",
                "tableDocsOrigem:1:numeroDocOrigem_input=NF.5071.ACME",
                "tableDocsOrigem:1:valorDocOrigem_input=11,02",
                "dataVencimento_calendarInputDate=13/10/2026",
                "dataAteste_calendarInputDate=07/10/2026",
                "observacao=" + pedido.observacao())) {
            assertTrue(log.contains(esperado), "faltou " + esperado + " em:\n" + log);
        }
        assertTrue(janela(aba).contains("|Incluir|Confirmar|Incluir|Confirmar|Confirmar Dados Básicos"), janela(aba));
        assertTrue(janela(aba).endsWith("|Confirmar Dados Básicos"), janela(aba));
        assertFalse(janela(aba).contains("Encargo"), janela(aba));
        assertEquals("Dados Básicos", resultado.tela());
        assertTrue(resultado.avisos().isEmpty(), resultado.toString());
        assertTrue(resultado.itens().stream().anyMatch(c -> c.campo().equals("Valor do Documento")
                && c.nivel() == Conferencia.Nivel.OK), resultado.toString());
    }

    /** O SIAFI mostra o Emitente da linha em edição só como texto, sem campo editável. */
    private static UnaryOperator<String> emitenteSoComoTexto(String texto) {
        return html -> trocar(html, "</body>", "<script>(function () {"
                + "var i = document.getElementById('form_manterDocumentoHabil:tableDocsOrigem:0:emitenteDocOrigem_input');"
                + "var t = document.createElement('span');"
                + "t.id = 'form_manterDocumentoHabil:tableDocsOrigem:0:emitenteDocOrigem_output';"
                + "t.textContent = '" + texto + "';"
                + "i.parentNode.replaceChild(t, i);})();</script></body>");
    }

    @Test
    void emitenteSoComoTextoComOCnpjDoPedidoSegueSemDigitarNele() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao", emitenteSoComoTexto(CNPJ)));
        preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos();

        String log = digitados(aba);
        assertFalse(log.contains("emitenteDocOrigem_input"), log);
        assertTrue(log.contains("tableDocsOrigem:0:numeroDocOrigem_input=NF.5070.ACME"), log);
    }

    @Test
    void emitenteSoComoTextoDeOutroCnpjParaSemDigitarNada() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao", emitenteSoComoTexto("99888777000166")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("Emitente"), e.getMessage());
        assertFalse(digitados(aba).contains("numeroDocOrigem_input=NF"), digitados(aba));
    }

    @Test
    void semEmitenteEmLugarNenhumParaComAFormaDaTabela() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao", html -> trocar(html, "</body>",
                "<script>document.getElementById('form_manterDocumentoHabil:tableDocsOrigem:0:emitenteDocOrigem_input').remove();</script></body>")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("Emitente"), e.getMessage());
    }

    @Test
    void faltandoOutroCampoDaLinhaOErroTrazAFormaDaTabelaSemDigitos() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao", html -> trocar(html, "</body>",
                "<script>document.getElementById('form_manterDocumentoHabil:tableDocsOrigem:0:valorDocOrigem_input').remove();</script></body>")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("valor"), e.getMessage());
        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("numeroDocOrigem_input"), String.valueOf(e.respostaSiafi()));
        assertFalse(e.respostaSiafi().contains("11222333000181"), e.respostaSiafi());
    }

    @Test
    void observacaoMaiorQueOLimiteParaSemTruncarENemTocarNosCampos() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02-basicos",
                html -> trocar(html, "textAreaMaxLength(this, 468)", "textAreaMaxLength(this, 20)")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("Observação"), e.getMessage());
        assertTrue(e.getMessage().contains("20"), e.getMessage());
        // Nada digitado: o campo segue com o texto copiado da origem e nenhuma linha foi incluida.
        String texto = (String) aba.pagina().inputValue("[id='form_manterDocumentoHabil:observacao']");
        assertTrue(texto.startsWith("CONTRATA"), texto);
        assertFalse(janela(aba).contains("Incluir"), janela(aba));
    }

    @Test
    void numeroDocOrigemMaiorQueOLimiteLidoDoCampoParaSemTruncar() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao",
                html -> trocar(html, "maxlength=\"17\"", "maxlength=\"10\"")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("10"), e.getMessage());
        assertEquals("", aba.pagina().inputValue("[id='form_manterDocumentoHabil:tableDocsOrigem:0:numeroDocOrigem_input']"));
        assertTrue(janela(aba).endsWith("|Incluir"), janela(aba));
    }

    @Test
    void valorDoDocumentoDiferenteDaSomaParaCitandoOsDoisValores() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of());
        PedidoDh pedido = pedido("DESCRICAO DA NE", nf("5070", "2026-10-01", "3075.40"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedido).preencherDadosBasicos());

        String texto = e.getMessage();
        assertTrue(texto.contains("3.075,40") && texto.contains("111,02"), texto);
        assertTrue(janela(aba).endsWith("|Confirmar Dados Básicos"), janela(aba));
    }

    @Test
    void mensagemDoSiafiNaTelaParaComOTextoDela() {
        // A tela 02c salva, sem retocar, traz o ER0272 do SIAFI: a ferramenta para e mostra o texto.
        Aba aba = chrome.abrir(TELAS.resolve("incdh-02-basicos.html"), REGISTRA_DIGITADOS, LIMITE_CURTO);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("ER0272"), e.getMessage());
        assertFalse(janela(aba).contains("Confirmar Dados"), janela(aba));
    }

    @Test
    void dialogoAbertoPeloConfirmarDadosBasicosParaComOTextoSemFecharNemAceitar() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02c-basicos-preenchidos",
                html -> html.replaceFirst("(id=\"form_manterDocumentoHabil:btnConfirmarDadosBasicos\"[^>]*?)onclick=\"",
                        "$1onclick=\"alert('Dados Basicos incompletos'); ")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());

        assertEquals("Dados Basicos incompletos", e.respostaSiafi());
        // O dialogo continua aberto (a ferramenta nao o fecha nem aceita): a pagina nem responde a leituras.
        assertEquals("Dados Basicos incompletos", aba.dialogos().pendente().orElseThrow());
    }

    @Test
    void vencimentoDiferenteDaSugestaoDaEmissaoContabilGeraAviso() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of());
        // A tela fictícia traz emissão contábil 06/10/2026: a sugestão seria 13/10/2026.
        PedidoDh pedido = new PedidoDh(new NumeroNE(2026, 999), "2026NP000555", CNPJ, "ACME", "SERVICO", "01",
                List.of(nf("5070", "2026-10-01", "111.02")), LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 7));
        ResultadoTela resultado = preenchedor(aba, pedido).preencherDadosBasicos();

        assertEquals(1, resultado.avisos().size(), resultado.toString());
        assertEquals("Emissão contábil", resultado.avisos().get(0).campo());
        assertTrue(resultado.avisos().get(0).lido().contains("06/10/2026"), resultado.toString());
        assertTrue(janela(aba).endsWith("|Confirmar Dados Básicos"), janela(aba));
    }

    @Test
    void modeloSalcGeraAvisoEContinua() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of());
        PedidoDh pedido = pedido("SERVICO XX DO MODELO", nf("5070", "2026-10-01", "111.02"));
        ResultadoTela resultado = preenchedor(aba, pedido).preencherDadosBasicos();

        assertEquals(1, resultado.avisos().size(), resultado.toString());
        assertEquals("Observação", resultado.avisos().get(0).campo());
        assertEquals(Conferencia.Nivel.AVISO, resultado.avisos().get(0).nivel());
        assertTrue(janela(aba).endsWith("|Confirmar Dados Básicos"), janela(aba));
    }

    @Test
    void abaExtraNoMeioParaAntesDeIncluirASegundaNf() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02c-basicos-preenchidos",
                html -> trocar(html, "</body>", "<script>window.open('incdh-02d-encargo.html', '_blank');</script></body>")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoDuasNfs()).preencherDadosBasicos());

        assertTrue(e.getMessage().contains("outra aba com página aberta"), e.getMessage());
        assertEquals(1, Pattern.compile("\\|Incluir").matcher(janela(aba)).results().count(), janela(aba));
    }

    @Test
    void comLinhaConfirmadaNaoHaCampoDeOrigemEmEdicao() {
        // Tela 02c salva: a linha ja confirmada virou texto, entao nenhum _input de origem casa com os seletores.
        Aba aba = chrome.abrir(TELAS.resolve("incdh-02c-basicos-preenchidos.html"), null, LIMITE_CURTO);
        for (String campo : List.of("emitente", "data_emissao", "numero", "valor")) {
            assertEquals(0, aba.navegador().contar("incdh.basicos.origem." + campo), campo);
        }
        assertEquals(1, aba.navegador().contar("incdh.basicos.origem.numero_confirmado"));
    }

    @Test
    void doisCamposDeOrigemEmEdicaoParamEmVezDeDigitarNaLinhaErrada() throws IOException {
        Aba aba = abrirCadeiaRapida("incdh-02-basicos", Map.of("incdh-02b-origem-em-edicao", html -> html.replaceFirst(
                "(<input id=\"form_manterDocumentoHabil:tableDocsOrigem:0:numeroDocOrigem_input\"[^>]*>)",
                "$1<input id=\"form_manterDocumentoHabil:tableDocsOrigem:1:numeroDocOrigem_input\" type=\"text\">")));
        assertThrows(ParadaNoSiafiException.class, () -> preenchedor(aba, pedidoUmaNf()).preencherDadosBasicos());
        assertEquals("", aba.pagina().inputValue("[id='form_manterDocumentoHabil:tableDocsOrigem:0:numeroDocOrigem_input']"));
        assertEquals("", aba.pagina().inputValue("[id='form_manterDocumentoHabil:tableDocsOrigem:1:numeroDocOrigem_input']"));
    }
}
