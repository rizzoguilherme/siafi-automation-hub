package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Espelha scripts/tests/core/test_receita.py (as partes de tela; conexão e login estão em SessaoReceitaTest). */
class ReceitaPageTest {
    private static final String BTL = "11222333000181"; // CNPJ fictício das telas salvas
    private static final String OUTRO = "55666777000100";
    private static final Duration CURTO = Duration.ofMillis(1500);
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

    private static ReceitaPage tela(Page p) {
        return new ReceitaPage(p, SEL);
    }

    private static String msg(ParadaNoSiafiException e) {
        return e.getMessage();
    }

    @Test
    void representandoLeOQuadroRepresentacaoAtual() {
        Page p = fixture("clique_para_representar.html");
        assertTrue(tela(p).representando(BTL));
        assertFalse(tela(p).representando(OUTRO)); // aparece só na lista de recentes, não na atual
    }

    @Test
    void trocarJaNoCnpjNaoClicaEmRepresentar() {
        Page p = fixture("clique_para_representar.html");
        p.evaluate("document.addEventListener('click', e => { if (e.target.closest('card-representacao button')) window.clicou = true; })");
        tela(p).trocarRepresentacao(BTL, CURTO, null, CURTO);
        assertNull(p.evaluate("window.clicou"));
    }

    @Test
    void trocarQueNaoMudaPara() {
        Page p = fixture("clique_para_representar.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).trocarRepresentacao(OUTRO, CURTO, null, CURTO));
        assertTrue(msg(e).contains("não mudou"), msg(e));
    }

    private static final String FORMULARIO = "<representacao-atual>Procurador de: OUTRA UNIDADE 99.999.999/0001-99</representacao-atual>"
            + "<button id=\"avatar-dropdown-trigger\">avatar</button>"
            + "<form onsubmit=\"return false\">"
            + " <input id=\"input-representar-cpfcnpj\" type=\"text\" onchange=\"window.cnpjDigitado=this.value\">"
            + " <br-select name=\"perfil-select\"><div class=\"ng-select-container\" onclick=\"window.abriu=true;document.getElementById('lista').style.display='block'\"><div class=\"ng-placeholder\">Digite um perfil</div><input role=\"combobox\"></div>"
            + "  <div id=\"lista\" class=\"ng-dropdown-panel\" style=\"display:none\">{opcoes}</div></br-select>"
            + " <button type=\"submit\" id=\"rep\" disabled onclick=\"document.querySelector('representacao-atual').textContent='Procurador de: BATALHAO 11.222.333/0001-81'\">Representar</button>"
            + "</form>"
            + "<script>document.querySelectorAll('.ng-option').forEach(o => o.onclick = () => { window.perfil = o.textContent.trim();"
            + "  document.getElementById('lista').style.display = 'none'; document.getElementById('rep').disabled = false; });</script>";

    private static String opcoes(String... nomes) {
        StringBuilder sb = new StringBuilder();
        for (String n : nomes) {
            sb.append("<div class=\"ng-option\">").append(n).append("</div>");
        }
        return sb.toString();
    }

    @Test
    void semRecentesDigitaOCnpjEscolheProcuradorERepresenta() {
        Page p = html(FORMULARIO.replace("{opcoes}", opcoes("Procurador", "Sócio")));
        List<String> avisos = new ArrayList<>();
        tela(p).trocarRepresentacao(BTL, Duration.ofSeconds(3), avisos::add, Duration.ofSeconds(5));
        assertEquals("Procurador", p.evaluate("window.perfil"));
        assertEquals(BTL, p.locator("#input-representar-cpfcnpj").inputValue().replaceAll("\\D", ""));
        assertEquals("Procurador de: BATALHAO 11.222.333/0001-81", p.locator("representacao-atual").textContent());
        assertTrue(avisos.stream().anyMatch(a -> a.contains("Procurador")), avisos.toString());
    }

    @Test
    void perfilProcuradorAusenteParaEListaOsPerfis() {
        Page p = html(FORMULARIO.replace("{opcoes}", opcoes("Sócio", "Dirigente")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).trocarRepresentacao(BTL, Duration.ofSeconds(3), null, CURTO));
        assertTrue(msg(e).contains("Sócio, Dirigente"), msg(e));
    }

    @Test
    void perfilAmbiguoPara() {
        Page p = html(FORMULARIO.replace("{opcoes}", opcoes("Procurador A", "Procurador B")));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).trocarRepresentacao(BTL, Duration.ofSeconds(3), null, CURTO));
        assertTrue(msg(e).contains("Esperava um perfil"), msg(e));
    }

    @Test
    void cnpjForaDaListaUsaOFormularioEParaSeNaoListarPerfis() {
        Page p = fixture("clique_para_representar.html"); // HTML estático: o formulário não carrega perfis
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).trocarRepresentacao("99999999000199", CURTO, null, CURTO));
        assertTrue(msg(e).matches("(?s).*(perfis|Procurador|disponível).*"), msg(e));
    }

    private static final String FORM_COM_CAPTCHA = "<representacao-atual>Procurador de: OUTRA UNIDADE 99.999.999/0001-99</representacao-atual>"
            + "<button id=\"avatar-dropdown-trigger\">avatar</button>"
            + "<button aria-label=\"Fechar Menu\" onclick=\"window.fechou=true\">x</button>"
            + "<form onsubmit=\"return false\">"
            + " <input id=\"input-representar-cpfcnpj\" type=\"text\">"
            + " <br-select name=\"perfil-select\"><div class=\"ng-select-container\" style=\"width:200px;height:30px\" onclick=\"document.getElementById('lista').style.display='block'\">perfil</div>"
            + "  <div id=\"lista\" class=\"ng-dropdown-panel\" style=\"display:none\"><div class=\"ng-option\" id=\"opt\">Procurador</div></div></br-select>"
            + " <button type=\"submit\" id=\"rep\" disabled onclick=\"window.cliques=(window.cliques||0)+1;document.querySelector('representacao-atual').textContent='Procurador de: BATALHAO 11.222.333/0001-81'\">Representar</button>"
            + "</form>"
            + "<script>document.getElementById('opt').onclick = () => { document.getElementById('lista').style.display = 'none';"
            + " setTimeout(() => document.getElementById('rep').disabled = false, 1500); };</script>"; // o "captcha"

    @Test
    void captchaEDoUsuarioOBotaoSoEClicadoDepoisQueHabilitaEOMenuFecha() {
        Page p = html(FORM_COM_CAPTCHA);
        List<String> avisos = new ArrayList<>();
        tela(p).trocarRepresentacao(BTL, Duration.ofSeconds(3), avisos::add, Duration.ofSeconds(8));
        assertEquals(1, ((Number) p.evaluate("window.cliques")).intValue()); // clicou uma vez, só depois de habilitar
        assertEquals(Boolean.TRUE, p.evaluate("window.fechou"));
        assertTrue(avisos.stream().anyMatch(a -> a.contains("captcha") && a.contains("eu não resolvo")), avisos.toString());
    }

    @Test
    void menuJaNaRepresentacaoCertaFechaPeloX() {
        Page p = fixture("clique_para_representar.html"); // já mostra a representação do batalhão
        p.evaluate("document.addEventListener('click', e => { const b = e.target.closest('button'); "
                + "if (b && b.getAttribute('aria-label') === 'Fechar Menu') window.fechou = true; })");
        tela(p).trocarRepresentacao(BTL, Duration.ofSeconds(3), null, CURTO);
        assertEquals(Boolean.TRUE, p.evaluate("window.fechou"));
    }

    @Test
    void boasVindasDoCnpjCerto() {
        Page p = fixture("TELA_INICIAL_EFD.html");
        tela(p).conferirBoasVindas(BTL, Duration.ofSeconds(3));
    }

    @Test
    void boasVindasDeOutroCnpjPara() {
        Page p = fixture("TELA_INICIAL_EFD.html");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> tela(p).conferirBoasVindas("99999999000199", Duration.ofSeconds(3)));
        assertTrue(msg(e).contains("outro CNPJ"), msg(e));
    }

    @Test
    void boasVindasAusentePara() {
        Page p = html("<html></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).conferirBoasVindas(BTL, Duration.ofMillis(500)));
        assertTrue(msg(e).contains("boas-vindas"), msg(e));
    }

    private static String boasVindas(String linha) {
        return "<app-home><p>Bem vindo !</p><p>" + linha + "</p><br><p> A Escrituração Fiscal Digital - EFD-Reinf é um módulo do SPED. </p></app-home>";
    }

    @Test
    void boasVindasComOuSemMascaraHifenNoNomeEOutrosSeparadores() {
        for (String linha : List.of("11222333000181 - UNIDADE GESTORA EXEMPLO", "11.222.333/0001-81 - UNIDADE GESTORA EXEMPLO",
                "  11.222.333/0001-81  -  BTL DE SUPR - ARMAMENTO  ", "11222333000181&nbsp;&ndash;&nbsp;BTL",
                "CNPJ: 11.222.333/0001-81 | BTL")) {
            Page p = html(boasVindas(linha));
            tela(p).conferirBoasVindas(BTL, Duration.ofSeconds(2));
        }
    }

    @Test
    void boasVindasEsperaALinhaDoCnpjQueCarregaDepoisDoBemVindo() {
        Page p = html("<div><div><app-home><p>Bem vindo !</p></app-home></div></div>"
                + "<script>setTimeout(() => document.querySelector('app-home').insertAdjacentHTML('beforeend',"
                + "'<p>11222333000181 - BTL</p>'), 1500)</script>");
        tela(p).conferirBoasVindas(BTL, Duration.ofSeconds(5));
    }

    @Test
    void boasVindasMascaradaDeOutroCnpjPara() {
        Page p = html(boasVindas("99.999.999/0001-99 - OUTRA UNIDADE"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).conferirBoasVindas(BTL, Duration.ofSeconds(2)));
        assertTrue(msg(e).contains("outro CNPJ"), msg(e));
    }

    @Test
    void boasVindasSemCnpjParaEMostraSoOFormato() {
        Page p = html("<app-home><p>Bem vindo !</p><p>Contribuinte 12 BATALHAO</p></app-home>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).conferirBoasVindas(BTL, Duration.ofMillis(1500)));
        assertTrue(msg(e).matches("(?s).*Formato lido: X+ X+ !X+ 99 X+.*"), msg(e));
        assertFalse(msg(e).contains("BATALHAO"), msg(e));
    }

    // ---- abrirReinf ------------------------------------------------------------------------------------------

    private static String busca(String[]... servicos) {
        StringBuilder blocos = new StringBuilder();
        for (String[] s : servicos) {
            blocos.append("<div class=\"servico-busca\"><p class=\"grupo servico-busca-titulo\"><a href=\"#\" ")
                    .append("onclick=\"window.open('about:blank');window.escolhido='").append(s[0]).append("';return false\">")
                    .append(s[0]).append("</a></p><p class=\"servico text-up-01\">").append(s[1]).append("</p></div>");
        }
        return "<input id=\"searchbox\" onkeydown=\"if(event.key==='Enter')document.getElementById('r').innerHTML="
                + "document.getElementById('t').innerHTML\"><div id=\"r\"></div><template id=\"t\">" + blocos + "</template>";
    }

    private static final String[][] QUATRO = {{"Outro serviço", "Consulte algo"},
            {"EFD-Reinf", "Declare retenções de tributos e outras informações."},
            {"EFD-Reinf - Ajuda", "Veja como usar"}, {"Minhas Retenções", "Consulta de retenções"}};

    private static final String BUSCA_SIMPLES = "<input id='searchbox' onkeydown=\"if(event.key==='Enter')document.getElementById('r').innerHTML="
            + "'<div class=servico-busca><p class=servico-busca-titulo><a href=# onclick=window.open()>EFD-Reinf</a></p>"
            + "<p class=servico>Declare retenções de tributos</p></div>'\"><div id='r'></div>";

    @Test
    void abrirReinfEscolhePeloTituloEPelaDescricaoEntreVariosResultados() {
        Page p = html(busca(QUATRO));
        Page nova = tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(5));
        assertNotSame(p, nova);
        assertEquals("EFD-Reinf", p.evaluate("window.escolhido"));
    }

    @Test
    void abrirReinfComOResultadoJaNaPaginaClicaSemPesquisarDeNovo() {
        // sem barra de pesquisa: qualquer tentativa de pesquisar pararia com "Não achei a barra"
        Page p = html("<div class=\"servico-busca\"><p class=\"grupo servico-busca-titulo\"><a href=\"#\" "
                + "onclick=\"window.open('about:blank');window.escolhido='ja';return false\">Minhas Retenções e Outras "
                + "Informações Fiscais (EFD-Reinf)</a></p><p class=\"servico text-up-01\">Declare retenções de tributos e "
                + "outras informações sujeitas à Escrituração Fiscal Digital (EFD-Reinf).</p></div>");
        Page nova = tela(p).abrirReinf("Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)", Duration.ofSeconds(5));
        assertNotSame(p, nova);
        assertEquals("ja", p.evaluate("window.escolhido"));
    }

    @Test
    void abrirReinfSemOServicoParaEListaOsResultados() {
        Page p = html(busca(new String[] {"Outro serviço", "x"}, new String[] {"EFD-Reinf", "Descrição diferente"}));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("x", Duration.ofSeconds(3)));
        assertTrue(msg(e).matches("(?s).*achei 0.*outro servico.*"), msg(e));
    }

    @Test
    void abrirReinfComDoisIguaisPara() {
        Page p = html(busca(new String[] {"EFD-Reinf", "Declare retenções de tributos A"},
                new String[] {"EFD-Reinf", "Declare retenções de tributos B"}));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("x", Duration.ofSeconds(3)));
        assertTrue(msg(e).contains("achei 2"), msg(e));
    }

    @Test
    void abrirReinfAbreABarraDePesquisaPelaLupaAntesDeDigitar() {
        Page p = html("<button aria-label='Abrir Busca' onclick=\"document.getElementById('searchbox').style.display='block'\">lupa</button>"
                + BUSCA_SIMPLES.replace("<input id='searchbox'", "<input id='searchbox' style='display:none'"));
        assertNotSame(p, tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(5)));
    }

    @Test
    void abrirReinfDigitaAsTeclasESoPesquisaNoEnter() {
        Page p = html(BUSCA_SIMPLES.replace("<input id='searchbox'", "<input id='searchbox' onkeyup=\"window.teclas=(window.teclas||0)+1\""));
        tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(5));
        assertTrue(((Number) p.evaluate("window.teclas")).intValue() >= "EFD-Reinf".length());
    }

    @Test
    void buscaVisivelEClicadaDiretoSemPrecisarDaLupa() {
        Page p = html(BUSCA_SIMPLES);
        assertNotSame(p, tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(5)));
    }

    @Test
    void buscaEscondidaESemLupaFocaPorScriptEDigita() {
        Page p = html("<input id='searchbox' style='width:0;height:0;border:0;padding:0' onkeydown=\"if(event.key==='Enter')window.enter=this.value\">");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("EFD-Reinf", CURTO));
        assertTrue(msg(e).contains("resultado"), msg(e)); // não achou resultados, mas chegou a digitar e dar Enter
    }

    @Test
    void semBarraDePesquisaParaRapidoEDizOQueFalta() {
        Page p = html("<html></html>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("EFD-Reinf", CURTO));
        assertTrue(msg(e).contains("barra de pesquisa"), msg(e));
    }

    @Test
    void barraCobertaPorCamadaCaiParaOFocoEOErroDizOQueEstaPorCima() {
        Page p = html("<input id='searchbox' readonly style='position:absolute;left:10px;top:10px;width:300px;height:30px'>"
                + "<div class='search-results-backdrop' style='position:absolute;left:0;top:0;width:500px;height:300px'></div>");
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("EFD-Reinf", CURTO));
        assertTrue(msg(e).contains("por cima do centro: div.search-results-backdrop"), msg(e));
    }

    @Test
    void primeiraLetraDevagarEORestanteRapido() {
        Page p = html("<input id='searchbox' onkeyup=\"if (event.key.length === 1 && !event.ctrlKey) (window.t = window.t || []).push(performance.now())\">");
        assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(1))); // sem resultados, mas já digitou
        @SuppressWarnings("unchecked")
        List<Number> t = (List<Number>) p.evaluate("window.t");
        assertTrue(t.size() >= "EFD-Reinf".length(), t.toString());
        double primeiro = t.get(1).doubleValue() - t.get(0).doubleValue();
        double soma = 0;
        for (int i = 2; i < t.size(); i++) {
            soma += t.get(i).doubleValue() - t.get(i - 1).doubleValue();
        }
        assertTrue(primeiro >= ReceitaPage.PAUSA_APOS_PRIMEIRA_LETRA_MS * 0.8, "pausa: " + primeiro);
        assertTrue(soma / (t.size() - 2) < 100, "média do restante: " + soma / (t.size() - 2));
    }

    @Test
    void abrirReinfAceitaOTituloCompletoDoServicoQuandoSoEleAparece() {
        String titulo = "Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)";
        Page p = html(busca(new String[] {titulo, "Declare retenções de tributos e outras informações sujeitas à EFD-Reinf."}));
        assertNotSame(p, tela(p).abrirReinf(titulo, Duration.ofSeconds(5)));
    }

    @Test
    void barraComTextoAntigoELimpaAntesDeDigitar() {
        Page p = html("<input id='searchbox' value='pesquisa antiga' onkeydown=\"if(event.key==='Enter')window.valor=this.value\">");
        assertThrows(ParadaNoSiafiException.class, () -> tela(p).abrirReinf("EFD-Reinf", Duration.ofSeconds(1)));
        assertEquals("EFD-Reinf", p.evaluate("window.valor"));
    }

    @Test
    void naoHaReferenciaAosBotoesDeEnvioNoCodigoNemNosSeletores() throws Exception {
        for (String arquivo : List.of("siafi-core/src/main/java/br/tesouraria/siafi/core/telas/ReceitaPage.java",
                "siafi-core/src/main/java/br/tesouraria/siafi/core/telas/ReinfPage.java",
                "siafi-core/src/main/resources/br/tesouraria/siafi/seletores/receita.properties",
                "siafi-core/src/main/resources/br/tesouraria/siafi/seletores/reinf.properties")) {
            String texto = String.join("\n", java.nio.file.Files.readAllLines(java.nio.file.Path.of(arquivo)).stream()
                    .filter(l -> !l.strip().startsWith("//") && !l.strip().startsWith("*") && !l.strip().startsWith("/*")
                            && !l.strip().startsWith("#")).toList());
            assertFalse(texto.matches("(?is).*(concluir|rascunho).*"), arquivo);
        }
    }

    @Test
    void controleDeEnvioDoReinfEhRecusadoMesmoSeUmSeletorApontarParaEle() {
        Page p = html("<button id='x' onclick='window.clicou=true'>Concluir e enviar</button>"
                + "<button id='y' onclick='window.clicou=true'>Salvar rascunho</button>");
        for (String id : List.of("#x", "#y")) {
            ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> CamposDePagina.clicar(p, id, "teste", "Teste", 1500));
            assertTrue(msg(e).contains("controle proibido"), msg(e));
        }
        assertNull(p.evaluate("window.clicou"));
        assertNotNull(p);
    }
}
