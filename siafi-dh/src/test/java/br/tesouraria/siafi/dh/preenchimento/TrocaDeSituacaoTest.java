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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;

class TrocaDeSituacaoTest {
    private static final String P = "form_manterDocumentoHabil:";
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

    /** Principal Com Orçamento mínimo que imita Limpar Tela, advertência AT0004 e o campo de situação. */
    private static String pagina(String contrato) {
        return pagina(contrato, true, true);
    }

    private static String pagina(String contrato, boolean abreAdvertencia, boolean abreSituacao) {
        return pagina(contrato, abreAdvertencia ? "document.getElementById('modal').style.display='block';" : null,
                abreSituacao);
    }

    /** Mostra a advertência AT0004 só depois de {@code ms} milissegundos (o SIAFI real pode demorar). */
    private static String paginaComAdvertenciaLenta(int ms) {
        return pagina("NÃO", "setTimeout(function(){document.getElementById('modal').style.display='block'}, " + ms
                + ");", true);
    }

    /** O Limpar Tela mostra a advertência AT0004 e, junto, uma mensagem do SIAFI no bloco de mensagens. */
    private static String paginaComMensagemEAdvertencia() {
        return pagina("NÃO", "var s=document.createElement('span');s.className='rich-messages-label';"
                + "s.textContent='ER0123 situacao nao pode ser limpa';document.getElementById('mensagens').appendChild(s);"
                + "document.getElementById('modal').style.display='block';", true);
    }

    private static String pagina(String contrato, String scriptDoLimpar, boolean abreSituacao) {
        return "<html><body>"
                + "<dl id=\"mensagens\" class=\"rich-messages\"></dl>"
                + "<span id=\"" + P + "codigoSituacao\">DSP001</span>"
                + "<select id=\"" + P + "PCO_sct_temContrato\"><option selected>" + contrato + "</option></select>"
                + "<input id=\"" + P + "botoes_situacao_PCO_btn_limpar_tela\" type=\"button\" value=\"Limpar Tela\""
                + (scriptDoLimpar != null ? " onclick=\"" + scriptDoLimpar + "\"" : "") + ">"
                + "<div id=\"modal\" style=\"display:none\">(AT0004) Deseja realmente limpar a tela?"
                + "<input id=\"" + P + "modal_limpar_tela_pco_confirmar\" type=\"button\" value=\"Confirmar\" "
                + "onclick=\"document.body.dataset.confirmou='1';document.getElementById('modal').style.display='none';"
                + (abreSituacao ? "document.getElementById('area').style.display='block';" : "")
                // Limpar Tela: as contas voltam com a máscara do SIAFI (só os dígitos fixos) e o Liquidado fica vazio.
                + "document.querySelectorAll('.item').forEach(function(e){e.value=e.dataset.mascara||''});"
                + "document.getElementById('" + P + "lista_PCO:0:liquidado_item').value=''\">"
                + "<input id=\"" + P + "modal_limpar_tela_pco_cancelar\" type=\"button\" value=\"Retornar\" "
                + "onclick=\"document.body.dataset.retornou='1'\"></div>"
                + "<div id=\"area\" style=\"display:none\">"
                + "<input id=\"" + P + "campo_situacao_input\" type=\"text\" value=\"\">"
                + "<input id=\"" + P + "botao_ConfirmarSituacao\" type=\"button\" value=\"Confirmar\" "
                + "onclick=\"document.getElementById('" + P + "codigoSituacao').textContent="
                + "document.getElementById('" + P + "campo_situacao_input').value\"></div>"
                + "<input class=\"item\" id=\"" + P + "lista_PCO:0:PCO_item_num_empenho_input\" type=\"text\" value=\"2026NE000097\">"
                + "<input class=\"item\" id=\"" + P + "lista_PCO:0:PCO_item_num_subitem_input\" type=\"text\" value=\"07\">"
                + "<select id=\"" + P + "lista_PCO:0:liquidado_item\"><option value=\"\"></option>"
                + "<option value=\"true\" selected>SIM</option><option value=\"false\">NÃO</option></select>"
                // Imita a máscara das contas do SIAFI: só aceita dígitos e preenche o primeiro "_" livre.
                + "<input class=\"item\" data-mascara=\"1.1.5._.1.__.__\" id=\"" + P + "lista_PCO:0:PCO_item_campoClassificacaoA_input_classificacao_contabil\" type=\"text\" value=\"3.3.2.3.1.99.00\">"
                + "<input class=\"item\" data-mascara=\"2.1.3._._.__.00\" id=\"" + P + "lista_PCO:0:PCO_item_campoClassificacaoB_input_classificacao_contabil\" type=\"text\" value=\"2.1.3.1.1.04.00\">"
                + "<script>document.querySelectorAll('input[data-mascara]').forEach(function(e){"
                + "e.addEventListener('keypress',function(ev){ev.preventDefault();"
                + "if(/^[0-9]$/.test(ev.key)&&e.value.indexOf('_')>=0){e.value=e.value.replace('_',ev.key)}})})</script>"
                + "</body></html>";
    }

    private static PedidoDh pedido() {
        return new PedidoDh(new NumeroNE(2026, 97), "2026NP000555", "11222333000181", "ACME", "DESCRICAO", "07",
                List.of(new NotaFiscal("5070", LocalDate.parse("2026-10-01"), new BigDecimal("100.00"))),
                LocalDate.of(2026, 10, 14), LocalDate.of(2026, 10, 7));
    }

    private Path gravar(String html) throws IOException {
        Path arquivo = tmp.resolve("principal.html");
        Files.writeString(arquivo, html, StandardCharsets.UTF_8);
        return arquivo;
    }

    @Test
    void limpaATelaConfirmaAAdvertenciaTrocaASituacaoEDigitaDeNovoOItemApagado() throws IOException {
        var aba = chrome.abrir(gravar(pagina("NÃO")), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals("DSP101", aba.navegador().texto("incdh.principal.situacao").strip());
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip());
        assertEquals("07", aba.navegador().valor("incdh.principal.subelemento", 0).strip());
        assertEquals("1.1.5.6.1.01.00", aba.navegador().valor("incdh.principal.conta_estoque", 0).strip());
        assertEquals("2.1.3.1.1.04.00", aba.navegador().valor("incdh.principal.conta_a_pagar", 0).strip());
        assertEquals("SIM", aba.navegador().texto("incdh.principal.liquidado", 0).strip());
        // situação, NE, subelemento, Liquidado, conta A e conta a pagar foram corrigidos (a tela apagou o item)
        assertEquals(6,itens.stream().filter(c -> c.nivel() == Conferencia.Nivel.AVISO).count(), itens.toString());
        assertTrue(itens.get(0).campo().contains("Situação"), itens.toString());
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.retornou"));
    }

    /** A mesma tela de teste, mas já com a situação e as contas do tipo CONSUMO (nada diverge). */
    private static String paginaJaCerta() {
        return pagina("NÃO").replace(">DSP001<", ">DSP101<").replace("3.3.2.3.1.99.00", "1.1.5.6.1.01.00");
    }

    private static String valorDe(List<Conferencia> itens, String campo) {
        return itens.stream().filter(c -> c.campo().equals(campo)).map(Conferencia::lido).findFirst().orElse("(sem item)");
    }

    @Test
    void situacaoJaCertaNaoLimpaATelaNemGeraNada() throws IOException {
        var aba = chrome.abrir(gravar(paginaJaCerta()), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals(List.of(), itens, "nada diverge: nenhuma correção e nenhum aviso");
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.confirmou"),
                "o Limpar Tela não pode ser confirmado quando a situação já está certa");
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip(), "o item continua escrito");
    }

    @Test
    void soUmCampoDivergenteComASituacaoCertaCorrigeSoEleSemTrocarASituacao() throws IOException {
        String empenhoErrado = paginaJaCerta().replace("value=\"2026NE000097\"", "value=\"2026NE000001\"");
        var aba = chrome.abrir(gravar(empenhoErrado), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals(1, itens.size(), itens.toString());
        assertEquals("NE (empenho)", itens.get(0).campo());
        assertEquals("corrigido (a origem tinha 2026NE000001)", itens.get(0).lido());
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.confirmou"), "não trocou a situação");
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }

    @Test
    void depoisDaTrocaDeSituacaoOAvisoDizOQueAOrigemTinhaENaoOQueSobrouDoLimparTela() throws IOException {
        var aba = chrome.abrir(gravar(pagina("NÃO")), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals("corrigido (a origem tinha DSP001)", valorDe(itens, "Situação"));
        assertEquals("corrigido (a origem tinha 2026NE000097; a troca de situação deixou o campo vazio)",
                valorDe(itens, "NE (empenho)"));
        assertEquals("corrigido (a origem tinha 07; a troca de situação deixou o campo vazio)",
                valorDe(itens, "Subelemento"));
        assertEquals("corrigido (a origem tinha SIM; a troca de situação deixou o campo vazio)",
                valorDe(itens, "Liquidado?"));
        assertEquals("corrigido (a origem tinha 3.3.2.3.1.99.00; a troca de situação deixou o campo como 1.1.5._.1.__.__)",
                valorDe(itens, TipoDespesa.CONSUMO.rotuloContaA()));
        assertTrue(valorDe(itens, "Contas a Pagar").contains("a origem tinha 2.1.3.1.1.04.00; a troca de situação"),
                valorDe(itens, "Contas a Pagar"));
        assertTrue(itens.stream().noneMatch(c -> c.lido().contains("a origem tinha )")), "nenhuma frase termina vazia");
    }

    @Test
    void campoQueAOrigemNaoTinhaEscritoEhSinalizadoEmVezDeFicarEmBranco() throws IOException {
        String semSubelemento = paginaJaCerta().replace("num_subitem_input\" type=\"text\" value=\"07\"",
                "num_subitem_input\" type=\"text\" value=\"\"");
        var aba = chrome.abrir(gravar(semSubelemento), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals("corrigido (a origem não tinha nada escrito neste campo)", valorDe(itens, "Subelemento"),
                itens.toString());
        assertEquals("07", aba.navegador().valor("incdh.principal.subelemento", 0).strip());
    }

    @Test
    void trocaForcadaLimpaEDigitaDeNovoMesmoComATelaJaCerta() throws IOException {
        String certa = pagina("NÃO").replace(">DSP001<", ">DSP101<").replace("3.3.2.3.1.99.00", "1.1.5.6.1.01.00");
        var aba = chrome.abrir(gravar(certa), null, Duration.ofSeconds(2));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .comTrocaForcada().verificarECorrigirPrincipal();
        assertEquals("1", aba.pagina().evaluate("document.body.dataset.confirmou"));
        assertEquals("DSP101", aba.navegador().texto("incdh.principal.situacao").strip());
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip());
        assertEquals("1.1.5.6.1.01.00", aba.navegador().valor("incdh.principal.conta_estoque", 0).strip());
        assertTrue(itens.get(0).campo().contains("Situação"), itens.toString());
    }

    @Test
    void seALimparTelaNaoAbreAAdvertenciaParaSemAlterarOItem() throws IOException {
        var aba = chrome.abrir(gravar(pagina("NÃO", false, true)), null, Duration.ofSeconds(2));
        var e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                        .verificarECorrigirPrincipal());
        assertTrue(e.getMessage().contains("advertência de limpar a tela não apareceu"), e.getMessage());
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }

    @Test
    void seOCampoDeSituacaoNaoFicaVisivelDepoisDeConfirmarParaSemSeguir() throws IOException {
        var aba = chrome.abrir(gravar(pagina("NÃO", true, false)), null, Duration.ofSeconds(2));
        var e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                        .verificarECorrigirPrincipal());
        assertTrue(e.getMessage().contains("campo de situação não abriu"), e.getMessage());
    }

    @Test
    void mensagemDoSiafiJuntoComAAdvertenciaParaComOTextoSemConfirmarAAdvertencia() throws IOException {
        var aba = chrome.abrir(gravar(paginaComMensagemEAdvertencia()), null, Duration.ofSeconds(2));
        var e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                        .verificarECorrigirPrincipal());
        assertTrue(String.valueOf(e.respostaSiafi()).contains("ER0123"), e.getMessage() + " / " + e.respostaSiafi());
        // O Confirmar da AT0004 nunca foi clicado e o item segue como estava.
        assertEquals(null, aba.pagina().evaluate("document.body.dataset.confirmou"));
        assertEquals("2026NE000097", aba.navegador().valor("incdh.principal.ne", 0).strip());
    }

    @Test
    void advertenciaQueDemoraMaisQueUmSegundoEMeioEsperadaAteOLimite() throws IOException {
        var aba = chrome.abrir(gravar(paginaComAdvertenciaLenta(2000)), null, Duration.ofSeconds(4));
        var itens = new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                .verificarECorrigirPrincipal();
        assertEquals("DSP101", aba.navegador().texto("incdh.principal.situacao").strip());
        assertEquals("1", aba.pagina().evaluate("document.body.dataset.confirmou"));
        assertTrue(itens.get(0).campo().contains("Situação"), itens.toString());
    }

    @Test
    void seOTemContratoMudarDepoisDeLimparATelaParaSemSeguir() throws IOException {
        var aba = chrome.abrir(gravar(pagina("SIM")), null, Duration.ofSeconds(2));
        var e = assertThrows(ParadaNoSiafiException.class,
                () -> new PreenchimentoDhService(aba.navegador(), pedido(), TipoDespesa.CONSUMO, true)
                        .verificarECorrigirPrincipal());
        assertTrue(e.getMessage().contains("Tem Contrato"), e.getMessage());
    }
}
