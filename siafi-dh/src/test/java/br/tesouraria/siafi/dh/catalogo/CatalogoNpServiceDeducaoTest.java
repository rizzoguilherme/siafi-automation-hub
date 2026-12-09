package br.tesouraria.siafi.dh.catalogo;

import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A leitura do Código DARF e da Natureza (aba Dedução do CONDH) pelo catálogo, em páginas simuladas do detalhe da NP.
 * Só a Não Optante com aba Dedução lê a aba; a releitura de uma NP já catalogada lê só a aba Dedução.
 */
class CatalogoNpServiceDeducaoTest {
    private static NavegadorDeTeste chrome;

    private static final String UG = "160777";
    private static final LinhaDh LINHA = new LinhaDh(UG, "2026NP000555", "11.222.333/0001-81", "", "Realizado", "100,00",
            "2,40", "0,00");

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

    /** Detalhe da NP 555 com a aba Principal já aberta; a aba Dedução (se houver) mostra o código e a natureza dados. */
    private static String detalhe(String numero, String observacao, boolean temAbaDeducao, String codigo, String natureza) {
        String deducao = temAbaDeducao ? """
                <input type="button" id="form_manterDocumentoHabil:abaDeducaoId" value="Dedução" onclick="clicouDeducao()">
                <div id="conteudoDeducao"></div>""" : "";
        return """
                <!doctype html><html><head><meta charset="utf-8"><title>detalhe</title>
                <script>
                window.cliques = [];
                function clicouDeducao() {
                  window.cliques.push('deducao');
                  // Como no SIAFI: o conteúdo da aba só existe na página depois do clique.
                  document.getElementById('conteudoDeducao').innerHTML =
                    '<span id="form_manterDocumentoHabil:listaDeducao:0:campoInscricaoA_deducao_output">@COD@</span>'
                    + '<span id="form_manterDocumentoHabil:listaDeducao:0:campoInscricaoB_deducao_output">@NAT@</span>';
                }
                </script></head><body>
                <span id="form_manterDocumentoHabil:numeroDocumentoHabil_outputText">@NUM@</span>
                <textarea id="form_manterDocumentoHabil:observacao">@OBS@</textarea>
                <input type="button" id="form_manterDocumentoHabil:abaPrincipalComOrcamentoId" value="Principal Com Orçamento">
                @DEDUCAO@
                <span id="form_manterDocumentoHabil:codigoSituacao">DSP101 - MATERIAL</span>
                <span id="form_manterDocumentoHabil:PCO_out_temContrato">NÃO</span>
                <span id="form_manterDocumentoHabil:lista_PCO:0:PCO_item_num_empenho_output">2026NE000333</span>
                <span id="form_manterDocumentoHabil:lista_PCO:0:PCO_item_num_subempenho_header">17</span>
                <span id="form_manterDocumentoHabil:lista_PCO:0:PCO_item_liquidado_header">SIM</span>
                </body></html>
                """.replace("@DEDUCAO@", deducao).replace("@COD@", codigo).replace("@NAT@", natureza)
                .replace("@NUM@", numero).replace("@OBS@", observacao);
    }

    private static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }

    private static NavegadorDeTeste.Aba tela(String html) {
        return chrome.html(html, seletoresPadrao(), DhPermissions.padrao());
    }

    private static int cliquesNaDeducao(NavegadorDeTeste.Aba aba) {
        return ((java.util.List<?>) aba.pagina().evaluate("() => window.cliques")).size();
    }

    @Test
    void naoOptanteGuardaOCodigoDarfEANaturezaDaAbaDeducao() {
        var aba = tela(detalhe("000555", "TEXTO // 2026NE000333 // NF: 1 // NÃO OPTANTE", true, "6147", "17001"));

        CatalogoNpService.Lida lida = CatalogoNpService.lerAberta(aba.navegador(), UG, LINHA, Clock.systemDefaultZone());

        assertEquals(ClassificacaoNp.NAO_OPTANTE, lida.np().classificacao());
        assertEquals("6147", lida.np().codigoDarf());
        assertEquals("17001", lida.np().naturezaRendimento());
        assertEquals("DSP101 - MATERIAL", lida.np().situacao(), "o Principal Com Orçamento continua sendo lido");
        assertEquals(1, cliquesNaDeducao(aba), "clicou na aba Dedução, só para ler");
    }

    @Test
    void optanteNaoAbreAAbaDeducaoEFicaSemCodigo() {
        var aba = tela(detalhe("000555", "TEXTO // 2026NE000333 // NF: 1 // OPTANTE", false, "", ""));

        CatalogoNpService.Lida lida = CatalogoNpService.lerAberta(aba.navegador(), UG, LINHA, Clock.systemDefaultZone());

        assertEquals(ClassificacaoNp.OPTANTE, lida.np().classificacao());
        assertEquals("", lida.np().codigoDarf());
        assertEquals("", lida.np().naturezaRendimento());
        assertEquals(0, cliquesNaDeducao(aba));
    }

    @Test
    void valorQueNaoEOFormatoEsperadoFicaVazioSemParar() {
        var aba = tela(detalhe("000555", "TEXTO // NÃO OPTANTE", true, "61", "ABC"));

        CatalogoNpService.Lida lida = CatalogoNpService.lerAberta(aba.navegador(), UG, LINHA, Clock.systemDefaultZone());

        assertEquals("", lida.np().codigoDarf());
        assertEquals("", lida.np().naturezaRendimento());
    }

    @Test
    void releituraSoDaDeducaoCompletaANpSemMexerNoResto() {
        var aba = tela(detalhe("000555", "TEXTO // NÃO OPTANTE", true, "6147", "17001"));
        NpCatalogada antiga = new NpCatalogada(UG, "2026NP000555", "11222333000181", "Realizado", "100,00", "2,40", "0,00",
                ClassificacaoNp.NAO_OPTANTE, true, "TEXTO // NÃO OPTANTE", "DSP101", 1, "2026NE000333", "17",
                LocalDateTime.of(2026, 10, 1, 8, 0));
        assertTrue(antiga.faltaLerDeducao());

        NpCatalogada completa = CatalogoNpService.completarDeducao(aba.navegador(), LINHA, antiga);

        assertEquals(antiga.comDeducao("6147", "17001"), completa);
        assertEquals(LocalDateTime.of(2026, 10, 1, 8, 0), completa.lidaEm(), "o resto não foi relido");
        assertEquals(false, completa.faltaLerDeducao());
        assertEquals(1, cliquesNaDeducao(aba));
    }

    @Test
    void releituraComDetalheDeOutraNpParaSemLerNada() {
        var aba = tela(detalhe("000999", "TEXTO // NÃO OPTANTE", true, "6147", "17001"));
        NpCatalogada antiga = new NpCatalogada(UG, "2026NP000555", "11222333000181", "Realizado", "100,00", "2,40", "0,00",
                ClassificacaoNp.NAO_OPTANTE, true, "", "DSP101", 1, "2026NE000333", "17", LocalDateTime.of(2026, 10, 1, 8, 0));

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> CatalogoNpService.completarDeducao(aba.navegador(), LINHA, antiga));

        assertTrue(e.getMessage().contains("não é a"), e.getMessage());
        assertEquals(0, cliquesNaDeducao(aba));
    }
}
