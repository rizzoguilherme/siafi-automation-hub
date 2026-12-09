package br.tesouraria.siafi.app.ui.lancadas;

import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CatalogoNpTabelaTest {
    private static NpCatalogada np(String ug, String numero, ClassificacaoNp c) {
        return new NpCatalogada(ug, numero, "11222333000181", "Realizado", "10,00", "0,00", "0,00", c, false,
                "OBS", "DSP001", 1, "2026NE000001", "21", LocalDateTime.of(2026, 10, 19, 15, 30));
    }

    @Test
    void mostraAColunaOptanteFiltraPorUnidadeEOptanteESomaPorUnidade() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX indisponível neste ambiente");
        FxTeste.naThread(() -> {
            CatalogoNpTabela t = new CatalogoNpTabela();
            t.mostrar(List.of(np("160001", "2026NP000020", ClassificacaoNp.OPTANTE),
                    np("160001", "2026NP000010", ClassificacaoNp.NAO_OPTANTE),
                    np("167002", "2026NP000005", ClassificacaoNp.SEM_MARCA)), Map.of("160001", "Matriz"));

            assertEquals(3, t.tabela().getItems().size());
            assertEquals("Optante", t.tabela().getColumns().get(3).getText());
            assertEquals("Sim", t.tabela().getColumns().get(3).getCellData(0));
            assertEquals("Não", t.tabela().getColumns().get(3).getCellData(1));
            assertEquals("Matriz (160001)", t.tabela().getColumns().get(0).getCellData(0));
            assertEquals("UG 167002", t.tabela().getColumns().get(0).getCellData(2));
            assertEquals("11.222.333/0001-81", t.tabela().getColumns().get(2).getCellData(0));
            assertTrue(t.totais().getText().contains("Matriz (160001): 2 nota(s) de pagamento (1 Optante, 1 Não Optante,"
                    + " 0 sem marca)"), t.totais().getText());

            t.filtroOptante().setValue("Sim");
            t.filtroOptante().getOnAction().handle(null);
            assertEquals(List.of("2026NP000020"), t.tabela().getItems().stream().map(NpCatalogada::np).toList());

            t.filtroOptante().setValue(CatalogoNpTabela.TODAS);
            t.filtroUnidade().setValue("UG 167002");
            t.filtroUnidade().getOnAction().handle(null);
            assertEquals(List.of("2026NP000005"), t.tabela().getItems().stream().map(NpCatalogada::np).toList());
            return null;
        });
    }

    @Test
    void catalogoVazioDizComoEncher() throws Exception {
        assumeTrue(FxTeste.disponivel(), "JavaFX indisponível neste ambiente");
        FxTeste.naThread(() -> {
            CatalogoNpTabela t = new CatalogoNpTabela();
            t.mostrar(List.of(), Map.of());
            assertTrue(t.totais().getText().contains("Atualizar catálogo de NPs"), t.totais().getText());
            return null;
        });
    }
}
