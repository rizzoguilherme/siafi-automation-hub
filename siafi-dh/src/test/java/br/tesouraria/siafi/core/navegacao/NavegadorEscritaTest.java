package br.tesouraria.siafi.core.navegacao;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.Texto;

class NavegadorEscritaTest {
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
        p.setProperty("t.incluir", "#b");
        p.setProperty("t.campo", "#campo");
        p.setProperty("t.fora", "#fora");
        return p;
    }

    private static final Permissions PERMISSOES = new Permissions(
            Set.of("menu.botao_ir"), Set.of(), Set.of(), Set.of(), Map.of("t.incluir", "INCLUIR"), Set.of("t.campo"), Set.of());

    private NavegadorDeTeste.Aba aba(String html) {
        return chrome.html(html, seletores(), PERMISSOES);
    }

    private static int cliques(NavegadorDeTeste.Aba aba) {
        return ((Number) aba.pagina().evaluate("window.cliques")).intValue();
    }

    @Test
    void recusaRotuloProibidoEmAltTitleEAriaLabel() {
        for (String controle : new String[]{
                "<input id='b' type='image' alt='Registrar' onclick='window.cliques++'>",
                "<button id='b' title='Salvar Rascunho' onclick='window.cliques++'></button>",
                "<button id='b' aria-label='Verificar Consistência' onclick='window.cliques++'></button>"}) {
            for (String chave : new String[]{"menu.botao_ir", "t.incluir"}) {
                var aba = aba("<script>window.cliques = 0;</script>" + controle);
                ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar(chave), controle);
                assertTrue(e.getMessage().contains("controle proibido"), e.getMessage());
                assertEquals(0, cliques(aba), controle);
            }
        }
    }

    @Test
    void incluirNaoClicaEmExcluir() {
        var excluir = aba("<script>window.cliques = 0;</script><button id='b' onclick='window.cliques++'>Excluir</button>");
        assertThrows(ParadaNoSiafiException.class, () -> excluir.navegador().clicar("t.incluir"));
        assertEquals(0, cliques(excluir));

        var incluir = aba("<script>window.cliques = 0;</script><button id='b' onclick='window.cliques++'>Incluir</button>");
        incluir.navegador().clicar("t.incluir");
        assertEquals(1, cliques(incluir));
    }

    @Test
    void chaveDeEscritaComRotuloDiferenteDoEsperadoNaoClica() {
        var aba = aba("<script>window.cliques = 0;</script><button id='b' onclick='window.cliques++'>Outra coisa</button>");
        assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("t.incluir"));
        assertEquals(0, cliques(aba));
    }

    @Test
    void chaveForaDasListasEContinuaRecusada() {
        var aba = aba("<input id='fora'><button id='b'>Incluir</button>");
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().digitar("t.fora", "1"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().clicar("t.fora"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().selecionar("t.fora", "1"));
        assertThrows(IllegalArgumentException.class, () -> aba.navegador().digitarConferindo("t.fora", "1"));
    }

    @Test
    void digitarConferindoParaQuandoOCampoNaoGuardaOValor() {
        var aba = aba("<input id='campo' oninput=\"this.value = this.value.replace(/[A-Za-z]/g, '')\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().digitarConferindo("t.campo", "12AB"));
        assertTrue(e.getMessage().contains("12AB") && e.getMessage().contains("12"), e.getMessage());

        var ok = aba("<input id='campo'>");
        assertDoesNotThrow(() -> ok.navegador().digitarConferindo("t.campo", "12AB"));
        assertEquals("12AB", ok.navegador().valor("t.campo"));
    }

    @Test
    void limiteDeCaracteresLeMaxlength() {
        var com = aba("<input id='campo' maxlength='20'>");
        assertEquals(OptionalInt.of(20), com.navegador().limiteDeCaracteres("t.campo"));
        var sem = aba("<input id='campo'>");
        assertEquals(OptionalInt.empty(), sem.navegador().limiteDeCaracteres("t.campo"));
    }

    @Test
    void conferirAbaUnicaParaComDuasAbas() throws Exception {
        Path arquivo = Files.createTempFile("aba", ".html");
        Files.writeString(arquivo, "<p>x</p>");
        String url = arquivo.toUri().toString();
        var aba = aba("<p>x</p>");
        aba.pagina().navigate(url);
        assertDoesNotThrow(() -> aba.navegador().conferirAbaUnica());
        var outra = aba.pagina().context().newPage();
        outra.navigate("about:blank");
        assertDoesNotThrow(() -> aba.navegador().conferirAbaUnica());
        outra.navigate(url);
        assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().conferirAbaUnica());
    }

    @Test
    void dialogoAbertoPelaAcaoSobreviveAoFimDoCliqueELimpaNoInicioDaProximaNaMesmaAba() {
        var aba = aba("<p id='x'>1</p><button id='b' onclick=\"alert('aviso novo')\">Incluir</button>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("t.incluir"));
        assertEquals("aviso novo", e.respostaSiafi());
        // Ao fim do clique o aviso continua à mostra (a versão antiga limpava no fim).
        assertEquals("aviso novo", aba.dialogos().pendente().orElseThrow());

        // A próxima leitura, na MESMA aba, limpa o aviso no início: o diálogo já registrado não volta.
        ParadaNoSiafiException leitura = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().texto("condh.detalhe.numero"));
        assertTrue(leitura.getMessage().contains("Tela inesperada"), leitura.getMessage());
        assertTrue(aba.dialogos().pendente().isEmpty());

        // As esperas não limpam no início: com um aviso pendente param com o texto dele.
        aba.dialogos().registrar("outro aviso");
        ParadaNoSiafiException a = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarCarregamento());
        assertEquals("outro aviso", a.respostaSiafi());
        ParadaNoSiafiException b = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().aguardarUmDe("condh.detalhe.numero"));
        assertEquals("outro aviso", b.respostaSiafi());
        assertEquals("outro aviso", aba.dialogos().pendente().orElseThrow());
    }

    @Test
    void digitarConferindoNaoPerdeODialogoAbertoPelaPropriaDigitacao() {
        var aba = aba("<input id='campo' oninput=\"alert('valor suspeito')\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().digitarConferindo("t.campo", "12"));
        assertEquals("valor suspeito", e.respostaSiafi());
    }

    @Test
    void escritaComSegundaAbaAbertaParaSemTocarNoCampoELeituraContinua() throws Exception {
        Path principalHtml = Files.createTempFile("principal", ".html");
        Files.writeString(principalHtml, "<script>window.cliques = 0;</script><p id='x'>1</p>"
                + "<input id='campo' value='antes'><button id='b' onclick='window.cliques++'>Incluir</button>");
        Path outraHtml = Files.createTempFile("outra", ".html");
        Files.writeString(outraHtml, "<p>outra</p>");
        var aba = aba("<p>x</p>");
        aba.pagina().navigate(principalHtml.toUri().toString());
        aba.pagina().context().newPage().navigate(outraHtml.toUri().toString());

        assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().digitar("t.campo", "depois"));
        assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().digitarConferindo("t.campo", "depois"));
        assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("t.incluir"));
        assertEquals("antes", aba.pagina().inputValue("#campo"));
        assertEquals(0, cliques(aba));
        // Leitura continua funcionando.
        assertEquals("1", aba.navegador().texto("condh.detalhe.numero"));
    }

    @Test
    void limiteDeCaracteresLeOnkeyupDoTextareaQuandoNaoHaMaxlength() {
        var onkeyup = aba("<textarea id='campo' onkeyup=\"textAreaMaxLength(this, 468)\"></textarea>");
        assertEquals(OptionalInt.of(468), onkeyup.navegador().limiteDeCaracteres("t.campo"));
        var semEspaco = aba("<textarea id='campo' onkeyup=\"textAreaMaxLength(this,30)\"></textarea>");
        assertEquals(OptionalInt.of(30), semEspaco.navegador().limiteDeCaracteres("t.campo"));
        var ambos = aba("<textarea id='campo' maxlength='50' onkeyup=\"textAreaMaxLength(this, 468)\"></textarea>");
        assertEquals(OptionalInt.of(50), ambos.navegador().limiteDeCaracteres("t.campo"));
        var outro = aba("<textarea id='campo' onkeyup=\"outraCoisa(this, 468)\"></textarea>");
        assertEquals(OptionalInt.empty(), outro.navegador().limiteDeCaracteres("t.campo"));
        var zero = aba("<textarea id='campo' onkeyup=\"textAreaMaxLength(this, 0)\"></textarea>");
        assertEquals(OptionalInt.empty(), zero.navegador().limiteDeCaracteres("t.campo"));
    }

    @Test
    void descartarEProibidoMesmoComOutroTextoNoRotulo() {
        var aba = aba("<script>window.cliques = 0;</script>"
                + "<button id='b' onclick='window.cliques++'>Incluir e Descartar</button>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> aba.navegador().clicar("t.incluir"));
        assertTrue(e.getMessage().contains("controle proibido"), e.getMessage());
        assertEquals(0, cliques(aba));
        assertTrue(Navegador.ROTULOS_PROIBIDOS.contains("DESCARTAR"));
    }

    /** Só o Confirmar do aviso da troca de tipo de OB (TIPO_OB_CONFIRMAR) pode ter btnConfirmarTrocaTipoOB. */
    static final String TIPO_OB_CONFIRMAR = "incdh.predoc.tipo_ob_confirmar";

    @Test
    void noPreDocSoOConfirmarDoProprioPreDocEClicavel() {
        Seletores seletores = Seletores.padrao();
        for (String chave : DhPermissions.padrao().cliquesEscrita().keySet()) {
            String seletor = seletores.get(chave, 0);
            assertFalse(seletor.contains("btnExcluirPredocConfirmar"), chave);
            if (!chave.equals(TIPO_OB_CONFIRMAR)) {
                assertFalse(seletor.contains("btnConfirmarTrocaTipoOB"), chave);
            }
        }
        assertTrue(seletores.get(TIPO_OB_CONFIRMAR, 0).contains("btnConfirmarTrocaTipoOB"));
        assertEquals("[id='form_manterDocumentoHabil:btnConfirmarPredoc']", seletores.get("incdh.predoc.botao_confirmar"));
        assertTrue(DhPermissions.padrao().cliquesEscrita().containsKey("incdh.predoc.botao_confirmar"));
        // Os campos bancários do Pré-Doc são só de leitura: nenhuma chave deles é de escrita.
        for (String chave : seletores.chaves()) {
            if (chave.startsWith("incdh.predoc.") && (chave.contains("banco") || chave.contains("agencia")
                    || chave.contains("conta"))) {
                assertFalse(DhPermissions.padrao().camposEscrita().contains(chave), chave);
                assertFalse(DhPermissions.padrao().cliquesEscrita().containsKey(chave), chave);
                assertFalse(DhPermissions.padrao().listasEscrita().contains(chave), chave);
            }
        }
    }

    @Test
    void nenhumaEntradaDeEscritaApontaParaControleProibidoOuForaDoFluxo() {
        Seletores seletores = Seletores.padrao();
        List<String> idsForaDoFluxo = List.of("btnCancelar", "_cancelar", "btnManterTramite", "tableDocsRelac_",
                "btnExcluir", "btnConfirmarTrocaTipoOB", "btnConfirmarTipoDoc'", "Rascunho", "btnRegistrar",
                "btnVerificar", "btnAlterar", "btnLimpar", "Selecionados", "botoes_situacao_PCO_btn_incluir_outra");
        List<String> chaves = new ArrayList<>(DhPermissions.padrao().cliquesEscrita().keySet());
        chaves.addAll(DhPermissions.padrao().camposEscrita());
        chaves.addAll(DhPermissions.padrao().listasEscrita());
        assertFalse(chaves.isEmpty());
        for (String chave : chaves) {
            String seletor = seletores.get(chave, 0);
            for (String id : idsForaDoFluxo) {
                if (id.equals("btnConfirmarTrocaTipoOB") && chave.equals(TIPO_OB_CONFIRMAR)) {
                    continue; // o Confirmar do aviso da troca de tipo de OB é o único permitido
                }
                assertFalse(seletor.contains(id), chave + " aponta para " + id);
            }
        }
        DhPermissions.padrao().cliquesEscrita().forEach((chave, esperado) -> {
            assertEquals(Texto.normalizar(esperado), esperado, chave + ": o trecho esperado deve estar normalizado");
            for (String proibido : Navegador.ROTULOS_PROIBIDOS) {
                assertFalse(esperado.contains(proibido), chave + ": " + esperado);
            }
            for (String fora : List.of("SELECIONADOS", "OUTRA SITUACAO", "LIMPAR", "TRAMITE", "DOCS GERADOS", "RASCUNHOS")) {
                // Única exceção: o Limpar Tela da troca de situação (Task 7), com o rótulo exato.
                boolean limparTelaDaTroca = fora.equals("LIMPAR") && chave.equals("incdh.principal.situacao_limpar")
                        && esperado.equals("LIMPAR TELA");
                assertTrue(limparTelaDaTroca || !esperado.contains(fora), chave + ": " + esperado);
            }
        });
    }
}
