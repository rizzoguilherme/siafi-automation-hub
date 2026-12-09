package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static br.tesouraria.siafi.core.telas.TrocarUgPageTest.cliques;
import static br.tesouraria.siafi.core.telas.TrocarUgPageTest.pagina;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Garantir a UG: só age com a confirmação do usuário, confere o resultado e nunca tenta de novo. */
class GarantirUgTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoes());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) chrome.close();
    }

    private static NavegadorDeTeste.Aba aba(String html) {
        return chrome.html(html, TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoes());
    }

    private static final class Pergunta implements GarantirUg.ConfirmacaoDeUg {
        final List<String> perguntas = new ArrayList<>();
        final boolean resposta;

        Pergunta(boolean resposta) { this.resposta = resposta; }

        @Override public boolean confirmar(String atual, String desejada) {
            perguntas.add(atual + ">" + desejada);
            return resposta;
        }
    }

    private static GarantirUg garantir(NavegadorDeTeste.Aba a) {
        return new GarantirUg(a.navegador(), Duration.ofMillis(1500));
    }

    private static void semNumeroDeUg(ParadaNoSiafiException e) {
        assertFalse(e.getMessage().matches("(?s).*\\d{6}.*"), e.getMessage());
    }

    @Test
    void ugJaIgualNaoAbreNadaNemPergunta() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        Pergunta p = new Pergunta(true);
        assertEquals(GarantirUg.Resultado.JA_ESTAVA, garantir(a).garantir("160900", p));
        assertEquals(List.of(), p.perguntas);
        assertFalse((Boolean) a.pagina().evaluate("getComputedStyle(document.getElementById('formTrocaDeUg')).display != 'none'"));
        assertEquals(0, ((Number) cliques(a)).intValue());
    }

    @Test
    void ugEmBrancoNaoFazNadaNemLeAPagina() {
        NavegadorDeTeste.Aba a = aba("<div>qualquer pagina</div>");
        Pergunta p = new Pergunta(true);
        assertEquals(GarantirUg.Resultado.JA_ESTAVA, garantir(a).garantir("  ", p));
        assertEquals(GarantirUg.Resultado.JA_ESTAVA, garantir(a).garantir(null, p));
        assertEquals(List.of(), p.perguntas);
    }

    @Test
    void confirmacaoNaoParaSemClicarConfirmar() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        Pergunta p = new Pergunta(false);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("167900", p));
        assertEquals(List.of("160900>167900"), p.perguntas);
        assertEquals(0, ((Number) cliques(a)).intValue());
        semNumeroDeUg(e);
    }

    @Test
    void confirmacaoSimTrocaEConfere() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        Pergunta p = new Pergunta(true);
        assertEquals(GarantirUg.Resultado.TROCADA, garantir(a).garantir("167900", p));
        assertEquals(1, ((Number) cliques(a)).intValue());
        assertEquals("167900", new TrocarUgPage(a.navegador()).lerUgAtual());
    }

    @Test
    void ugForaDaListaParaAntesDePerguntarEDeClicar() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        Pergunta p = new Pergunta(true);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("123456", p));
        assertEquals(List.of(), p.perguntas);
        assertEquals(0, ((Number) cliques(a)).intValue());
        semNumeroDeUg(e);
    }

    @Test
    void trocaNaoConfirmadaPelaPaginaParaSemTentarDeNovo() {
        NavegadorDeTeste.Aba a = aba(pagina(true, false, "Confirmar Alteração")); // o cabeçalho não muda
        Pergunta p = new Pergunta(true);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("167900", p));
        assertEquals(1, ((Number) cliques(a)).intValue(), "um só clique, nunca de novo");
        semNumeroDeUg(e);
    }

    @Test
    void ugDesejadaComFormatoInvalidoParaSemTocarNaPagina() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        Pergunta p = new Pergunta(true);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("16x", p));
        assertEquals(List.of(), p.perguntas);
        semNumeroDeUg(e);
    }

    @Test
    void semLerAUgAtualParaSemAbrirNada() {
        NavegadorDeTeste.Aba a = aba("<div>sem cabecalho</div>");
        Pergunta p = new Pergunta(true);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("167900", p));
        assertEquals(List.of(), p.perguntas);
        semNumeroDeUg(e);
    }

    @Test
    void comandoManualPerguntaNoConsoleETrocaComS() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        java.io.ByteArrayOutputStream saida = new java.io.ByteArrayOutputStream();
        String r = TrocarUgManual.rodar(a.navegador(), "167900",
                new java.io.BufferedReader(new java.io.StringReader("s\n")), new java.io.PrintStream(saida, true));
        assertEquals("UG trocada e conferida no cabeçalho do SIAFI.", r);
        assertEquals(1, ((Number) cliques(a)).intValue());
    }

    @Test
    void comandoManualSemRespostaOuNaoNaoTroca() {
        NavegadorDeTeste.Aba a = aba(pagina(true, true, "Confirmar Alteração"));
        String r = TrocarUgManual.rodar(a.navegador(), "167900",
                new java.io.BufferedReader(new java.io.StringReader("")), new java.io.PrintStream(new java.io.ByteArrayOutputStream(), true));
        assertEquals(0, ((Number) cliques(a)).intValue());
        assertEquals(true, r.startsWith("Parou:"), r);
    }

    @Test
    void permissoesDoComandoManualSoTemATrocaDeUg() {
        br.tesouraria.siafi.core.navegacao.Permissions p = TrocarUgManual.permissoes();
        assertEquals(java.util.Set.of("trocaug.menu_configurar", "trocaug.menu_trocar"), p.cliques());
        assertEquals(java.util.Set.of("trocaug.confirmar"), p.cliquesEscrita().keySet());
        assertEquals(true, p.camposEscrita().isEmpty() && p.operacoes().isEmpty());
    }

    /** O SIAFI recusa a troca com uma mensagem: ela aparece na parada (CLAUDE.md: mostrar o que o SIAFI respondeu). */
    @Test
    void mensagemDoSiafiDepoisDoConfirmarApareceNaParada() {
        NavegadorDeTeste.Aba a = aba(pagina(true, false, "Confirmar Alteração", "(ER0099) UG bloqueada para este usuário"));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> garantir(a).garantir("167900", new Pergunta(true)));
        assertEquals(1, ((Number) cliques(a)).intValue());
        org.junit.jupiter.api.Assertions.assertNotNull(e.respostaSiafi());
        assertEquals(true, e.respostaSiafi().contains("UG bloqueada"), e.respostaSiafi());
        semNumeroDeUg(e);
    }
}
