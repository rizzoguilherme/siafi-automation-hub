package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import br.tesouraria.siafi.dh.ui.JanelaController.LinhaStatus;
import br.tesouraria.siafi.dh.ui.JanelaController.Situacao;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PreencherStepTest {
    private static final List<String> TELAS = List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento",
            "Detacustos", "Dedução", "Dados de Pagamento", "Pré-Doc");

    private static PreencherStep nova() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(PreencherStep::new);
    }

    private static List<LinhaStatus> linhas(Situacao... s) {
        java.util.ArrayList<LinhaStatus> l = new java.util.ArrayList<>();
        // Cinco situações = DH Optante (sem Detacustos nem Dedução); seis = Não Optante de material (sem Detacustos).
        for (int i = 0, k = 0; i < TELAS.size(); i++) {
            boolean escondida = (i == 3 && s.length < 7) || (i == 4 && s.length == 5);
            l.add(new LinhaStatus(TELAS.get(i), escondida ? Situacao.NAO_SE_APLICA : s[k++]));
        }
        return l;
    }

    private static void atualizar(PreencherStep e, List<LinhaStatus> l, String onde, String resposta, boolean concluida)
            throws Exception {
        FxTeste.naThread(() -> { e.atualizar(l, onde, resposta, concluida); return null; });
    }

    @Test
    void botaoTentarNovamenteSoApareceQuandoPedido() throws Exception {
        PreencherStep etapa = nova();
        assertFalse(FxTeste.naThread(() -> etapa.botaoTentarNovamente().getParent().isVisible()));
        FxTeste.naThread(() -> { etapa.mostrarTentarNovamente(true); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.botaoTentarNovamente().getParent().isVisible()));
        FxTeste.naThread(() -> { etapa.mostrarTentarNovamente(false); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.botaoTentarNovamente().getParent().isVisible()));
    }

    @Test
    void telasNaOrdemDoIncdh() throws Exception {
        PreencherStep etapa = nova();
        atualizar(etapa, linhas(Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE,
                Situacao.PENDENTE), "", "", false);
        assertEquals(TELAS, FxTeste.naThread(etapa::nomesDasTelas));
    }

    @Test
    void estadosNasCores() throws Exception {
        PreencherStep etapa = nova();
        atualizar(etapa, linhas(Situacao.OK, Situacao.AVISO, Situacao.PAROU, Situacao.PENDENTE, Situacao.PENDENTE),
                "", "", false);
        assertTrue(FxTeste.naThread(() -> etapa.linhaDaTela(0).getStyleClass().contains("estado-ok")));
        assertTrue(FxTeste.naThread(() -> etapa.linhaDaTela(1).getStyleClass().contains("estado-aviso")));
        assertTrue(FxTeste.naThread(() -> etapa.linhaDaTela(2).getStyleClass().contains("estado-parou")));
        assertFalse(FxTeste.naThread(() -> etapa.linhaDaTela(3).getStyleClass().stream()
                .anyMatch(c -> c.startsWith("estado-"))));
    }

    @Test
    void mensagemDeParadaIgualAAtual() throws Exception {
        PreencherStep etapa = nova();
        atualizar(etapa, linhas(Situacao.OK, Situacao.PAROU, Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE),
                "Dados Básicos", "ER0001 algo", false);
        assertEquals("PAROU: Dados Básicos  O SIAFI respondeu: ER0001 algo\n"
                + "Nada foi repetido. Confira a tela do SIAFI antes de qualquer outra ação.",
                FxTeste.naThread(() -> etapa.rotuloParada().getText()));
        assertTrue(FxTeste.naThread(() -> etapa.rotuloParada().isVisible()));
    }

    @Test
    void semParadaOAvisoFicaEscondido() throws Exception {
        PreencherStep etapa = nova();
        atualizar(etapa, linhas(Situacao.OK, Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE,
                Situacao.PENDENTE), "", "", false);
        assertFalse(FxTeste.naThread(() -> etapa.rotuloParada().isVisible()));
    }

    @Test
    void mensagemDeParadaLongaQuebraLinhaESemMarcacao() throws Exception {
        PreencherStep etapa = nova();
        String resposta = "<b>x</b> " + "palavra ".repeat(80);
        atualizar(etapa, linhas(Situacao.PAROU, Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE,
                Situacao.PENDENTE), "Copiar de", resposta, false);
        Label parada = FxTeste.naThread(etapa::rotuloParada);
        assertTrue(FxTeste.naThread(parada::isWrapText));
        assertTrue(FxTeste.naThread(parada::getText).contains("<b>x</b> palavra palavra"));
        assertTrue(FxTeste.naThread(() -> parada.getStyleClass().contains("texto-parada")));
    }

    @Test
    void mensagemFinalDeConclusao() throws Exception {
        PreencherStep etapa = nova();
        atualizar(etapa, linhas(Situacao.OK, Situacao.OK, Situacao.OK, Situacao.OK, Situacao.OK), "", "", true);
        assertEquals("PAROU AQUI. Confira a tela e clique você mesmo em Verificar Consistência e Registrar.",
                FxTeste.naThread(() -> etapa.rotuloConclusao().getText()));
        assertTrue(FxTeste.naThread(() -> etapa.rotuloConclusao().isVisible()));
        atualizar(etapa, linhas(Situacao.OK, Situacao.PENDENTE, Situacao.PENDENTE, Situacao.PENDENTE,
                Situacao.PENDENTE), "", "", false);
        assertFalse(FxTeste.naThread(() -> etapa.rotuloConclusao().isVisible()));
    }

    @Test
    void detalhesAcrescentamELimpam() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> { etapa.acrescentar("linha 1"); etapa.acrescentar("linha 2"); return null; });
        assertEquals("linha 1\nlinha 2\n", FxTeste.naThread(() -> etapa.detalhes().getText()));
        FxTeste.naThread(() -> { etapa.limparDetalhes(); return null; });
        assertEquals("", FxTeste.naThread(() -> etapa.detalhes().getText()));
    }

    private static ResultadoTela basicos(boolean comAviso) {
        List<Conferencia> itens = new java.util.ArrayList<>(List.of(
                new Conferencia("Credor", "11222333000181", "11222333000181", Nivel.OK),
                new Conferencia("Número Doc. Origem (NF 5070)", "NF.5070.ACME", "NF.5070.ACME", Nivel.OK),
                new Conferencia("Vencimento", "20/10/2026", "20/10/2026", Nivel.OK)));
        if (comAviso) {
            itens.add(new Conferencia("Observação", "sem XX", "contém XX (modelo da SALC): confira o texto", Nivel.AVISO));
        }
        return new ResultadoTela("Dados Básicos", itens);
    }

    @Test
    void telaSemAvisoFicaFechadaMostraAContagemEAbreAoClicar() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrarTela(basicos(false)); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.corpoDaTela(1).isVisible()), "sem aviso, começa fechada");
        assertFalse(FxTeste.naThread(() -> etapa.placar().isVisible()));
        FxTeste.naThread(() -> { etapa.linhaDaTela(1).getOnMouseClicked()
                .handle(null); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.corpoDaTela(1).isVisible()), "clicar no cabeçalho abre");
        String texto = FxTeste.naThread(() -> FxTeste.textos(etapa.corpoDaTela(1)));
        assertTrue(texto.contains("Número Doc. Origem (NF 5070)") && texto.contains("NF.5070.ACME"), texto);
        assertTrue(texto.contains("OK"), texto);
        FxTeste.naThread(() -> { etapa.linhaDaTela(1).getOnMouseClicked().handle(null); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.corpoDaTela(1).isVisible()), "clicar de novo fecha");
    }

    @Test
    void telaComAvisoAbreSozinhaEOPlacarContaOsAvisos() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrarTela(basicos(true)); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.corpoDaTela(1).isVisible()), "com aviso, abre sozinha");
        String texto = FxTeste.naThread(() -> FxTeste.textos(etapa.corpoDaTela(1)));
        assertTrue(texto.contains("AVISO") && texto.contains("esperado sem XX"), texto);
        assertTrue(FxTeste.naThread(() -> etapa.placar().isVisible()));
        assertEquals("1 aviso em 1 tela: as telas com aviso estão abertas abaixo. Confira antes de registrar.",
                FxTeste.naThread(() -> etapa.placar().getText()));
    }

    @Test
    void limparDetalhesFechaTudoEApagaOPlacar() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrarTela(basicos(true)); etapa.acrescentar("x"); return null; });
        FxTeste.naThread(() -> { etapa.limparDetalhes(); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.corpoDaTela(1).isVisible()));
        assertTrue(FxTeste.naThread(() -> etapa.corpoDaTela(1).getChildren().isEmpty()));
        assertFalse(FxTeste.naThread(() -> etapa.placar().isVisible()));
        assertEquals("", FxTeste.naThread(() -> etapa.detalhes().getText()));
    }

    @Test
    void telaDesconhecidaEIgnorada() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrarTela(new ResultadoTela("Outra", List.of())); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.placar().isVisible()));
    }

    @Test
    void capturaDoAndamentoComAviso() throws Exception {
        PreencherStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.setPrefWidth(900);
            etapa.setPrefHeight(700);
            etapa.mostrarTela(new ResultadoTela("Copiar de", List.of(
                    new Conferencia("Tipo de Documento", "NP", "NP", Nivel.OK),
                    new Conferencia("UG Emitente (Copiar de)", "", "160777", Nivel.INFO),
                    new Conferencia("DH de origem", "000555", "000555", Nivel.OK))));
            etapa.mostrarTela(basicos(true));
            etapa.mostrarTela(new ResultadoTela("Principal Com Orçamento", List.of(
                    new Conferencia("Situação", "", "DSP001 - SERVICO", Nivel.INFO),
                    new Conferencia("Tem Contrato?", "NÃO", "NÃO", Nivel.OK),
                    new Conferencia("Conta a pagar", "2.1.3.1.1.04.00", "2.1.3.1.1.04.00", Nivel.OK))));
            etapa.mostrarTela(new ResultadoTela("Dados de Pagamento", List.of(
                    new Conferencia("Data de pagamento", "20/10/2026", "21/10/2026 (diferente do vencimento)",
                            Nivel.AVISO),
                    new Conferencia("Valor do favorecido", "1.500,00", "1.500,00", Nivel.OK))));
            etapa.atualizar(linhas(Situacao.OK, Situacao.AVISO, Situacao.OK, Situacao.AVISO, Situacao.PENDENTE),
                    "", "", false);
            return null;
        });
        java.nio.file.Path png = java.nio.file.Path.of("target", "visual", "preencher-avisos.png");
        FxTeste.capturar(etapa, png);
        assertTrue(java.nio.file.Files.size(png) > 0);
    }
}
