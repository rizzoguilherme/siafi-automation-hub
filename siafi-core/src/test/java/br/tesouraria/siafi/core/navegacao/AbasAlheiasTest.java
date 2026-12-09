package br.tesouraria.siafi.core.navegacao;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Retornar ao SIAFI" (cartão 4 dos Impostos): fecha as abas alheias e deixa só a do SIAFI, na frente; sem aba do
 * SIAFI, deixa uma aba só e a leva ao endereço fixo de login (a ferramenta não faz login).
 */
class AbasAlheiasTest {
    private static final String SIAFI = "https://siafi.tesouro.gov.br/siafi2026/principal.jsf";

    private static Permissions com(Set<String> operacoes) {
        return new Permissions(Set.of(), Set.of(), Set.of(), Set.of(), Map.of(), Set.of(), Set.of(), operacoes);
    }

    private static Navegador navegador(PaginasFalsas.Aba ligada, Permissions permissoes) {
        return new Navegador(ligada.pagina, Seletores.padrao(), new GuardaDialogos(), Duration.ofSeconds(1), permissoes);
    }

    @Test
    void fechaAsOutrasEMantemOSiafiNaFrente() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/servico/x?cnpj=123");
        PaginasFalsas.Aba reinf = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        PaginasFalsas.Aba branca = chrome.abrir("about:blank");

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), siafi.pagina);

        assertTrue(r.ok());
        assertEquals(3, r.fechadas());
        assertEquals("Abas fechadas: 3. O Chrome está de volta ao SIAFI.", r.mensagem());
        assertFalse(siafi.fechada, "a aba do SIAFI nunca é fechada");
        assertTrue(receita.fechada && reinf.fechada && branca.fechada);
        assertEquals(1, siafi.trazidaParaFrente);
        assertEquals(1, chrome.abertas());
    }

    @Test
    void semAbaDoSiafiIdentificavelNaoFechaNada() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir(SIAFI);
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");

        // a sessão ficou ligada a uma aba que não é a do SIAFI: nada pode ser fechado
        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), receita.pagina);

        assertFalse(r.ok());
        assertEquals(0, r.fechadas());
        assertEquals("Não achei a aba do SIAFI; nada foi fechado.", r.mensagem());
        assertEquals(3, chrome.abertas());
        assertEquals(0, receita.trazidaParaFrente);
    }

    @Test
    void enderecoParecidoComOSiafiNaoEnganaADeteccao() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba falsa = chrome.abrir("https://siafi.tesouro.gov.br.exemplo.com/");
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), falsa.pagina);
        // não é o SIAFI: vale o caso "sem aba do SIAFI" (abre o endereço fixo de login, nunca o da aba)
        assertTrue(r.ok());
        assertEquals(1, chrome.abertas());
        assertEquals(List.of(ConexaoController.URL_LOGIN), falsa.navegadaPara);
        assertEquals(1, falsa.trazidaParaFrente);
    }

    @Test
    void abaDoSiafiJaFechadaAbreOSiafiNaAbaQueSobrou() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        siafi.fechada = true; // o usuário fechou a aba do SIAFI para abrir a da Receita

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), siafi.pagina);

        assertTrue(r.ok());
        assertEquals(0, r.fechadas());
        assertEquals("Abas fechadas: 0. Abri o SIAFI; se pedir login, entre com o token A3.", r.mensagem());
        assertEquals(1, chrome.abertas(), "a última aba que restava não pode ser fechada");
        assertFalse(receita.fechada);
        assertEquals(List.of(ConexaoController.URL_LOGIN), receita.navegadaPara);
        assertEquals(1, receita.trazidaParaFrente);
    }

    @Test
    void nuncaFechaAUltimaAba() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), siafi.pagina);
        assertTrue(r.ok());
        assertEquals(0, r.fechadas());
        assertEquals("Abas fechadas: 0. O Chrome está de volta ao SIAFI.", r.mensagem());
        assertEquals(1, chrome.abertas());
        assertEquals(1, siafi.trazidaParaFrente);
        assertTrue(siafi.navegadaPara.isEmpty(), "com o SIAFI aberto, a aba não é recarregada");

        PaginasFalsas outro = new PaginasFalsas();
        PaginasFalsas.Aba unica = outro.abrir("https://servicos.receitafederal.gov.br/");
        AbasAlheias.Resultado r2 = AbasAlheias.fechar(outro.paginas(), unica.pagina);
        assertEquals(0, r2.fechadas());
        assertEquals(1, outro.abertas());
        assertFalse(unica.fechada);
        assertEquals(List.of(ConexaoController.URL_LOGIN), unica.navegadaPara);
    }

    // ---- sem nenhuma aba do SIAFI: fica uma aba só, levada ao endereço fixo de login ----

    @Test
    void semAbaDoSiafiFechaAsOutrasELevaALigadaAoLogin() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba branca = chrome.abrir("about:blank");
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/servico/x?cnpj=123");
        PaginasFalsas.Aba reinf = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), receita.pagina);

        assertTrue(r.ok());
        assertEquals(2, r.fechadas());
        assertEquals("Abas fechadas: 2. Abri o SIAFI; se pedir login, entre com o token A3.", r.mensagem());
        assertFalse(receita.fechada, "a aba ligada à sessão é a que fica");
        assertTrue(branca.fechada && reinf.fechada);
        assertEquals(List.of(ConexaoController.URL_LOGIN), receita.navegadaPara);
        assertTrue(branca.navegadaPara.isEmpty() && reinf.navegadaPara.isEmpty());
        assertEquals(1, chrome.abertas());
    }

    @Test
    void semAbaDoSiafiEComALigadaFechadaFicaAPrimeiraAberta() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba ligada = chrome.abrir("https://servicos.receitafederal.gov.br/");
        PaginasFalsas.Aba primeira = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        PaginasFalsas.Aba outra = chrome.abrir("https://www.gov.br/dctfweb");
        ligada.fechada = true;

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), ligada.pagina);

        assertTrue(r.ok());
        assertEquals(1, r.fechadas());
        assertFalse(primeira.fechada);
        assertTrue(outra.fechada);
        assertEquals(List.of(ConexaoController.URL_LOGIN), primeira.navegadaPara);
    }

    @Test
    void semAbaDoSiafiEALigadaEmBrancoFicaAPrimeiraAberta() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba primeira = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        PaginasFalsas.Aba branca = chrome.abrir("about:blank");

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), branca.pagina);

        assertEquals(1, r.fechadas());
        assertTrue(branca.fechada, "aba em branco pode ser fechada");
        assertEquals(List.of(ConexaoController.URL_LOGIN), primeira.navegadaPara);
    }

    @Test
    void semNenhumaAbaNaoFechaNada() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba fechada = chrome.abrir("https://servicos.receitafederal.gov.br/");
        fechada.fechada = true;
        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), fechada.pagina);
        assertFalse(r.ok());
        assertEquals(0, r.fechadas());
        assertEquals("Não achei nenhuma aba do Chrome; nada foi fechado.", r.mensagem());
        assertTrue(fechada.navegadaPara.isEmpty());
        assertEquals("Não achei nenhuma aba do Chrome; nada foi fechado.",
                AbasAlheias.fechar(List.of(), null).mensagem());
    }

    @Test
    void falhaAoAbrirOLoginDepoisDeFecharDizOQueAconteceu() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        receita.falhaAoAbrir = new IllegalStateException("https://segredo/cnpj=123");

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), receita.pagina);

        assertFalse(r.ok());
        assertEquals(1, r.fechadas());
        assertEquals("Fechei 1 abas, mas não consegui abrir o SIAFI: IllegalStateException", r.mensagem());
        assertEquals(1, chrome.abertas());
    }

    @Test
    void falhaAoTrazerOSiafiDepoisDeFecharDizOQueAconteceu() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        siafi.falhaAoAbrir = new IllegalStateException("x");

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), siafi.pagina);

        assertFalse(r.ok());
        assertEquals(2, r.fechadas());
        assertEquals("Fechei 2 abas, mas não consegui abrir o SIAFI: IllegalStateException", r.mensagem());
        assertFalse(siafi.fechada);
    }

    @Test
    void seAAbaDoSiafiFecharNoMeioParaDeFechar() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        PaginasFalsas.Aba reinf = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        receita.aoFechar = () -> siafi.fechada = true; // o usuário fechou a do SIAFI enquanto a ferramenta fechava

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), siafi.pagina);

        assertFalse(r.ok());
        assertEquals(1, r.fechadas());
        assertFalse(reinf.fechada, "a última aba que resta nunca é fechada");
        assertEquals("Fechei 1 abas, mas a aba do SIAFI foi fechada no meio; parei. Clique em Retornar ao SIAFI de novo.",
                r.mensagem());
        assertEquals(0, siafi.trazidaParaFrente);
    }

    @Test
    void semSiafiSeAAbaQueFicaFecharNoMeioParaDeFechar() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba ligada = chrome.abrir("https://servicos.receitafederal.gov.br/");
        PaginasFalsas.Aba a = chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        PaginasFalsas.Aba b = chrome.abrir("https://www.gov.br/dctfweb");
        a.aoFechar = () -> ligada.fechada = true;

        AbasAlheias.Resultado r = AbasAlheias.fechar(chrome.paginas(), ligada.pagina);

        assertFalse(r.ok());
        assertEquals(1, r.fechadas());
        assertFalse(b.fechada, "a última aba que resta nunca é fechada");
        assertTrue(ligada.navegadaPara.isEmpty() && b.navegadaPara.isEmpty());
        assertEquals("Fechei 1 abas, mas a aba que ia abrir o SIAFI foi fechada no meio; parei. Clique em Retornar ao "
                + "SIAFI de novo.", r.mensagem());
    }

    @Test
    void mensagemSoTemAContagemSemEnderecos() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        chrome.abrir("https://servicos.receitafederal.gov.br/servico/x?cnpj=12345678000199");
        String m = AbasAlheias.fechar(chrome.paginas(), siafi.pagina).mensagem();
        assertFalse(m.contains("receita") || m.contains("http") || m.contains("12345678000199"), m);
    }

    @Test
    void oNavegadorFechaComVariasAbasSemConferirAAbaUnica() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://www.gov.br/dctfweb");
        Navegador nav = navegador(siafi, com(Set.of(Permissions.FECHAR_ABAS_ALHEIAS)));

        AbasAlheias.Resultado r = nav.fecharAbasAlheias();

        assertEquals("Abas fechadas: 2. O Chrome está de volta ao SIAFI.", r.mensagem());
        assertEquals(1, chrome.abertas());
        assertFalse(siafi.fechada);
    }

    @Test
    void oNavegadorSemSiafiFechaELevaAoLoginComAPermissaoDeAbrir() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        chrome.abrir("https://www.gov.br/dctfweb");
        Navegador nav = navegador(receita, com(Set.of(Permissions.FECHAR_ABAS_ALHEIAS, Permissions.ABRIR_SIAFI)));

        AbasAlheias.Resultado r = nav.fecharAbasAlheias();

        assertEquals("Abas fechadas: 2. Abri o SIAFI; se pedir login, entre com o token A3.", r.mensagem());
        assertEquals(1, chrome.abertas());
        assertEquals(List.of(ConexaoController.URL_LOGIN), receita.navegadaPara);
    }

    @Test
    void semAPermissaoDeAbrirOSiafiONavegadorRecusaSemSiafiENaoFechaNada() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        Navegador nav = navegador(receita, com(Set.of(Permissions.FECHAR_ABAS_ALHEIAS)));

        assertThrows(IllegalArgumentException.class, nav::fecharAbasAlheias);
        assertEquals(2, chrome.abertas());
        assertTrue(receita.navegadaPara.isEmpty());

        // com o SIAFI aberto, fechar as alheias não precisa da permissão de abrir
        PaginasFalsas outro = new PaginasFalsas();
        PaginasFalsas.Aba siafi = outro.abrir(SIAFI);
        outro.abrir("https://servicos.receitafederal.gov.br/");
        assertTrue(navegador(siafi, com(Set.of(Permissions.FECHAR_ABAS_ALHEIAS))).fecharAbasAlheias().ok());
    }

    @Test
    void semPermissaoNenhumaONavegadorRecusaSemSiafiENaoFechaNada() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        assertThrows(IllegalArgumentException.class, navegador(receita, com(Set.of(Permissions.ABRIR_SIAFI)))::fecharAbasAlheias);
        assertEquals(2, chrome.abertas());
        assertTrue(receita.navegadaPara.isEmpty());
    }

    @Test
    void semAPermissaoONavegadorRecusaENaoFechaNada() {
        PaginasFalsas chrome = new PaginasFalsas();
        PaginasFalsas.Aba siafi = chrome.abrir(SIAFI);
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        Navegador nav = navegador(siafi, com(Set.of()));

        assertThrows(IllegalArgumentException.class, nav::fecharAbasAlheias);
        assertEquals(2, chrome.abertas());
    }

    @Test
    void asPermissoesAntigasNaoTrazemOperacoes() {
        Permissions antigas = new Permissions(Set.of("a"), Set.of(), Set.of(), Set.of(), Map.of(), Set.of(), Set.of());
        assertTrue(antigas.operacoes().isEmpty());
    }
}
