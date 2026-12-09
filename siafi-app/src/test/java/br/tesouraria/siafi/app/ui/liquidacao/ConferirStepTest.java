package br.tesouraria.siafi.app.ui.liquidacao;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ConferirStepTest {
    private static ConferirStep nova() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(ConferirStep::new);
    }

    private static Resumo resumo(boolean outroCredor) {
        PedidoDh p = new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("1500.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
        return new Resumo(p, TipoDespesa.SERVICO, false, outroCredor, List.of());
    }

    @Test
    void aoVivoAcrescentaELimpar() throws Exception {
        ConferirStep etapa = nova();
        FxTeste.naThread(() -> { etapa.aoVivo("lendo conne"); etapa.aoVivo("lendo condh"); return null; });
        assertEquals("lendo conne\nlendo condh\n", FxTeste.naThread(() -> etapa.texto().getText()));
        FxTeste.naThread(() -> { etapa.limpar(); return null; });
        assertEquals("", FxTeste.naThread(() -> etapa.texto().getText()));
    }

    private static String todoOTexto(ConferirStep etapa) throws Exception {
        return FxTeste.naThread(() -> FxTeste.textos(etapa.conteudo()));
    }

    @Test
    void semAvisosAFaixaDizQueEstaTudoCertoEOPedidoApareceEmGrade() throws Exception {
        ConferirStep etapa = nova();
        Resumo r = resumo(false);
        FxTeste.naThread(() -> { etapa.mostrar(r, List.of("linha")); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.faixa().getText()).startsWith("Tudo certo para preencher"));
        assertTrue(FxTeste.naThread(() -> etapa.faixa().getStyleClass().contains("faixa-ok")));
        String texto = todoOTexto(etapa);
        for (String esperado : new String[] {"Nota de empenho", "2026NE000333", "Tipo de despesa", "Soma das notas fiscais", "R$ 1.500,00",
                "Vencimento", "13/10/2026", "Ateste", "06/10/2026", "Número Doc. Origem", "Observação"}) {
            assertTrue(texto.contains(esperado), "faltou '" + esperado + "' em: " + texto);
        }
        assertFalse(FxTeste.naThread(() -> etapa.avisoOutroCredor().isVisible()));
        assertEquals("linha\n", FxTeste.naThread(() -> etapa.texto().getText()), "a leitura bruta fica nos detalhes");
        assertFalse(FxTeste.naThread(() -> etapa.detalhes().isExpanded()), "recolhida quando o resumo está pronto");
    }

    @Test
    void cadaAvisoViraUmCartaoComTituloEAFaixaContaOsAvisos() throws Exception {
        ConferirStep etapa = nova();
        PedidoDh p = resumo(false).pedido();
        Resumo r = new Resumo(p, TipoDespesa.SERVICO, false, false, List.of(
                "NF 5070 (emitida em 01/10/2026) já foi lançada em 13/10/2026 (DH preenchida, NP ainda não informada).",
                "A DH 2026NP000100 foi recusada: tem Dedução."));
        FxTeste.naThread(() -> { etapa.mostrar(r, List.of()); return null; });
        assertEquals("2 avisos: leia antes de preencher.", FxTeste.naThread(() -> etapa.faixa().getText()));
        assertTrue(FxTeste.naThread(() -> etapa.faixa().getStyleClass().contains("faixa-aviso")));
        long cartoes = FxTeste.naThread(() -> etapa.conteudo().getChildren().stream()
                .filter(n -> n.getStyleClass().contains("cartao-aviso")).count());
        assertEquals(2, cartoes);
        String texto = todoOTexto(etapa);
        assertTrue(texto.contains("NF já lançada"), texto);
        assertTrue(texto.contains("já foi lançada em 13/10/2026"), texto);
        assertTrue(texto.contains("Atenção"), texto);
        assertTrue(texto.contains("foi recusada: tem Dedução."), texto);
    }

    @Test
    void umAvisoUsaOSingularEOutroCredorContaComoAviso() throws Exception {
        ConferirStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrar(resumo(true), List.of()); return null; });
        assertEquals("1 aviso: leia antes de preencher.", FxTeste.naThread(() -> etapa.faixa().getText()));
    }

    @Test
    void aoVivoMostraAFaixaDeLeituraELimparVolta() throws Exception {
        ConferirStep etapa = nova();
        FxTeste.naThread(() -> { etapa.aoVivo("lendo conne"); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.faixa().getText()).startsWith("Lendo o SIAFI"));
        assertTrue(FxTeste.naThread(() -> etapa.detalhes().isExpanded()));
        FxTeste.naThread(() -> { etapa.limpar(); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.faixa().isVisible()));
    }

    @Test
    void capturaDoResumoComAvisos() throws Exception {
        ConferirStep etapa = nova();
        PedidoDh p = resumo(false).pedido();
        Resumo r = new Resumo(p, TipoDespesa.SERVICO, false, false, List.of(
                "NF 5070 (emitida em 01/10/2026) já foi lançada em 13/10/2026 (DH preenchida, NP ainda não informada).",
                "NF 5071 (emitida em 02/10/2026) já foi lançada em 10/10/2026 (DH registrada, NP 2026NP000555)."));
        FxTeste.naThread(() -> {
            etapa.setPrefWidth(900);
            etapa.setPrefHeight(640);
            etapa.mostrar(r, List.of("Tamanho máximo do apelido para estas NFs: 12 caracteres.", "Lendo a 2026NE000333 no CONNE..."));
            return null;
        });
        java.nio.file.Path png = java.nio.file.Path.of("target", "visual", "conferir-avisos.png");
        FxTeste.capturar(etapa, png);
        assertTrue(java.nio.file.Files.size(png) > 0);
    }

    @Test
    void outroCredorFicaEmDestaque() throws Exception {
        ConferirStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrar(resumo(true), List.of()); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.avisoOutroCredor().isVisible()));
        FxTeste.naThread(() -> { etapa.limpar(); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.avisoOutroCredor().isVisible()));
    }

    @Test
    void leituraBrutaQuebraLinhaENaoEditavel() throws Exception {
        ConferirStep etapa = nova();
        assertTrue(FxTeste.naThread(() -> etapa.texto().isWrapText()));
        assertFalse(FxTeste.naThread(() -> etapa.texto().isEditable()));
    }


    private static String dinheiro(java.math.BigDecimal valor) {
        return new java.text.DecimalFormat("#,##0.00",
                java.text.DecimalFormatSymbols.getInstance(new java.util.Locale("pt", "BR"))).format(valor);
    }

    private static Resumo resumoNaoOptante() {
        PedidoDh p = new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("1500.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6),
                new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", "17001"));
        return new Resumo(p, TipoDespesa.CONSUMO, false, false, List.of());
    }

    @Test
    void naoOptanteMostraValorDaReceitaELiquido() throws Exception {
        ConferirStep etapa = nova();
        Resumo r = resumoNaoOptante();
        FxTeste.naThread(() -> { etapa.mostrar(r, List.of()); return null; });
        String textos = todoOTexto(etapa);
        assertTrue(textos.contains("Valor da Receita | R$ " + dinheiro(r.valorDaReceita())), textos);
        assertTrue(textos.contains("Valor líquido | R$ " + dinheiro(r.liquido())), textos);
    }

    @Test
    void optanteNaoMostraValorDaReceitaNemLiquido() throws Exception {
        ConferirStep etapa = nova();
        FxTeste.naThread(() -> { etapa.mostrar(resumo(false), List.of()); return null; });
        String textos = todoOTexto(etapa);
        assertFalse(textos.contains("Valor da Receita"), textos);
        assertFalse(textos.contains("Valor líquido"), textos);
    }
}
