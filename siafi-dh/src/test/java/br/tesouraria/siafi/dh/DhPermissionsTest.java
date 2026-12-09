package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DhPermissionsTest {
    @Test
    void permissoesDhTemOsMesmosConjuntosDeAntes() {
        Permissions p = DhPermissions.padrao();
        assertTrue(p.cliques().contains("menu.botao_ir"));
        assertEquals("COPIAR DE", p.cliquesEscrita().get("incdh.botao_copiar_de"));
        assertTrue(p.transacoes().containsAll(Set.of("conne", "condh", "incdh")));
        assertEquals(3, p.transacoes().size());
    }

    /** "Retornar ao SIAFI" é só dos Impostos: o Navegador da DH não fecha abas (a DH exige aba única e para). */
    @Test
    void aDhNaoPodeFecharAbasAlheias() {
        Permissions p = DhPermissions.padrao();
        assertFalse(p.operacoes().contains(Permissions.FECHAR_ABAS_ALHEIAS));
        assertTrue(p.operacoes().isEmpty());
        br.tesouraria.siafi.core.navegacao.PaginasFalsas chrome = new br.tesouraria.siafi.core.navegacao.PaginasFalsas();
        var siafi = chrome.abrir("https://siafi.tesouro.gov.br/siafi2026/principal.jsf");
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        var nav = new br.tesouraria.siafi.core.navegacao.Navegador(siafi.pagina, br.tesouraria.siafi.core.seletores.Seletores.padrao(),
                new br.tesouraria.siafi.core.navegacao.GuardaDialogos(), java.time.Duration.ofSeconds(1), p);
        assertThrows(IllegalArgumentException.class, nav::fecharAbasAlheias);
        assertEquals(2, chrome.abertas());
    }

    /** Nem sem a aba do SIAFI: a DH não fecha abas nem leva aba nenhuma ao login. */
    @Test
    void aDhNaoPodeAbrirOSiafiSemAbaDoSiafi() {
        Permissions p = DhPermissions.padrao();
        assertFalse(p.operacoes().contains(Permissions.ABRIR_SIAFI));
        br.tesouraria.siafi.core.navegacao.PaginasFalsas chrome = new br.tesouraria.siafi.core.navegacao.PaginasFalsas();
        var receita = chrome.abrir("https://servicos.receitafederal.gov.br/");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        chrome.abrir("https://www.gov.br/dctfweb");
        var nav = new br.tesouraria.siafi.core.navegacao.Navegador(receita.pagina, br.tesouraria.siafi.core.seletores.Seletores.padrao(),
                new br.tesouraria.siafi.core.navegacao.GuardaDialogos(), java.time.Duration.ofSeconds(1), p);
        assertThrows(IllegalArgumentException.class, nav::fecharAbasAlheias);
        assertEquals(3, chrome.abertas());
        assertTrue(receita.navegadaPara.isEmpty());
    }

    /** Fase C: a Conferir da Liquidação pode trocar a UG (só com a confirmação do usuário), com o rótulo esperado. */
    @Test
    void dhTemATrocaDeUgComRotuloEsperado() {
        Permissions p = DhPermissions.padrao();
        assertEquals("CONFIRMAR ALTERACAO", p.cliquesEscrita().get("trocaug.confirmar"));
        assertTrue(p.cliques().containsAll(Permissions.TROCAR_UG_CLIQUES));
        assertTrue(p.listasEscrita().contains("trocaug.select"));
        // continua sem as operações sobre o Chrome (fechar abas, abrir o SIAFI)
        assertTrue(p.operacoes().isEmpty());
    }

    /** Aba Dedução (Não Optante): cada clique de escrita tem o trecho de rótulo esperado, normalizado. */
    @Test
    void deducaoTemOsCliquesComRotuloEsperado() {
        Permissions p = DhPermissions.padrao();
        assertEquals("DEDUCAO", p.cliquesEscrita().get("incdh.deducao.aba"));
        assertEquals("CALCULAR", p.cliquesEscrita().get("incdh.deducao.popup_calcular"));
        assertEquals("CONFIRMAR", p.cliquesEscrita().get("incdh.deducao.popup_confirmar"));
        assertEquals("CONFIRMAR", p.cliquesEscrita().get("incdh.deducao.linha_confirmar"));
        assertEquals("CONFIRMAR", p.cliquesEscrita().get("incdh.deducao.painel_confirmar"));
        assertEquals("PRE-DOC", p.cliquesEscrita().get("incdh.deducao.botao_predoc"));
        // o botão % não tem texto: a chave fixa o id, e o trecho vazio não impede a checagem de proibidos
        assertEquals("", p.cliquesEscrita().get("incdh.deducao.abrir_calculo"));
    }

    @Test
    void deducaoTemOsCamposDeEscritaEOsDeLeitura() {
        Permissions p = DhPermissions.padrao();
        assertTrue(p.camposEscrita().containsAll(Set.of("incdh.deducao.codigo", "incdh.deducao.natureza",
                "incdh.deducao.data_vencimento", "incdh.deducao.data_pagamento", "incdh.deducao.recolhedor",
                "incdh.deducao.base", "incdh.deducao.popup_percentual")));
    }

    /** Nenhum seletor da aba Dedução aponta para o que a ferramenta nunca clica (Verificar, Rascunho, Registrar...). */
    @Test
    void deducaoNaoAlcancaOsBotoesProibidos() {
        Permissions p = DhPermissions.padrao();
        Seletores seletores = Seletores.padrao();
        Set<String> chaves = new java.util.HashSet<>();
        p.cliques().stream().filter(c -> c.startsWith("incdh.deducao.")).forEach(chaves::add);
        chaves.addAll(p.cliquesEscrita().keySet().stream().filter(c -> c.startsWith("incdh.deducao.")).toList());
        chaves.addAll(p.camposEscrita().stream().filter(c -> c.startsWith("incdh.deducao.")).toList());
        assertFalse(chaves.isEmpty());
        List<String> proibidos = List.of("btnVerificarConsistencia", "salvarRascunho", "btnRegistrar",
                "listaDeducao_painel_cancelar", "deducao_tabela_recolhimentos_painel_limpar", "modal_limpar",
                "btnExcluirAcrescimos", "Excluir", "Descartar");
        for (String chave : chaves) {
            String seletor = seletores.get(chave);
            for (String proibido : proibidos) {
                assertFalse(seletor.contains(proibido), chave + " alcança " + proibido);
            }
        }
        // e nenhuma chave de escrita da Dedução tem rótulo proibido
        for (String rotulo : p.cliquesEscrita().entrySet().stream()
                .filter(e -> e.getKey().startsWith("incdh.deducao.")).map(java.util.Map.Entry::getValue).toList()) {
            for (String proibido : List.of("VERIFICAR", "SALVAR", "REGISTRAR", "EXCLUIR", "DESCARTAR", "ALTERAR", "CANCELAR")) {
                assertFalse(rotulo.contains(proibido), rotulo);
            }
        }
    }

    /** Pré-Doc da Dedução e troca de tipo de OB (Não Optante): cada clique novo tem o rótulo esperado, normalizado. */
    @Test
    void predocDaDeducaoETipoDeObTemOsCliquesComRotuloEsperado() {
        Permissions p = DhPermissions.padrao();
        assertEquals("CONFIRMAR", p.cliquesEscrita().get("incdh.predoc_deducao.confirmar"));
        assertEquals("CONFIRMAR", p.cliquesEscrita().get("incdh.predoc.tipo_ob_confirmar"));
    }

    @Test
    void predocDaDeducaoETipoDeObTemOsCamposDeEscrita() {
        Permissions p = DhPermissions.padrao();
        assertTrue(p.camposEscrita().containsAll(Set.of("incdh.predoc_deducao.periodo", "incdh.predoc_deducao.observacao")));
        assertTrue(p.listasEscrita().containsAll(Set.of("incdh.predoc_deducao.recurso", "incdh.predoc.tipo_ob")));
    }

    /** Nenhuma chave nova alcança Excluir Pré-Doc, Retornar nem Registrar, e nenhum rótulo novo é proibido. */
    @Test
    void predocDaDeducaoETipoDeObNaoAlcancamOsBotoesProibidos() {
        Permissions p = DhPermissions.padrao();
        Seletores seletores = Seletores.padrao();
        List<String> chaves = List.of("incdh.predoc_deducao.confirmar", "incdh.predoc.tipo_ob_confirmar",
                "incdh.predoc.tipo_ob", "incdh.predoc_deducao.recurso", "incdh.predoc_deducao.periodo",
                "incdh.predoc_deducao.observacao");
        for (String chave : chaves) {
            String seletor = seletores.get(chave);
            assertFalse(seletor.contains("btnExcluirPredoc"), chave);
            assertFalse(seletor.contains("btnRetornar"), chave);
            assertFalse(seletor.contains("btnRegistrar"), chave);
            assertFalse(seletor.contains("Rascunho"), chave);
        }
        for (String chave : List.of("incdh.predoc_deducao.confirmar", "incdh.predoc.tipo_ob_confirmar")) {
            String rotulo = p.cliquesEscrita().get(chave);
            for (String proibido : List.of("VERIFICAR", "SALVAR", "REGISTRAR", "EXCLUIR", "DESCARTAR", "ALTERAR", "CANCELAR")) {
                assertFalse(rotulo.contains(proibido), chave);
            }
        }
    }
}
