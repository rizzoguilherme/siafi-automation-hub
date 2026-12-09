package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.dh.DhPermissions;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Aba Dedução do incdh sobre as telas salvas (docs/telas-siafi/incdh_aba_deducao*.html), com dados fictícios. */
class DeducaoIncdhPageTest {
    private static NavegadorDeTeste chrome;

    private static final String POPUP = "incdh_aba_deducao_pop_up_calculo_de_receita.html";
    private static final String COPIADA = "incdh_aba_deducao.html";
    private static final String PREDOC = "incdh_aba_deducao_depois_dos_dois_confirmados.html";
    private static final String RECEITA_POPUP = "form_manterDocumentoHabil:listaDeducao:0:valorReceitaModalReceita\" "
            + "class=\"unit unitData\">0,00<";

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(DhPermissions.padrao());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    /** Os seletores padrão como Properties (o html() de teste recebe Properties). */
    private static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }

    /** Guarda, na própria página, o id de cada controle clicado (ordem), para provar qual botão foi clicado. */
    private static void gravarCliques(NavegadorDeTeste.Aba aba, String... ids) {
        aba.pagina().evaluate("ids => { window.clicados = []; ids.forEach(id => document.getElementById(id)"
                + ".addEventListener('click', () => window.clicados.push(id))); }", List.of(ids));
    }

    @SuppressWarnings("unchecked")
    private static List<String> cliques(NavegadorDeTeste.Aba aba) {
        return ((List<Object>) aba.pagina().evaluate("() => window.clicados")).stream().map(String::valueOf).toList();
    }

    /** A máscara de valor do SIAFI no percentual do popup (a tela salva é estática): dígitos entram da direita, 2 casas. */
    private static void comMascaraNoPercentual(NavegadorDeTeste.Aba aba) {
        aba.pagina().evaluate("id => { const e = document.getElementById(id); e.addEventListener('input', () => {"
                + " const d = e.value.replace(/\\D/g, ''); e.value = (parseInt(d || '0', 10) / 100).toFixed(2)"
                + ".replace('.', ','); }); }", "form_manterDocumentoHabil:listaDeducao:0:valorPercentualModalReceita_input");
    }

    @Test
    void digitosDoPercentual() {
        assertEquals("220", DeducaoIncdhPage.digitosDoPercentual("2,2"));
        assertEquals("124", DeducaoIncdhPage.digitosDoPercentual("1,24"));
        assertEquals("945", DeducaoIncdhPage.digitosDoPercentual("9,45"));
        assertEquals("500", DeducaoIncdhPage.digitosDoPercentual("5"));
    }

    private static final String P = "form_manterDocumentoHabil:listaDeducao:0:";
    private static final String CONFIRMAR_LINHA = P + "deducao_tabela_recolhimentos_painel_confirmar";
    private static final String CONFIRMAR_POPUP = P + "botaoConfirmarCalculoValorReceita";
    private static final String CONFIRMAR_PAINEL = "form_manterDocumentoHabil:listaDeducao_painel_confirmar";
    private static final String BOTAO_PREDOC = P + "btnPredoc";

    private static void assertValor(String esperado, BigDecimal lido) {
        assertEquals(0, new BigDecimal(esperado).compareTo(lido), "esperado " + esperado + ", lido " + lido);
    }

    @Test
    void lerNaAbaCopiada() {
        var aba = chrome.fixture(COPIADA);
        var campos = new DeducaoIncdhPage(aba.navegador()).ler();
        assertEquals("999001", campos.ugPagadora());
        assertEquals("6147", campos.codigo());
        assertEquals("17001", campos.natureza());
        assertEquals(1, campos.linhasDeRecolhedor());
        assertEquals("11222333000181", campos.recolhedor());
    }

    @Test
    void lerComALinhaCopiadaJaEmEdicao() {
        var aba = chrome.fixture(POPUP);
        var campos = new DeducaoIncdhPage(aba.navegador()).ler();
        assertEquals(1, campos.linhasDeRecolhedor());
        assertEquals(aba.navegador().valor("incdh.deducao.recolhedor").strip(), campos.recolhedor());
    }

    @Test
    void lerParaSeHaDuasLinhasDeRecolhedor() {
        String html = "<input id=\"form_manterDocumentoHabil:listaDeducao:0:inputUgPagadoraDeducao_input\" value=\"999001\">"
                + "<input id=\"form_manterDocumentoHabil:listaDeducao:0:campoInscricaoA_deducao_input_darf_input\" value=\"6147\">"
                + "<input id=\"form_manterDocumentoHabil:listaDeducao:0:campoInscricaoB_deducao_input_inscr_input\" value=\"17001\">"
                + "<span id=\"form_manterDocumentoHabil:listaDeducao:0:deducao_tabela_recolhimentos:0:"
                + "deducao_tabela_recolhimentos_recolhedor_outputText\">11222333000181</span>"
                + "<span id=\"form_manterDocumentoHabil:listaDeducao:0:deducao_tabela_recolhimentos:1:"
                + "deducao_tabela_recolhimentos_recolhedor_outputText\">11222333000181</span>";
        var aba = chrome.html(html, seletoresPadrao(), DhPermissions.padrao());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DeducaoIncdhPage(aba.navegador()).ler());
        assertTrue(e.getMessage().contains("Recolhedor"), e.getMessage());
    }

    @Test
    void abrirAbaNaCopiaComAAbaJaAberta() {
        var aba = chrome.fixture(COPIADA);
        assertDoesNotThrow(() -> new DeducaoIncdhPage(aba.navegador()).abrirAba());
    }

    @Test
    void digitarCodigoENaturezaConferidos() {
        var aba = chrome.fixture(COPIADA);
        var pagina = new DeducaoIncdhPage(aba.navegador());
        pagina.digitarCodigo("6147");
        pagina.digitarNatureza("17001");
        assertEquals("6147", aba.navegador().valor("incdh.deducao.codigo"));
        assertEquals("17001", aba.navegador().valor("incdh.deducao.natureza"));
        assertThrows(IllegalArgumentException.class, () -> pagina.digitarCodigo("614"));
        assertThrows(IllegalArgumentException.class, () -> pagina.digitarNatureza("1700"));
    }

    @Test
    void digitarDatasConferidas() {
        var aba = chrome.fixture(COPIADA);
        new DeducaoIncdhPage(aba.navegador()).digitarDatas(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 20));
        assertEquals("20/11/2026", aba.navegador().valor("incdh.deducao.data_vencimento"));
        assertEquals("20/11/2026", aba.navegador().valor("incdh.deducao.data_pagamento"));
    }

    @Test
    void editarRecolhedorNaLinhaEmEdicao() {
        var aba = chrome.fixture(POPUP);
        var pagina = new DeducaoIncdhPage(aba.navegador());
        pagina.editarRecolhedor("11222333000181", new BigDecimal("812.00"));
        assertEquals("11222333000181", aba.navegador().valor("incdh.deducao.recolhedor"));
        assertEquals("812,00", aba.navegador().valor("incdh.deducao.base"));
    }

    @Test
    void editarRecolhedorParaSemLinhaEmEdicao() {
        var aba = chrome.fixture(COPIADA);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DeducaoIncdhPage(aba.navegador()).editarRecolhedor("11222333000181", new BigDecimal("812.00")));
        assertTrue(e.getMessage().contains("Recolhedor"), e.getMessage());
    }

    @Test
    void popupCalculoDevolveOValorExibido() {
        var aba = chrome.fixture(POPUP);
        comMascaraNoPercentual(aba);
        // A fixture é estática: o Calcular não roda, então a Receita lida é a que a tela mostra (0,00 antes do cálculo).
        BigDecimal receita = new DeducaoIncdhPage(aba.navegador()).calcularReceita("2,2");
        assertValor("0.00", receita);
    }

    @Test
    void popupCalculoLeAReceitaDepoisDoCalculo() throws Exception {
        String original = Files.readString(Path.of("docs", "telas-siafi", POPUP));
        String com17 = original.replace(RECEITA_POPUP, RECEITA_POPUP.replace("0,00<", "17,86<"));
        assertNotEquals(original, com17, "a Receita da fixture precisa estar no HTML");
        var aba = chrome.html(com17, seletoresPadrao(), DhPermissions.padrao());
        comMascaraNoPercentual(aba);
        assertValor("17.86", new DeducaoIncdhPage(aba.navegador()).calcularReceita("2,2"));
    }

    @Test
    void popupCalculoParaSeOPopupNaoAbre() {
        var aba = chrome.fixture(POPUP);
        // Esconde o próprio campo do percentual: o popup "não abriu" para a ferramenta, que tem que parar.
        aba.pagina().evaluate("id => document.getElementById(id).style.display = 'none'",
                "form_manterDocumentoHabil:listaDeducao:0:valorPercentualModalReceita_input");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DeducaoIncdhPage(aba.navegador()).calcularReceita("2,2"));
        assertTrue(e.getMessage().contains("popup"), e.getMessage());
    }

    @Test
    void lerValorReceitaDaLinha() {
        var aba = chrome.fixture(POPUP);
        assertValor("17.86", new DeducaoIncdhPage(aba.navegador()).lerValorReceitaDaLinha());
    }

    @Test
    void confirmacoesClicamNosBotoesCertosNaOrdem() {
        var aba = chrome.fixture(POPUP);
        gravarCliques(aba, CONFIRMAR_POPUP, CONFIRMAR_LINHA, CONFIRMAR_PAINEL);
        var pagina = new DeducaoIncdhPage(aba.navegador());
        pagina.confirmarCalculo();
        pagina.confirmarLinha();
        pagina.confirmarPainel();
        assertEquals(List.of(CONFIRMAR_POPUP, CONFIRMAR_LINHA, CONFIRMAR_PAINEL), cliques(aba));
    }

    @Test
    void abrirPredocDaDeducaoDepoisDosDoisConfirmados() {
        var aba = chrome.fixture(PREDOC);
        assertTrue(aba.navegador().existe("incdh.deducao.botao_predoc"));
        gravarCliques(aba, BOTAO_PREDOC);
        assertDoesNotThrow(() -> new DeducaoIncdhPage(aba.navegador()).abrirPredocDaDeducao());
        assertEquals(List.of(BOTAO_PREDOC), cliques(aba));
    }
}
