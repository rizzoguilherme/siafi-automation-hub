package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.telas.ReinfPage.LinhaTotalizador;
import br.tesouraria.siafi.core.telas.ReinfPage.Parte;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_reinf.py. */
class ReinfPageTest {
    private static final Seletores SEL = Seletores.padrao();
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar();
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) {
            chrome.close();
        }
    }

    private static Page html(String html) {
        return chrome.html(html, new Properties()).pagina();
    }

    private static Page fixture(String arquivo) {
        return chrome.fixture(arquivo).pagina();
    }

    private static ReinfPage tela(Page p) {
        return new ReinfPage(p, SEL);
    }

    private static String msg(ParadaNoSiafiException e) {
        return e.getMessage();
    }

    private static final Duration TRES = Duration.ofSeconds(3);

    @Test
    void lerTotalizadorDoHtmlReal() {
        Page p = fixture("incluir_novo_pagamento_efd_tabela.html");
        ReinfPage.Totalizador t = tela(p).lerTotalizador();
        assertEquals("09/2026", t.periodo());
        assertEquals("61111111000122", t.cnpjBeneficiario());
        assertEquals(List.of(new LinhaTotalizador("17001", "614706", 111, 2)), t.linhas());
    }

    @Test
    void lerInconsistenciasDoHtmlReal() {
        assertEquals(3, tela(fixture("INCLUIR_INFORMACOES_EFD.html")).lerInconsistencias());
        assertEquals(1, tela(fixture("DETALHAMENTO_DOS_PAGAMENTOS_EFD.html")).lerInconsistencias());
    }

    @Test
    void lerInconsistenciasSemContadorPara() {
        Page p = html("<body>nada</body>");
        assertThrows(ParadaNoSiafiException.class, () -> tela(p).lerInconsistencias());
    }

    @Test
    void totalizadorComValorEstranhoPara() {
        Page p = html("<app-evento4020-totalizador><fieldset><div class=\"data\"><span>09/2026</span></div><div class=\"data\"><span>x</span></div>"
                + "<div class=\"data\"><span>61.111.111/0001-22</span></div></fieldset>"
                + "<table class=\"dataGrid\"><tr><th>a</th></tr><tr><td>17001</td><td>1</td><td>abc</td><td>R$ 1,00</td><td>-</td><td>-</td></tr></table>"
                + "</app-evento4020-totalizador>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).lerTotalizador());
        assertTrue(msg(e).contains("formato inesperado"), msg(e));
    }

    @Test
    void esperarTotalizadorParaComMensagemDeErro() {
        Page p = html("<app-reinf-mensagens-alerta><div class=\"message error\">MS0001 - Erro qualquer</div></app-reinf-mensagens-alerta>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).esperarTotalizador(TRES, null));
        assertTrue(msg(e).contains("Erro qualquer"), msg(e));
    }

    @Test
    void esperarTotalizadorIgnoraMensagemDeSucesso() {
        Page p = html("<app-reinf-mensagens-alerta><div class=\"message success\">ok</div></app-reinf-mensagens-alerta>"
                + "<app-evento4020-totalizador></app-evento4020-totalizador>");
        tela(p).esperarTotalizador(TRES, Duration.ofMillis(300), null);
    }

    @Test
    void esperarTotalizadorEstouraOTempo() {
        Page p = html("<body></body>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).esperarTotalizador(Duration.ofSeconds(1), null));
        assertTrue(msg(e).contains("a tempo"), msg(e));
    }

    // formulário simulado: modais com Salvar e Salvar rascunho, para provar qual botão é clicado
    private static final String FORM = "<button id=\"b1\" onclick=\"window.clicouRascunho=true\">Salvar rascunho</button>"
            + "<button id=\"b2\" onclick=\"window.clicouEnviar=true\">Concluir e enviar</button>"
            + "<input id=\"periodo_apuracao\"><select id=\"tipo_inscricao_estabelecimento\"><option value=\"\">S</option><option value=\"1\">1 - CNPJ</option></select>"
            + "<input id=\"num_inscricao_estab\"><input id=\"cnpj_beneficiario\">"
            + "<button onclick=\"document.getElementById('nat').style.display='block'\">Continuar</button>"
            + "<button id=\"BotaoInclusaoDiv_idePgto\" onclick=\"document.getElementById('modalN').style.display='block'\">novo</button>"
            + "<div id=\"modalN\" style=\"display:none\"><select id=\"grupo_rendimento\"><option value=\"\">S</option><option value=\"17\">17</option></select>"
            + " <select id=\"natureza_do_rendimento\"><option value=\"\">S</option><option value=\"17002\">17002</option></select>"
            + " <button onclick=\"window.salvouNatureza=document.getElementById('natureza_do_rendimento').value;this.parentNode.style.display='none'\">Salvar</button><button>Cancelar</button></div>"
            + "<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia elétrica</div></summary><div>"
            + "<button id=\"BotaoInclusaoDiv_infoPgto_0\" onclick=\"document.getElementById('modalP').style.display='block'\">novo</button></div></details></app-reinf-collapse>"
            + "<div id=\"modalP\" style=\"display:none\"><input id=\"data_do_fato_gerador\"><input id=\"valor_bruto\"><input id=\"vlr_base_agregada\"><input id=\"valor_agregado\">"
            + " <input id=\"valor_base_ir\"><input id=\"valor_ir\"><input id=\"vlr_base_csll\"><input id=\"vlr_csll\"><input id=\"vlr_base_cofins\"><input id=\"vlr_cofins\"><input id=\"vlr_base_pp\"><input id=\"vlr_pp\">"
            + " <textarea id=\"observacoes\"></textarea>"
            + " <button onclick=\"window.pag=Object.fromEntries([...this.parentNode.querySelectorAll('input,textarea')].filter(e=>e.value).map(e=>[e.id,e.value]));this.parentNode.style.display='none'\">Salvar</button></div>";

    @Test
    void incluirNaturezaEPagamentoUsamOSalvarDoModal() {
        Page p = html(FORM);
        tela(p).incluirNatureza("17", "17002");
        tela(p).incluirPagamento("17002", "26/08/2026", List.of(new Parte("AGREGADA", 175000, 8853)), "DESCRICAO // 2026NE000001");
        assertEquals("17002", p.evaluate("window.salvouNatureza"));
        assertEquals(Map.of("data_do_fato_gerador", "26/08/2026", "valor_bruto", "1750,00", "vlr_base_agregada", "1750,00",
                "valor_agregado", "88,53", "observacoes", "DESCRICAO // 2026NE000001"), p.evaluate("window.pag"));
        assertNull(p.evaluate("window.clicouRascunho"));
        assertNull(p.evaluate("window.clicouEnviar"));
    }

    @Test
    void preencherIdentificacao() {
        Page p = html(FORM);
        tela(p).preencherIdentificacao("09/2026", "11222333000181", "61111111000122", TRES);
        assertEquals("09/2026", p.locator("#periodo_apuracao").inputValue());
        assertEquals("1", p.locator("#tipo_inscricao_estabelecimento").inputValue());
    }

    @Test
    void campoQueAMascaraAlterouPara() {
        Page p = html("<input id=\"x\" oninput=\"this.value=this.value.slice(0,3)\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> CamposDePagina.preencher(p, "#x", "123456", "teste", "EFD-Reinf", true));
        assertTrue(msg(e).contains("valor esperado"), msg(e));
        assertTrue(msg(e).contains("formato esperado: 999999; ficou: 999"), msg(e));
        assertFalse(msg(e).contains("123"), msg(e));
    }

    @Test
    void opcaoInexistenteParaEListaAsOpcoes() {
        Page p = html(FORM);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).incluirNatureza("17", "17999"));
        assertTrue(msg(e).contains("não existe"), msg(e));
    }

    @Test
    void modalQueNaoFechaPara() {
        Page p = html(FORM.replace("this.parentNode.style.display='none'", "0"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).incluirNatureza("17", "17002"));
        assertTrue(msg(e).contains("não aceitou"), msg(e));
    }

    @Test
    void pagamentoComImpostosSeparadosPreencheCadaParEOBrutoEABaseUmaVez() {
        Page p = html(FORM);
        tela(p).incluirNatureza("17", "17002");
        tela(p).incluirPagamento("17002", "26/08/2026", List.of(new Parte("CSLL", 100000, 100),
                new Parte("PIS", 100000, 65), new Parte("COFINS", 100000, 300)), "CSLL / PIS / COFINS");
        @SuppressWarnings("unchecked")
        Map<String, String> pag = (Map<String, String>) p.evaluate("window.pag");
        assertEquals("1000,00", pag.get("valor_bruto")); // a base se repete: não é somada
        assertEquals("1000,00", pag.get("vlr_base_csll"));
        assertEquals("1,00", pag.get("vlr_csll"));
        assertEquals("1000,00", pag.get("vlr_base_cofins"));
        assertEquals("3,00", pag.get("vlr_cofins"));
        assertEquals("1000,00", pag.get("vlr_base_pp"));
        assertEquals("0,65", pag.get("vlr_pp"));
        assertFalse(pag.containsKey("vlr_base_agregada") || pag.containsKey("valor_base_ir")); // não usa agregada nem IR
    }

    @Test
    void basesDiferentesNoMesmoDetalhamentoParam() {
        Page p = html(FORM);
        tela(p).incluirNatureza("17", "17002");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).incluirPagamento("17002", "26/08/2026",
                List.of(new Parte("CSLL", 1, 1), new Parte("PIS", 2, 1)), "x"));
        assertTrue(msg(e).contains("bases"), msg(e));
    }

    @Test
    void impostoDesconhecidoPara() {
        Page p = html(FORM);
        tela(p).incluirNatureza("17", "17002");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).incluirPagamento("17002", "26/08/2026", List.of(new Parte("XYZ", 1, 1)), "x"));
        assertTrue(msg(e).contains("desconhecido"), msg(e));
    }

    @Test
    void campoDesabilitadoParaEDizOEstado() {
        Page p = html("<input id=\"x\" disabled>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> CamposDePagina.preencher(p, "#x", "123", "preencher o estabelecimento", "EFD-Reinf", true));
        assertTrue(msg(e).contains("habilitado: false"), msg(e));
    }

    @Test
    void opcaoQueDemoraACarregarEAceitaEAInexistenteListaAsOpcoes() {
        Page p = html("<select id=\"s\"><option value=\"\">Selecione</option></select>"
                + "<script>setTimeout(() => document.getElementById(\"s\").insertAdjacentHTML(\"beforeend\","
                + "\"<option value=1>1 - CNPJ</option>\"), 1200)</script>");
        CamposDePagina.escolher(p, "#s", "1", "escolher", "EFD-Reinf");
        assertEquals("1", p.locator("#s").inputValue());
        Page q = html("<select id=\"s\"><option value=\"\">Selecione</option><option value=\"2\">2 - CPF</option></select>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CamposDePagina.escolher(q, "#s", "1", "escolher", "EFD-Reinf"));
        assertTrue(msg(e).contains("opções: (vazio)=Selecione, 2=2 - CPF"), msg(e));
    }

    private static String tipo(String select) {
        return select + "<input id=\"periodo_apuracao\"><input id=\"num_inscricao_estab\"><input id=\"cnpj_beneficiario\">"
                + "<button onclick=\"document.body.insertAdjacentHTML('beforeend','<button id=BotaoInclusaoDiv_idePgto>n</button>')\">Continuar</button>";
    }

    @Test
    void tipoJaVemComoCnpjNaoEAlteradoEOCnpjDoEstabelecimentoEDigitado() {
        Page p = html(tipo("<select id=\"tipo_inscricao_estabelecimento\" onchange=\"window.mudou=true\">"
                + "<option value=\"\">Selecione</option><option value=\"1\" selected>1 - CNPJ</option></select>"));
        tela(p).preencherIdentificacao("09/2026", "11222333000181", "61111111000122", TRES);
        assertNull(p.evaluate("window.mudou"));
        assertEquals("11222333000181", p.locator("#num_inscricao_estab").inputValue());
        assertEquals("61111111000122", p.locator("#cnpj_beneficiario").inputValue());
    }

    @Test
    void selectDoTipoSemNenhumaOpcaoSegueSemEscolher() {
        Page p = html(tipo("<select id=\"tipo_inscricao_estabelecimento\"></select>"));
        tela(p).preencherIdentificacao("09/2026", "11222333000181", "61111111000122", TRES);
        assertEquals("11222333000181", p.locator("#num_inscricao_estab").inputValue());
    }

    @Test
    void tipoDiferenteDeCnpjETrocadoPara1() {
        Page p = html(tipo("<select id=\"tipo_inscricao_estabelecimento\"><option value=\"2\" selected>2 - CPF</option>"
                + "<option value=\"1\">1 - CNPJ</option></select>"));
        tela(p).preencherIdentificacao("09/2026", "11222333000181", "61111111000122", TRES);
        assertEquals("1", p.locator("#tipo_inscricao_estabelecimento").inputValue());
    }

    @Test
    void camposAchadosPeloFormcontrolnameQuandoOIdMuda() {
        Page p = html("<input formcontrolname=\"mesAnoEvento\"><input formcontrolname=\"nrInscEstab\"><input formcontrolname=\"cnpjBenef\">"
                + "<button onclick=\"document.body.insertAdjacentHTML('beforeend','<button id=BotaoInclusaoDiv_idePgto>n</button>')\">Continuar</button>");
        tela(p).preencherIdentificacao("09/2026", "11222333000181", "61111111000122", TRES);
        assertEquals("11222333000181", p.locator("[formcontrolname=\"nrInscEstab\"]").inputValue());
    }

    private static String quadroPagamento(String textarea) {
        return "<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia</div></summary><div>"
                + "<button id=\"BotaoInclusaoDiv_infoPgto_0\" onclick=\"document.getElementById('modalP').style.display='block'\">novo</button>"
                + "</div></details></app-reinf-collapse>"
                + "<div id=\"natureza\"><textarea formcontrolname=\"observ\" id=\"obs_natureza\"></textarea></div>"
                + "<div id=\"modalP\" style=\"display:none\"><input id=\"data_do_fato_gerador\"><input id=\"valor_bruto\"><input id=\"vlr_base_agregada\">"
                + "<input id=\"valor_agregado\">" + textarea
                + "<button onclick=\"window.obs=this.parentNode.querySelector('textarea').value;this.parentNode.style.display='none'\">Salvar</button></div>";
    }

    @Test
    void observacaoAchadaPeloDataTestid() {
        Page p = html(quadroPagamento("<textarea data-testid=\"observacoes\" formcontrolname=\"observ\"></textarea>"));
        tela(p).incluirPagamento("17002", "26/08/2026", List.of(new Parte("AGREGADA", 100, 1)), "OBS DO PAGAMENTO");
        assertEquals("OBS DO PAGAMENTO", p.evaluate("window.obs"));
    }

    @Test
    void observacaoSemIdNemTestidUsaOTextareaDoMesmoQuadroENaoODaNatureza() {
        Page p = html(quadroPagamento("<textarea formcontrolname=\"observ\"></textarea>"));
        tela(p).incluirPagamento("17002", "26/08/2026", List.of(new Parte("AGREGADA", 100, 1)), "OBS DO PAGAMENTO");
        assertEquals("OBS DO PAGAMENTO", p.evaluate("window.obs"));
        assertEquals("", p.locator("#obs_natureza").inputValue()); // a observação da natureza não foi tocada
    }

    @Test
    void abrirInclusaoJaNoFormularioNaoNavegaDeNovo() {
        Page p = html("<input id=\"periodo_apuracao\">");
        tela(p).abrirInclusaoR4020(Duration.ofMillis(1500)); // sem menu nenhum: não precisa clicar em nada
    }

    // ---- retomada na aba do EFD-Reinf já aberta: contribuinte do formulário e inclusão sempre pelo menu ----

    private static final String CNPJ_FICTICIO = "11222333000181";

    @Test
    void contribuinteDoFormularioRealEhLidoNaLegendaDaIdentificacao() {
        // formulário em branco (identificação) e formulário já com a natureza: os dois mostram "Contribuinte : <CNPJ>"
        tela(fixture("INCLUIR_INFORMACOES_EFD.html")).conferirContribuinteNoFormulario(CNPJ_FICTICIO);
        tela(fixture("APOS_INCLUIR_EFD.html")).conferirContribuinteNoFormulario(CNPJ_FICTICIO);
    }

    @Test
    void contribuinteDeOutroCnpjNoFormularioPara() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(fixture("INCLUIR_INFORMACOES_EFD.html")).conferirContribuinteNoFormulario("99888777000166"));
        assertTrue(msg(e).contains("outro contribuinte"), msg(e));
        assertFalse(msg(e).contains("11.222.333") || msg(e).contains(CNPJ_FICTICIO), "sem CNPJ na mensagem: " + msg(e));
    }

    @Test
    void formularioSemContribuinteLegivelPara() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(html("<input id=\"periodo_apuracao\">")).conferirContribuinteNoFormulario(CNPJ_FICTICIO));
        assertTrue(msg(e).contains("Não achei o contribuinte"), msg(e));
        // a página inicial (boas-vindas) não tem a legenda do formulário: lá quem confere é conferirBoasVindas
        assertThrows(ParadaNoSiafiException.class,
                () -> tela(fixture("TELA_INICIAL_EFD.html")).conferirContribuinteNoFormulario(CNPJ_FICTICIO));
    }

    @Test
    void duasLegendasComContribuintesDiferentesParam() {
        Page p = html("<fieldset><legend>| Informações de identificação do evento (Contribuinte : 11.222.333/0001-81) |</legend></fieldset>"
                + "<fieldset><legend>| Informações de identificação do evento (Contribuinte : 99.888.777/0001-66) |</legend></fieldset>");
        assertThrows(ParadaNoSiafiException.class, () -> tela(p).conferirContribuinteNoFormulario(CNPJ_FICTICIO));
    }

    /** Menu R-4000 > Incluir pagamento/crédito > R-4020, que troca a tela por um formulário novo (em branco ou não). */
    private static String comMenu(String formularioAtual, String formularioNovo) {
        return "<script>window.novo = `" + formularioNovo + "`;"
                + "function irIncluir() { window.usouMenu = true; document.getElementById('tela').innerHTML ="
                + " '<div data-testid=\"botao_inclusao_4020\" onclick=\"r4020()\">R-4020</div>'; }"
                + "function r4020() { document.getElementById('tela').innerHTML = window.novo; }</script>"
                + "<div data-testid=\"menu_rendimentos_pagos_creditados_serie_r4000\">Rendimentos</div>"
                + "<a data-testid=\"menu_incluir_pagamento_credito\" onclick=\"irIncluir()\">Incluir</a>"
                + "<div id=\"tela\">" + formularioAtual + "</div>";
    }

    @Test
    void abrirInclusaoPeloMenuNavegaMesmoJaNumFormularioMeioPreenchido() {
        Page p = html(comMenu("<input id=\"periodo_apuracao\" value=\"09/2026\"><input id=\"cnpj_beneficiario\" value=\"x\">",
                "<input id=periodo_apuracao><input id=cnpj_beneficiario>"));
        tela(p).abrirInclusaoR4020PeloMenu(TRES);
        assertEquals(true, p.evaluate("window.usouMenu"));
        assertEquals("", p.locator("#periodo_apuracao").inputValue());
        assertEquals("", p.locator("#cnpj_beneficiario").inputValue());
    }

    @Test
    void abrirInclusaoPeloMenuQueNaoChegaEmBrancoPara() {
        Page p = html(comMenu("<span>totalizador</span>",
                "<input id=periodo_apuracao value=09/2026><input id=cnpj_beneficiario>"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirInclusaoR4020PeloMenu(TRES));
        assertTrue(msg(e).contains("em branco"), msg(e));
    }

    @Test
    void abrirInclusaoPeloMenuSemMenuPara() {
        Page p = html("<input id=\"periodo_apuracao\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirInclusaoR4020PeloMenu(TRES));
        assertTrue(msg(e).contains("Rendimentos Pagos/Creditados"), msg(e));
    }

    @Test
    void abrirInclusaoNaEscolhaDoTipoClicaSoNoR4020() {
        Page p = html("<div data-testid=\"botao_inclusao_4020\" onclick=\"document.body.insertAdjacentHTML('beforeend','<input id=periodo_apuracao>')\">R-4020</div>");
        tela(p).abrirInclusaoR4020(TRES);
        assertEquals(1, p.locator("#periodo_apuracao").count());
    }

    @Test
    void cliqueQueNaoCompletaParaRapidoEDizOQueEstaPorCima() {
        Page p = html("<button id='x' style='position:absolute;left:0;top:0;width:100px;height:30px'>b</button>"
                + "<div class='camada' style='position:absolute;left:0;top:0;width:300px;height:300px'></div>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> CamposDePagina.clicar(p, "#x", "abrir o quadro", "EFD-Reinf", 1500));
        assertTrue(msg(e).contains("por cima do centro: div.camada"), msg(e));
    }

    @Test
    void incluirNovoPagamentoEsperaATelaDeInclusaoVoltar() {
        Page p = html("<button onclick=\"setTimeout(() => document.body.insertAdjacentHTML('beforeend','<input id=periodo_apuracao>'), 1200)\">"
                + " Incluir novo pagamento </button>");
        tela(p).incluirNovoPagamento(Duration.ofSeconds(5));
        assertTrue(p.locator("#periodo_apuracao").isVisible());
    }

    @Test
    void incluirNovoPagamentoSemATelaVoltarPara() {
        Page p = html("<button> Incluir novo pagamento </button>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).incluirNovoPagamento(Duration.ofSeconds(1)));
        assertTrue(msg(e).contains("não voltou"), msg(e));
    }

    @Test
    void esperarTotalizadorEsperaAsLinhasDaTabelaQueCarregamDepoisDaArea() {
        Page p = html("<app-evento4020-totalizador><div class=\"data\"><span>09/2026</span></div><div class=\"data\"><span>x</span></div>"
                + "<div class=\"data\"><span>61.111.111/0001-22</span></div><table class=\"dataGrid\"><tr><th>a</th></tr></table>"
                + "</app-evento4020-totalizador>"
                + "<script>setTimeout(() => document.querySelector('table').insertAdjacentHTML('beforeend',"
                + "'<tr><td>17001</td><td>614706</td><td>R$ 1,11</td><td>R$ 0,02</td><td>-</td><td>-</td></tr>'), 1500)</script>");
        tela(p).esperarTotalizador(Duration.ofSeconds(5), null);
        assertEquals(List.of(new LinhaTotalizador("17001", "614706", 111, 2)), tela(p).lerTotalizador().linhas());
    }

    private static final String ERRO_429 = "<app-reinf-mensagens-alerta><div class=\"message warning\">Atenção: MS0020 - Ocorreu uma falha no acesso ao Sistema "
            + "de Procuração Eletrônica. [429] Too Many Requests</div></app-reinf-mensagens-alerta>";

    @Test
    void comCallbackAMensagemDeErroEAvisadaUmaVezEOScriptContinuaEsperandoOReenvio() {
        Page p = html(ERRO_429 + "<script>setTimeout(() => document.body.insertAdjacentHTML('beforeend',"
                + "'<app-evento4020-totalizador></app-evento4020-totalizador>'), 2500)</script>");
        List<String> avisos = new ArrayList<>();
        tela(p).esperarTotalizador(Duration.ofSeconds(8), Duration.ofMillis(200), avisos::add);
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("429"), avisos.toString());
    }

    @Test
    void comCallbackESemReenvioParaPorTempoELembraAUltimaMensagem() {
        Page p = html(ERRO_429);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).esperarTotalizador(Duration.ofSeconds(2), t -> { }));
        assertTrue(msg(e).matches("(?s).*não apareceu a tempo.*429.*"), msg(e));
    }

    private static final String DUAS_NATUREZAS = "<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia elétrica</div></summary><div>"
            + " <button id=\"BotaoInclusaoDiv_infoPgto_0\" onclick=\"window.alvo='17002';document.getElementById('modalP').style.display='block'\">novo</button></div></details></app-reinf-collapse>"
            + "<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17099 - Demais serviços</div></summary><div>"
            + " <button id=\"BotaoInclusaoDiv_infoPgto_1\" onclick=\"window.alvo='17099';document.getElementById('modalP').style.display='block'\">novo</button></div></details></app-reinf-collapse>"
            + "<div id=\"modalP\" style=\"display:none\"><input id=\"data_do_fato_gerador\"><input id=\"valor_bruto\"><input id=\"vlr_base_agregada\"><input id=\"valor_agregado\">"
            + " <textarea id=\"observacoes\"></textarea>"
            + " <button onclick=\"(window.feitos=window.feitos||[]).push(window.alvo);this.parentNode.style.display='none'\">Salvar</button></div>";

    @Test
    void cadaPagamentoVaiParaOBlocoDaSuaNaturezaMesmoComAOrdemDosBotoesInvertida() {
        Page p = html(DUAS_NATUREZAS);
        ReinfPage t = tela(p);
        t.incluirPagamento("17099", "26/08/2026", List.of(new Parte("AGREGADA", 100, 1)), "A");
        t.incluirPagamento("17002", "26/08/2026", List.of(new Parte("AGREGADA", 200, 2)), "B");
        t.incluirPagamento("17099", "26/08/2026", List.of(new Parte("AGREGADA", 300, 3)), "C");
        assertEquals(List.of("17099", "17002", "17099"), p.evaluate("window.feitos"));
    }

    @Test
    void naturezaAusenteNaTelaParaEListaAsQueExistem() {
        Page p = html(DUAS_NATUREZAS);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).incluirPagamento("17028", "26/08/2026", List.of(new Parte("AGREGADA", 1, 1)), "x"));
        assertTrue(msg(e).matches("(?s).*bloco da natureza 17028 e achei 0.*17002 - Energia elétrica; Natureza de rendimento: 17099.*"), msg(e));
    }

    @Test
    void blocoRecolhidoEAbertoAntesDeClicar() {
        Page p = html(DUAS_NATUREZAS.replace("<details open>", "<details>"));
        tela(p).incluirPagamento("17099", "26/08/2026", List.of(new Parte("AGREGADA", 100, 1)), "A");
        assertEquals(List.of("17099"), p.evaluate("window.feitos"));
    }
}
