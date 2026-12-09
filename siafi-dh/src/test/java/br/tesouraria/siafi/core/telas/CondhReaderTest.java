package br.tesouraria.siafi.core.telas;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.dh.regras.OrigemRule;

class CondhReaderTest {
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


    @TempDir
    Path tmp;

    /** Lista de 3 páginas com 1 NP cada (NP 100, 200, 300); o botão troca a página como o A4J do SIAFI. */
    private static String listaPaginada() {
        return "<html><body>"
                + "<table class=\"rich-dtascroller-table\"><tbody><tr><td id=\"txt\">página 1 de 3</td></tr></tbody></table>"
                + "<input id=\"formConsultarDH:inputPagina1_input\" type=\"text\">"
                + "<input id=\"formConsultarDH:btnPagina1\" type=\"button\" "
                + "onclick=\"var p=parseInt(document.getElementById('formConsultarDH:inputPagina1_input').value);"
                + "document.getElementById('txt').textContent='página '+p+' de 3';mostrar(p)\">"
                + "<table><tbody id=\"formConsultarDH:elementList:tb\"></tbody></table>"
                + "<script>function mostrar(p){var n=p*100;var campos=['tb_ug_emitente','tb_doc_habil','tb_cod_credor_devedor',"
                + "'tb_doc_origem','tb_estado','tb_vlr_liquido','tb_vlr_deducoes','tb_vlr_encargos'];"
                + "var v=['999001','2026NP000'+n,'11222333000181','NF-1','Realizado','1,00','0,00','0,00'];"
                + "var h='<tr>';for(var i=0;i<8;i++){h+='<td><span id=\"formConsultarDH:elementList:'+((p-1)*20)+':'+campos[i]+'\">'+v[i]+'</span></td>'}"
                + "document.getElementById('formConsultarDH:elementList:tb').innerHTML=h+'</tr>'}mostrar(1)</script>"
                + "</body></html>";
    }

    private java.nio.file.Path gravarLista() throws IOException {
        Path arquivo = tmp.resolve("lista.html");
        Files.writeString(arquivo, listaPaginada(), StandardCharsets.UTF_8);
        return arquivo;
    }

    @Test
    void lePaginadorEVaiAteAPaginaPedida() throws IOException {
        var aba = chrome.abrir(gravarLista(), null, Duration.ofSeconds(2));
        assertEquals(new CondhReader.Paginacao(1, 3), CondhReader.paginacao(aba.navegador()));
        CondhReader.irParaPagina(aba.navegador(), 3);
        assertEquals(new CondhReader.Paginacao(3, 3), CondhReader.paginacao(aba.navegador()));
        assertEquals("2026NP000300", CondhReader.lerLista(aba.navegador()).get(0).documentoHabil());
    }

    @Test
    void leTodasAsPaginasEVoltaParaAPrimeira() throws IOException {
        var aba = chrome.abrir(gravarLista(), null, Duration.ofSeconds(2));
        var paginas = CondhReader.lerTodasAsPaginas(aba.navegador());
        assertEquals(List.of("2026NP000100", "2026NP000200", "2026NP000300"),
                paginas.stream().map(p -> p.get(0).documentoHabil()).toList());
        assertEquals(1, CondhReader.paginacao(aba.navegador()).atual());
    }

    @Test
    void paginaQueNaoExisteParaSemClicar() throws IOException {
        var aba = chrome.abrir(gravarLista(), null, Duration.ofSeconds(2));
        assertThrows(ParadaNoSiafiException.class, () -> CondhReader.irParaPagina(aba.navegador(), 4));
        assertEquals(1, CondhReader.paginacao(aba.navegador()).atual());
    }

    @Test
    void telaSalvaSemPaginaMostraPagina1De1() {
        var aba = chrome.fixture("condh-pesquisado.html");
        assertEquals(new CondhReader.Paginacao(1, 1), CondhReader.paginacao(aba.navegador()));
    }

    @Test
    void pesquisaDeNpsSemOCampoDeTipoDoDhNaTelaParaSemEscolherOutroTipo() {
        var aba = chrome.fixture("condh-aberto.html");
        aba.pagina().evaluate(
                "document.querySelectorAll('form').forEach(f => f.addEventListener('submit', e => e.preventDefault()))");
        // A tela salva não tem o campo do tipo do DH (só o select de tipos de origem, sem NP): a ferramenta para, não escolhe outro.
        assertThrows(ParadaNoSiafiException.class, () -> CondhReader.pesquisarNps(aba.navegador()));
        assertEquals("", aba.pagina().locator("[id='formConsultarDH:tipoDS']").inputValue());
    }

    @Test
    void leAListaDaPesquisaComOsTextosExatosDaTela() {
        var aba = chrome.fixture("condh-pesquisado.html");
        List<LinhaDh> lista = CondhReader.lerLista(aba.navegador());
        assertEquals(List.of(new LinhaDh("999001", "2026NP000555", "11222333000181", "NF-1234.EXEMPLO.C",
                "Realizado", "3.075,40", "0,00", "0,00")), lista);
    }

    @Test
    void avisoAt0053DoCondhSignificaSemRegistros() {
        assertTrue(CondhReader.semRegistros(new ParadaNoSiafiException("x", "(AT0053) Não foi encontrado nenhum registro")));
        assertFalse(CondhReader.semRegistros(new ParadaNoSiafiException("x", "(ER0022) Credor não cadastrado")));
        assertFalse(CondhReader.semRegistros(new ParadaNoSiafiException("x", null)));
    }

    @Test
    void telaSemResultadoDaListaVazia() {
        var aba = chrome.fixture("condh-aberto.html");
        assertTrue(CondhReader.lerLista(aba.navegador()).isEmpty());
    }

    @Test
    void pesquisarPorCredorDigitaOCnpjNoFiltroPadrao() {
        var aba = chrome.fixture("condh-aberto.html");
        // Na tela salva não há scripts: impede o envio do formulário para a página não recarregar.
        aba.pagina().evaluate(
                "document.querySelectorAll('form').forEach(f => f.addEventListener('submit', e => e.preventDefault()))");
        boolean achou = CondhReader.pesquisarPorCredor(aba.navegador(), "11222333000181");
        assertFalse(achou, "a tela salva não executa a pesquisa: a lista continua vazia");
        assertEquals("11222333000181", aba.navegador().valor("condh.filtro.credor").strip());
    }

    @Test
    void pesquisarPorCredorDevolveVerdadeiroQuandoAListaTemLinhas() {
        var aba = chrome.fixture("condh-pesquisado.html");
        // Na tela salva não há scripts: impede o envio do formulário para a página não recarregar.
        aba.pagina().evaluate(
                "document.querySelectorAll('form').forEach(f => f.addEventListener('submit', e => e.preventDefault()))");
        assertTrue(CondhReader.pesquisarPorCredor(aba.navegador(), "11222333000181"));
    }

    @Test
    void leODetalheDaDhAceitaSemAbaDeducao() {
        var aba = chrome.fixture("condh-abas.html");
        DetalheDh detalhe = CondhReader.lerDetalhe(aba.navegador());
        assertEquals("555", detalhe.numero());
        assertFalse(detalhe.temAbaDeducao());
        assertTrue(Texto.normalizar(detalhe.observacao()).endsWith("// 2026NE000777 // NF: 1234 // OPTANTE"),
                detalhe.observacao());
    }

    @Test
    void leODetalheDaDhNaoOptanteComAbaDeducao() {
        var aba = chrome.fixture("condh-deducao-abas.html");
        DetalheDh detalhe = CondhReader.lerDetalhe(aba.navegador());
        assertEquals("666", detalhe.numero());
        assertTrue(detalhe.temAbaDeducao());
        assertTrue(Texto.normalizar(detalhe.observacao()).endsWith("// NAO OPTANTE"), detalhe.observacao());
    }

    @Test
    void telaQueNaoEODetalheDeDhParaComAviso() {
        var aba = chrome.fixture("condh-pesquisado.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.lerDetalhe(aba.navegador()));
        assertTrue(e.getMessage().contains("não é o detalhe de uma DH"), e.getMessage());
    }

    @Test
    void listaMaisDetalheAceitamADhOptanteERecusamAQueTemDeducao() {
        var lista = CondhReader.lerLista(chrome.fixture("condh-pesquisado.html").navegador());
        var aceita = OrigemRule.avaliar(lista.get(0), CondhReader.lerDetalhe(chrome.fixture("condh-abas.html").navegador()));
        assertTrue(aceita.aceita(), String.valueOf(aceita.motivos()));

        var recusada = OrigemRule.avaliar(lista.get(0),
                CondhReader.lerDetalhe(chrome.fixture("condh-deducao-abas.html").navegador()));
        assertFalse(recusada.aceita());
        // As fixtures são duas DHs diferentes (555 na lista, 666 no detalhe): além dos dois motivos da DH 666, há o de divergência.
        String motivos = String.valueOf(recusada.motivos());
        assertTrue(motivos.contains("aba Dedução"), motivos);
        assertTrue(motivos.contains("NÃO OPTANTE"), motivos);
        assertTrue(motivos.contains("não é a DH da lista"), motivos);
    }

    @Test
    void abrirDetalheClicaNoLinkDaLinha() {
        var aba = chrome.fixture("condh-pesquisado.html");
        assertDoesNotThrow(() -> CondhReader.abrirDetalhe(aba.navegador(), 0));
    }

    @Test
    void abrirDetalheDeLinhaQueNaoExisteParaSemClicarEmOutraCoisa() {
        var aba = chrome.fixture("condh-pesquisado.html");
        assertThrows(ParadaNoSiafiException.class, () -> CondhReader.abrirDetalhe(aba.navegador(), 5));
    }

    @Test
    void pesquisarPorNeDigitaOsFiltrosEPedeAPesquisa() {
        var aba = chrome.fixture("condh-aberto.html");
        // Na tela salva não há scripts: impede o envio do formulário para a página não recarregar.
        aba.pagina().evaluate(
                "document.querySelectorAll('form').forEach(f => f.addEventListener('submit', e => e.preventDefault()))");

        // Sem scripts a lista nunca aparece, então a leitura para; o que importa aqui é o que foi digitado.
        assertThrows(ParadaNoSiafiException.class, () -> CondhReader.pesquisarPorNE(aba.navegador(), new NumeroNE(2026, 777)));

        assertEquals("2026", aba.pagina().locator("[id='formConsultarDH:anoDS_input']").inputValue());
        assertEquals("777", aba.pagina().locator("[id='formConsultarDH:numeroDS_input']").inputValue());
        assertEquals("NE", aba.pagina().locator("[id='formConsultarDH:tipoDS']").inputValue());
        assertTrue(aba.pagina().locator("[id='formConsultarDH:rbtTipoConsulta:1']").isChecked());
    }

    @Test
    void irParaCondhDigitaOComandoNoCampoDoMenu() {
        var aba = chrome.fixture("pagina-siafi.html");
        aba.navegador().irPara("condh");
        assertEquals("condh", aba.pagina().locator("[id='frmMenu:acessoRapido']").inputValue());
    }

    @Test
    void lePrincipalComOrcamentoDaTelaFicticia() {
        var aba = chrome.fixture("condh-principal-orcamento.html");
        PrincipalOrcamento principal = CondhReader.lerPrincipalComOrcamento(aba.navegador());
        assertEquals(new PrincipalOrcamento("DSP001", "NÃO",
                List.of(new ItemEmpenho("2025NE000999", "43", "SIM"))), principal);
    }

    @Test
    void clicaNaAbaQuandoOConteudoNaoEstaNaPagina() {
        var aba = chrome.fixture("condh-abas.html");
        // Sem scripts a aba não carrega: o gancho confirma o clique e a leitura para por não achar os itens.
        aba.pagina().locator("[id='form_manterDocumentoHabil:abaPrincipalComOrcamentoId']")
                .evaluate("b => { b.onclick = () => { window.clicouAba = true; }; }");

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.lerPrincipalComOrcamento(aba.navegador()));

        assertTrue(e.getMessage().contains("Não encontrei itens de empenho"), e.getMessage());
        assertEquals(true, aba.pagina().evaluate("window.clicouAba === true"));
    }

    @Test
    void telaQueNaoEODetalheDeDhParaNoPrincipal() {
        var aba = chrome.fixture("condh-pesquisado.html");
        assertThrows(ParadaNoSiafiException.class, () -> CondhReader.lerPrincipalComOrcamento(aba.navegador()));
    }

    @Test
    void reconheceSeADhAbertaTemAAbaPrincipalComOrcamento() {
        assertTrue(CondhReader.temPrincipalComOrcamento(chrome.fixture("condh-principal-orcamento.html").navegador()));
        assertTrue(CondhReader.temPrincipalComOrcamento(chrome.fixture("condh-abas.html").navegador()));
        assertEquals(false, CondhReader.temPrincipalComOrcamento(chrome.fixture("condh-pesquisado.html").navegador()));
    }

    @Test
    void leCodigoENaturezaDaAbaDeducaoJaAberta() {
        var aba = chrome.fixture("condh-deducao-lida.html");
        assertEquals(new DeducaoDarf("6147", "17001"), CondhReader.lerDeducao(aba.navegador()));
    }

    @Test
    void clicaNaAbaDeducaoQuandoOConteudoNaoEstaNaPagina() {
        var aba = chrome.fixture("condh-deducao-abas.html");
        aba.pagina().locator("[id='form_manterDocumentoHabil:abaDeducaoId']")
                .evaluate("b => { b.onclick = () => { window.clicouAba = true; }; }");

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.lerDeducao(aba.navegador()));

        assertEquals(true, aba.pagina().evaluate("window.clicouAba === true"), e.getMessage());
    }

    @Test
    void semAbaDeducaoParaSemClicarEmNada() {
        var aba = chrome.fixture("condh-pesquisado.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CondhReader.lerDeducao(aba.navegador()));
        assertTrue(e.getMessage().contains("não tem a aba Dedução"), e.getMessage());
    }
}
