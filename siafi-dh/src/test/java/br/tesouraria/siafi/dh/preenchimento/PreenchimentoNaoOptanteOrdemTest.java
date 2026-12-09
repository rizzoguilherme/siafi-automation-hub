package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.GuardaDialogos;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.PaginasFalsas;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Ordem dos passos do preenchimento (sem Chrome): o Optante segue exatamente a ordem de antes e nenhum passo da Dedução
 * entra nele; o Não Optante faz Dedução e Pré-Doc da Dedução antes do pagamento.
 */
class PreenchimentoNaoOptanteOrdemTest {
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("240.00")));

    private static PedidoDh pedido(DadosDeducao deducao) {
        return new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", "11222333000181", "ACME",
                "DESCRICAO DA NE", "17", NFS, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 10, 7), deducao);
    }

    /** Navegador sobre uma aba falsa: a ordem é montada sem tocar na página. */
    private static Navegador navegador() {
        PaginasFalsas chrome = new PaginasFalsas();
        var siafi = chrome.abrir("https://siafi.tesouro.gov.br/siafi2026/principal.jsf");
        return new Navegador(siafi.pagina, Seletores.padrao(), new GuardaDialogos(), Duration.ofSeconds(1),
                DhPermissions.padrao());
    }

    @Test
    void ordemDoNaoOptante() {
        PreenchimentoDhService servico = new PreenchimentoDhService(navegador(),
                pedido(new DadosDeducao("2,2", "6147", "17001")));
        assertEquals(List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento", "Dedução", "Pré-Doc da Dedução",
                "Dados de Pagamento", "Pré-Doc"), servico.nomesDosPassos());
    }

    @Test
    void ordemDoNaoOptanteDeServicoTemODetacustosDepoisDoPrincipal() {
        PreenchimentoDhService servico = new PreenchimentoDhService(navegador(),
                pedido(new DadosDeducao("2,2", "6147", "17001")), TipoDespesa.SERVICO, true);
        assertEquals(List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento", "Detacustos", "Dedução",
                "Pré-Doc da Dedução", "Dados de Pagamento", "Pré-Doc"), servico.nomesDosPassos());
    }

    @Test
    void ordemDaOptanteNaoMudou() {
        PreenchimentoDhService servico = new PreenchimentoDhService(navegador(), pedido(null));
        List<String> nomes = servico.nomesDosPassos();
        assertEquals(List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento", "Dados de Pagamento", "Pré-Doc"),
                nomes);
        assertFalse(nomes.stream().anyMatch(n -> n.contains("Dedução")), nomes.toString());
    }
}
