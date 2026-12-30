package br.tesouraria.siafi.core.navegacao;

import br.tesouraria.siafi.dh.DhPermissions;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.Texto;

class NavegadorTest {
    static NavegadorDeTeste chrome;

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

    private static Properties seletores() {
        Properties p = new Properties();
        p.setProperty("menu.botao_ir", "#b");
        p.setProperty("menu.comando", "#cmd");
        p.setProperty("condh.detalhe.numero", "#x");
        p.setProperty("condh.detalhe.observacao", "#obs");
        p.setProperty("condh.detalhe.aba_deducao", "#nao-existe");
        p.setProperty("condh.lista.linhas", "#l > li");
        return p;
    }

    @Test
    void dialogoAbertoPorCliqueViraParouComOTextoDoSiafi() {
        var aba = chrome.html("<p id='x'>ola</p>"
                + "<button id='b' onclick=\"alert('Atenção: valor inválido')\">Ir</button>",
                seletores());

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("menu.botao_ir"));
        assertEquals("Atenção: valor inválido", e.respostaSiafi());

        // Com o aviso ainda aberto, a espera seguinte também para e mostra o mesmo texto (as leituras e ações
        // limpam o aviso antigo no início, então só as esperas o preservam).
        ParadaNoSiafiException seguinte = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarCarregamento());
        assertEquals("Atenção: valor inválido", seguinte.respostaSiafi());
    }

    @Test
    void cliqueEmBotaoComRotuloProibidoERecusadoSemClicar() {
        for (String botao : new String[]{
                "<button id='b' onclick=\"window.clicou = true\">Salvar Rascunho</button>",
                "<input id='b' type='button' value='Verificar Consistência' onclick=\"window.clicou = true\">",
                "<button id='b' onclick=\"window.clicou = true\">  registrar </button>"}) {
            var aba = chrome.html(botao, seletores());
            ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("menu.botao_ir"), botao);
            assertTrue(e.respostaSiafi() != null && !e.respostaSiafi().isBlank(), botao);
            assertEquals(false, aba.pagina().evaluate("window.clicou === true"), botao);
        }
    }

    @Test
    void acoesForaDasListasPermitidasSaoErroDeProgramacao() {
        var aba = chrome.html("<textarea id='obs'>original</textarea><p id='x'>1</p>", seletores());
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().clicar("condh.detalhe.observacao"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().digitar("condh.detalhe.observacao", "novo"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().selecionar("condh.detalhe.observacao", "x"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().irPara("siafi"));
        assertEquals("original", aba.navegador().valor("condh.detalhe.observacao"));
    }

    @Test
    void leituraComSucessoLimpaAvisoAntigo() {
        var aba = chrome.html("<p id='x'> 1 </p>", seletores());
        aba.dialogos().registrar("velho");
        assertEquals("1", aba.navegador().texto("condh.detalhe.numero"));
        assertTrue(aba.dialogos().pendente().isEmpty());
    }

    @Test
    void contaLinhasEDizQuandoNaoExiste() {
        var aba = chrome.html("<ul id='l'><li>a</li><li>b</li></ul>", seletores());
        assertEquals(2, aba.navegador().contar("condh.lista.linhas"));
        assertFalse(aba.navegador().existe("condh.detalhe.aba_deducao"));
    }

    @Test
    void elementoQueNaoExisteViraParouComTelaInesperada() {
        var aba = chrome.html("<p>nada</p>", seletores());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().texto("condh.detalhe.numero"));
        assertTrue(e.getMessage().contains("Tela inesperada"), e.getMessage());
    }

    @Test
    void mensagemDeErroDoSiafiParaComOTextoDelaEmVezDeSeguir() {
        // Tela real (com dados fictícios) da pesquisa por credor inexistente.
        var aba = chrome.fixture("condh-falha-credor.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarCarregamento());
        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("ER0022"), e.getMessage());
        assertTrue(e.respostaSiafi().contains("não cadastrado"), e.getMessage());
    }

    @Test
    void advertenciaDoConneParaComOTextoDelaEmVezDeSeguir() {
        // Tela real (com dados fictícios) do CONNE quando a pesquisa não acha nenhuma NE.
        var aba = chrome.fixture("conne-erro.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarCarregamento());
        assertTrue(e.respostaSiafi().contains("AT0053"), e.getMessage());
        assertTrue(e.respostaSiafi().contains("nenhum registro"), e.getMessage());
    }

    @Test
    void telasSemMensagemNaoParamOCarregamento() {
        for (String arquivo : List.of("pagina-siafi.html", "conne-aberto.html", "conne-popup-aberto.html",
                "condh-aberto.html", "condh-pesquisado.html", "condh-abas.html", "condh-deducao-abas.html",
                "condh-principal-orcamento.html")) {
            var aba = chrome.fixture(arquivo);
            assertDoesNotThrow(() -> aba.navegador().aguardarCarregamento(), arquivo);
        }
    }

    @Test
    void rotulosDosCliquesPermitidosNasTelasReaisNaoSaoProibidos() {
        Seletores padrao = Seletores.padrao();
        int encontrados = 0;
        for (String arquivo : List.of("pagina-siafi.html", "conne-aberto.html", "conne-popup-aberto.html",
                "conne-erro.html", "condh-aberto.html", "condh-falha-credor.html", "condh-pesquisado.html",
                "condh-abas.html", "condh-deducao-abas.html", "condh-principal-orcamento.html")) {
            var aba = chrome.fixture(arquivo);
            for (String chave : DhPermissions.padrao().cliques()) {
                String seletor = padrao.get(chave, 0);
                Locator alvos = chave.startsWith("conne.")
                        ? aba.pagina().frameLocator(padrao.get("conne.frame")).locator(seletor)
                        : aba.pagina().locator(seletor);
                for (Locator alvo : alvos.all()) {
                    encontrados++;
                    String rotulo = String.valueOf(alvo.evaluate("e => (e.value || e.textContent || '').trim()"));
                    String normalizado = Texto.normalizar(rotulo);
                    for (String proibido : Navegador.ROTULOS_PROIBIDOS) {
                        assertFalse(normalizado.contains(proibido), arquivo + " " + chave + " -> " + rotulo);
                    }
                }
            }
        }
        assertTrue(encontrados >= 7, "o teste não encontrou os controles nas telas salvas: " + encontrados);
    }

    private static Properties seletoresComMensagem() {
        Properties p = seletores();
        p.setProperty("siafi.mensagem", "[id='mensagens'] .rich-messages-label");
        p.setProperty("conne.mensagem", "siafi-message [role='alert'] .ui-messages-detail");
        p.setProperty("conne.frame", "#iframe");
        return p;
    }

    private static final String MENSAGEM_HTML =
            "<div id=\"mensagens\"><dl><dt><span class=\"rich-messages-label\">ER0022 - não cadastrado</span></dt></dl></div>";

    @Test
    void aguardarResultadoEsperaOElementoQueApareceDepoisDeUmTempo() {
        var aba = chrome.html("<p>carregando</p><script>setTimeout(() => {"
                + " document.body.insertAdjacentHTML('beforeend', '<textarea id=\"obs\">ok</textarea>'); }, 800);</script>",
                seletoresComMensagem());
        // setContent executa o script inline da página sintética (só os scripts externos são bloqueados).
        long inicio = System.nanoTime();
        assertTrue(aba.navegador().aguardarResultado("condh.detalhe.observacao"));
        assertTrue((System.nanoTime() - inicio) / 1_000_000 >= 500, "tinha que esperar o elemento aparecer");
    }

    @Test
    void aguardarResultadoParaComOTextoDaMensagemQueApareceDepoisDeUmTempo() {
        var aba = chrome.html("<p>carregando</p><script>setTimeout(() => {"
                + " document.body.insertAdjacentHTML('beforeend', '" + MENSAGEM_HTML.replace("'", "\'") + "'); }, 800);</script>",
                seletoresComMensagem());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> aba.navegador().aguardarResultado("condh.detalhe.observacao"));
        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("ER0022"), e.getMessage());
    }

    @Test
    void aguardarResultadoDizFalsoQuandoNadaAparece() {
        var aba = chrome.html("<p>nada</p>", seletoresComMensagem());
        assertFalse(aba.navegador().aguardarResultado("condh.detalhe.observacao"));
    }

    @Test
    void aguardarResultadoDeixaAMensagemVencerOElementoEsperado() {
        var aba = chrome.html(MENSAGEM_HTML + "<textarea id=\"obs\">ok</textarea>", seletoresComMensagem());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> aba.navegador().aguardarResultado("condh.detalhe.observacao"));
        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("ER0022"), e.getMessage());
    }

    @Test
    void aguardarResultadoVeAdvertenciaDentroDoIframeDoConne() {
        var aba = chrome.fixture("conne-erro.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarResultado("conne.lista.linhas"));
        assertTrue(e.respostaSiafi().contains("AT0053"), e.getMessage());
    }

    @Test
    void aguardarResultadoComElementoDoIframeDoConneRetornaVerdadeiro() {
        var aba = chrome.fixture("conne-aberto.html");
        assertTrue(aba.navegador().aguardarResultado("conne.lista.linhas"));
    }

    /** Página com o CONNE num iframe mostrando AT0053; o "Ir" executa {@code aoIr}, que recarrega (ou não) o iframe. */
    private static String conneComAdvertencia(String aoIr) {
        return "<input id='cmd'><button id='b' onclick=\"" + aoIr + "\">Ir</button>"
                + "<iframe id='iframe' srcdoc=\"<input id=ano><siafi-message><div role=alert>"
                + "<span class=ui-messages-detail>(AT0053) Nenhum registro.</span></div></siafi-message>\"></iframe>";
    }

    private static Properties seletoresDoConne() {
        Properties p = seletoresComMensagem();
        p.setProperty("conne.filtro.ano", "#ano");
        return p;
    }

    @Test
    void irParaNaoConfundeAAdvertenciaDaPesquisaAnteriorDoConneComUmaResposta() {
        var aba = chrome.html(conneComAdvertencia(
                "setTimeout(() => { document.getElementById('iframe').srcdoc = '<input id=ano>'; }, 800)"), seletoresDoConne());
        aba.navegador().irPara("conne");
        assertTrue(aba.navegador().existe("conne.filtro.ano"));
        assertFalse(aba.navegador().existe("conne.mensagem"));
    }

    @Test
    void irParaParaQuandoAAdvertenciaDoConneNaoSome() {
        var aba = chrome.html(conneComAdvertencia(""), seletoresDoConne());
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().irPara("conne"));
        assertTrue(e.respostaSiafi() != null && e.respostaSiafi().contains("AT0053"), e.getMessage());
    }

    @Test
    void tituloDevolveOTituloDaPaginaAtual() {
        var aba = chrome.html("<title>Pagina de teste</title><p id='x'>ola</p>", seletores());
        assertEquals("Pagina de teste", aba.navegador().titulo());
    }
}
