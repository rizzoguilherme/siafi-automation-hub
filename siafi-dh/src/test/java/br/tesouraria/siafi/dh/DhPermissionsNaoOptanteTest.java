package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.seletores.Seletores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Os cliques novos do Não Optante (edição do Recolhedor e Incluir do pagamento) e a proibição de Alterar Selecionados. */
class DhPermissionsNaoOptanteTest {
    @Test
    void recolhedorTextoEIncluirTemRotuloEsperado() {
        Permissions p = DhPermissions.padrao();
        assertEquals("", p.cliquesEscrita().get("incdh.deducao.recolhedor_texto"));
        assertEquals("INCLUIR", p.cliquesEscrita().get("incdh.deducao.recolhedor_incluir"));
        assertEquals("INCLUIR", p.cliquesEscrita().get("incdh.pagamento.incluir"));
    }

    @Test
    void nenhumClicoDeEscritaPermitidoTemRotuloDeAlterarOuExcluir() {
        Permissions p = DhPermissions.padrao();
        assertTrue(p.cliquesEscrita().values().stream().noneMatch(v -> v.contains("ALTERAR") || v.contains("EXCLUIR")));
        assertFalse(p.cliques().stream().anyMatch(c -> c.contains("alterar")));
    }

    @Test
    void novosSeletoresNaoApontamParaAlterarNemExcluir() {
        Seletores seletores = Seletores.padrao();
        for (String chave : new String[] {"incdh.deducao.recolhedor_texto", "incdh.deducao.recolhedor_incluir",
                "incdh.pagamento.incluir"}) {
            String seletor = seletores.get(chave);
            assertFalse(seletor.contains("alterar"), chave);
            assertFalse(seletor.contains("limpar"), chave);
            assertFalse(seletor.contains("Excluir"), chave);
        }
    }
}
