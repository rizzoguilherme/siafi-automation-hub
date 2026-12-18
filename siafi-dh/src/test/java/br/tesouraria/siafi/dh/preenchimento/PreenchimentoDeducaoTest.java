package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Dedução e Pré-Doc da Dedução do Não Optante. A aba é uma página simulada (o SIAFI muda de modo ao clicar: texto copiado
 * vira campo em edição; o popup de cálculo e os dois Confirmar são botões de verdade), lida com o Navegador e os
 * seletores reais. Pedido: NF 240,00, 2,2%, código 6147, natureza 17001: receita 5,28, líquido 234,72.
 */
class PreenchimentoDeducaoTest {
    private static NavegadorDeTeste chrome;

    private static final LocalDate EMISSAO = LocalDate.of(2026, 10, 22);
    private static final String CNPJ_PEDIDO = "11222333000181";
    private static final String CNPJ_COPIADO = "99888777000166";
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("240.00")));
    private static final DadosDeducao DEDUCAO = new DadosDeducao("2,2", "6147", "17001");
    private static final String P = "form_manterDocumentoHabil:listaDeducao:0:";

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

    private static PedidoDh pedido() {
        return new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", CNPJ_PEDIDO, "ACME",
                "DESCRICAO DA NE", "17", NFS, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 10, 7), DEDUCAO);
    }

    /**
     * Aba simulada da dedução. O código copiado é 6190 (divergente do pedido), o Recolhedor copiado é outro CNPJ, e o
     * Calcular devolve {@code receita} (5,28 é o correto; 5,27 força a divergência).
     */
    private static String simulador(String receita) {
        return """
                <!doctype html><html><head><meta charset="utf-8"><title>simulador</title>
                <script>
                const P = '@P@';
                const T = P + 'deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_';
                const RECEITA = '@RECEITA@';
                window.clicados = [];
                let receitaConfirmada = '';
                function area() { return document.getElementById(P + 'deducao_tabela_recolhimentos:area'); }
                function copia(cnpj) {
                  return '<span id="' + T + 'recolhedor_outputText" onclick="editar()">' + cnpj + '</span>';
                }
                function editar() {
                  const cnpj = document.getElementById(T + 'recolhedor_outputText').textContent;
                  area().innerHTML = '<input id="' + T + 'recolhedor_input" value="' + cnpj + '">'
                    + '<input id="' + T + 'base_calculo_input" value="0,00">'
                    + '<input type="button" id="' + T + 'showModalCalcReceita" value="%" onclick="abrirPopup()">'
                    + '<input type="button" id="' + P + 'deducao_tabela_recolhimentos_painel_confirmar" value="Confirmar" onclick="confirmarLinha()">';
                }
                function abrirPopup() {
                  document.getElementById(P + 'valorBaseCalculoModalReceita_input').value =
                    document.getElementById(T + 'base_calculo_input').value;
                  document.getElementById(P + 'popupCalc').style.display = 'block';
                }
                function calcular() { document.getElementById(P + 'valorReceitaModalReceita').textContent = RECEITA; }
                function confirmarPopup() {
                  window.clicados.push('popup');
                  receitaConfirmada = document.getElementById(P + 'valorReceitaModalReceita').textContent;
                  document.getElementById(P + 'popupCalc').style.display = 'none';
                }
                function confirmarLinha() {
                  window.clicados.push('linha');
                  const cnpj = document.getElementById(T + 'recolhedor_input').value;
                  area().innerHTML = copia(cnpj);
                  document.getElementById(P + 'deducao_tabela_recolhimentos:deducao_tabela_recolhimentos_soma_valor_recolhimento')
                    .textContent = receitaConfirmada;
                }
                function confirmarPainel() {
                  window.clicados.push('painel');
                  document.getElementById(P + 'btnPredoc').style.display = 'inline';
                }
                function abrirPredoc() { document.getElementById('predocArea').style.display = 'block'; }
                function confirmarPredoc() {
                  window.clicados.push('predoc');
                  document.getElementById('predocArea').style.display = 'none';
                }
                </script></head><body>
                <input type="button" id="form_manterDocumentoHabil:abaDeducaoId" value="Dedução" disabled>
                <input id="@P@inputUgPagadoraDeducao_input" value="999001">
                <input id="@P@campoInscricaoA_deducao_input_darf_input" value="6190">
                <input id="@P@campoInscricaoB_deducao_input_inscr_input" value="17001">
                <input id="@P@dataVencimentoDeducao_calendarInputDate" value="">
                <input id="@P@dataPagamentoDeducao_calendarInputDate" value="">
                <span id="@P@deducao_tabela_recolhimentos:area"><span id="@P@deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText" onclick="editar()">@CNPJ@</span></span>
                <span id="@P@deducao_tabela_recolhimentos:deducao_tabela_recolhimentos_soma_valor_recolhimento">0,00</span>
                <input type="button" id="form_manterDocumentoHabil:listaDeducao_painel_confirmar" value="Confirmar" onclick="confirmarPainel()">
                <input type="button" id="@P@btnPredoc" value="Pré-Doc" style="display:none" onclick="abrirPredoc()">
                <div id="@P@popupCalc" style="display:none">
                  <input id="@P@valorBaseCalculoModalReceita_input" value="">
                  <input id="@P@valorPercentualModalReceita_input" value="0,00" maxlength="5"
                         oninput="this.value = (parseInt(this.value.replace(/\\D/g, '') || '0', 10) / 100).toFixed(2).replace('.', ',')">
                  <input type="button" id="@P@botaoCalcularValorReceita" value="Calcular" onclick="calcular()">
                  <span id="@P@valorReceitaModalReceita">0,00</span>
                  <input type="button" id="@P@botaoConfirmarCalculoValorReceita" value="Confirmar" onclick="confirmarPopup()">
                </div>
                <div id="predocArea" style="display:none">
                  <select id="form_manterDocumentoHabil:predocDarfModal_recursoItens"><option value="VINCULACAO_PAGAMENTO">3</option></select>
                  <input id="form_manterDocumentoHabil:predocDarfModal_periodoApuracao_calendarInputDate" value="">
                  <textarea id="form_manterDocumentoHabil:observacaoPredoc" maxlength="234"></textarea>
                  <input type="button" id="form_manterDocumentoHabil:btnConfirmarPredoc" value="Confirmar" onclick="confirmarPredoc()">
                </div>
                </body></html>
                """.replace("@P@", P).replace("@RECEITA@", receita).replace("@CNPJ@", CNPJ_COPIADO);
    }

    private static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }

    private static NavegadorDeTeste.Aba telaCom(String receita) {
        return chrome.html(simulador(receita), seletoresPadrao(), DhPermissions.padrao());
    }

    /** Os Confirmar e o Confirmar do Pré-Doc que a página registrou, na ordem. */
    @SuppressWarnings("unchecked")
    private static List<String> confirmacoes(NavegadorDeTeste.Aba aba) {
        return ((List<Object>) aba.pagina().evaluate("() => window.clicados")).stream().map(String::valueOf).toList();
    }

    private static boolean temAviso(ResultadoTela tela, String trechoDoCampo) {
        return tela.itens().stream().anyMatch(c -> c.nivel() == Conferencia.Nivel.AVISO && c.campo().contains(trechoDoCampo));
    }

    @Test
    void fluxoFelizCorrigeCodigoERecolhedorAvisaConfirmaDoisEPreparaOPredoc() {
        var aba = telaCom("5,28");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedido(), Feriados.padrao(), EMISSAO);

        ResultadoTela tela = deducao.preencherDeducao();

        assertEquals(List.of("popup", "linha", "painel"), confirmacoes(aba));
        assertEquals("6147", aba.navegador().valor("incdh.deducao.codigo"));
        assertEquals("23/11/2026", aba.navegador().valor("incdh.deducao.data_vencimento"));
        assertEquals("23/11/2026", aba.navegador().valor("incdh.deducao.data_pagamento"));
        assertTrue(temAviso(tela, "Código"), tela.toString());
        assertTrue(temAviso(tela, "Recolhedor"), tela.toString());

        ResultadoTela predoc = deducao.preencherPreDocDaDeducao();

        assertEquals(List.of("popup", "linha", "painel", "predoc"), confirmacoes(aba));
        assertEquals("DARF NF 5070: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40",
                aba.navegador().valor("incdh.predoc_deducao.observacao"));
        assertEquals("Pré-Doc da Dedução", predoc.tela());
    }

    @Test
    void receitaDivergenteUsaCalculoDoSiafiComAvisoEConfirma() {
        var aba = telaCom("5,27");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedido(), Feriados.padrao(), EMISSAO);

        ResultadoTela tela = deducao.preencherDeducao();

        assertEquals(List.of("popup", "linha", "painel"), confirmacoes(aba));
        assertEquals(new BigDecimal("5.27"), deducao.valorDaReceita());
        assertTrue(temAviso(tela, "Valor da Receita"), tela.toString());
    }

    @Test
    void usaCalculoDoSiafiQuandoSomaDosTributosDivergePorArredondamento() {
        var nfs = List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("44315.56")));
        var pedido = new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", CNPJ_PEDIDO,
                "ACME", "DESCRICAO DA NE", "17", nfs, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 10, 7),
                new DadosDeducao("5,85", "6147", "17001"));
        var aba = telaCom("2.592,46");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedido, Feriados.padrao(), EMISSAO);

        deducao.preencherDeducao();

        assertEquals(List.of("popup", "linha", "painel"), confirmacoes(aba));
        assertEquals(new BigDecimal("2592.46"), deducao.valorDaReceita());
    }

    private static PedidoDh pedidoComDeducao(DadosDeducao deducao) {
        return new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", CNPJ_PEDIDO, "ACME",
                "DESCRICAO DA NE", "17", NFS, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 10, 7), deducao);
    }

    @Test
    void codigoENaturezaVaziosUsamOsDaNpCopiadaSemDigitarNada() {
        var aba = telaCom("5,28");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedidoComDeducao(new DadosDeducao("2,2", "", "")),
                Feriados.padrao(), EMISSAO);

        ResultadoTela tela = deducao.preencherDeducao();

        assertEquals("6190", aba.navegador().valor("incdh.deducao.codigo"), "o código copiado ficou como estava");
        assertEquals("17001", aba.navegador().valor("incdh.deducao.natureza"));
        assertEquals(List.of("popup", "linha", "painel"), confirmacoes(aba));
        assertTrue(tela.itens().stream().anyMatch(c -> c.campo().contains("Código") && c.lido().equals("6190")
                && c.nivel() == Conferencia.Nivel.INFO), tela.toString());
        assertTrue(!temAviso(tela, "Código") && !temAviso(tela, "Natureza"), tela.toString());
    }

    @Test
    void campoVazioComCodigoCopiadoQueNaoENumeroParaSemConfirmarNada() {
        var aba = telaCom("5,28");
        aba.pagina().locator("[id='" + P + "campoInscricaoA_deducao_input_darf_input']").fill("61");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedidoComDeducao(new DadosDeducao("2,2", "", "17001")),
                Feriados.padrao(), EMISSAO);

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, deducao::preencherDeducao);

        assertTrue(e.getMessage().contains("4 dígitos"), e.getMessage());
        assertEquals(List.of(), confirmacoes(aba));
    }

    @Test
    void soOCodigoVazioMantemAcorrecaoDaNaturezaDigitada() {
        var aba = telaCom("5,28");
        var deducao = new PreenchimentoDeducao(aba.navegador(), pedidoComDeducao(new DadosDeducao("2,2", "", "17002")),
                Feriados.padrao(), EMISSAO);

        ResultadoTela tela = deducao.preencherDeducao();

        assertEquals("6190", aba.navegador().valor("incdh.deducao.codigo"));
        assertEquals("17002", aba.navegador().valor("incdh.deducao.natureza"));
        assertTrue(temAviso(tela, "Natureza"), tela.toString());
    }
}
