package br.tesouraria.siafi.impostos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.Permissions;

class ImpostosPermissionsTest {
    private final Permissions p = ImpostosPermissions.padrao();

    @Test
    void nenhumaEscritaNoSiafi() {
        // Fase C: a única escrita do perfil padrão é a troca de UG do SIAFI (só com a confirmação do usuário).
        assertEquals(Permissions.TROCAR_UG_CLIQUES_ESCRITA, p.cliquesEscrita(), "só a troca de UG");
        assertTrue(p.camposEscrita().isEmpty(), "sem campos de escrita");
        assertEquals(Permissions.TROCAR_UG_LISTAS_ESCRITA, p.listasEscrita(), "só a lista da troca de UG");
        assertTrue(p.transacoes().isEmpty());
        for (String chave : p.cliques()) {
            String c = chave.toLowerCase();
            assertFalse(c.contains("verificar") || c.contains("rascunho") || c.contains("registrar")
                    || c.contains("cancelar") || c.contains("descartar") || c.contains("confirmar"), chave);
        }
    }

    @Test
    void sodaLeituraENavegacaoDoGercompEDoDocumentoHabil() {
        Set<String> esperados = new java.util.HashSet<>(Set.of("menu.botao_ir", "gercomp.botao_pesquisar",
                "gercomp.link_np", "gercomp.pagina_primeira", "gercomp.pagina_proxima", "documento_habil.aba_deducao",
                "documento_habil.botao_retornar", "documento_habil.predoc.botao", "documento_habil.predoc.retornar"));
        esperados.addAll(Permissions.TROCAR_UG_CLIQUES); // navegação do menu Configurar Acesso > Trocar UG
        assertEquals(esperados, p.cliques());
        assertEquals(Set.of("menu.comando", "gercomp.data_pagamento_de", "gercomp.data_pagamento_ate",
                "gercomp.data_vencimento_de", "gercomp.data_vencimento_ate"), p.campos());
        assertEquals(Set.of("gercomp.combo_status", "gercomp.combo_tipoCompromisso", "gercomp.combo_agrupamento"),
                p.listas());
    }

    @Test
    void darfCliquesDeEscritaSoComRotuloEsperadoENenhumProibido() {
        Permissions d = ImpostosPermissions.darf();
        assertEquals(15 + Permissions.TROCAR_UG_CLIQUES_ESCRITA.size(), d.cliquesEscrita().size());
        assertEquals("PRE-DOC", d.cliquesEscrita().get("predoc_darf.botao_abrir"));
        assertEquals("CONFIRMAR", d.cliquesEscrita().get("predoc_darf.confirmar"));
        assertEquals("CONFIRMAR DADOS BASICOS", d.cliquesEscrita().get("incdh.basicos.botao_confirmar"));
        java.util.List<String> proibidos = java.util.List.of("verificar", "rascunho", "registrar", "cancelar",
                "descartar", "excluir", "retornar", "troca", "btnregistrar");
        for (String chave : java.util.stream.Stream.of(d.cliques(), d.cliquesEscrita().keySet(), d.campos(),
                d.camposEscrita(), d.listasEscrita()).flatMap(Set::stream)
                .filter(c -> !c.startsWith("trocaug.")).toList()) { // "troca" aqui é o tipo de DARF; a UG tem teste próprio
            for (String proibido : proibidos) {
                assertFalse(chave.toLowerCase().contains(proibido), chave);
            }
        }
        for (String rotulo : d.cliquesEscrita().values()) {
            for (String proibido : java.util.List.of("VERIFICAR", "RASCUNHO", "REGISTRAR", "DESCARTAR", "CANCELAR",
                    "EXCLUIR", "RETORNAR", "TROCAR")) {
                assertFalse(rotulo.contains(proibido), rotulo);
            }
        }
        // Ler o CONDH e digitar comandos é navegação; nenhuma transação por Navegador.irPara.
        assertTrue(d.transacoes().isEmpty());
        assertTrue(d.cliques().contains("condh.filtro.botao_pesquisar"));
        assertTrue(d.campos().contains("condh.filtro.credor"));
    }

    @Test
    void padraoContinuaSemEscritaDepoisDeAcrescentarOPerfilDarf() {
        assertEquals(Permissions.TROCAR_UG_CLIQUES_ESCRITA, ImpostosPermissions.padrao().cliquesEscrita());
        assertTrue(ImpostosPermissions.padrao().camposEscrita().isEmpty());
    }

    /** Fase C: os dois perfis dos Impostos podem trocar a UG, e só com o rótulo "Confirmar Alteração". */
    @Test
    void ambosOsPerfisTemATrocaDeUgComRotuloEsperado() {
        for (Permissions perfil : java.util.List.of(ImpostosPermissions.padrao(), ImpostosPermissions.darf())) {
            assertEquals("CONFIRMAR ALTERACAO", perfil.cliquesEscrita().get("trocaug.confirmar"));
            assertTrue(perfil.cliques().containsAll(Permissions.TROCAR_UG_CLIQUES));
            assertTrue(perfil.listasEscrita().contains("trocaug.select"));
        }
        for (String rotulo : Permissions.TROCAR_UG_CLIQUES_ESCRITA.values()) {
            for (String proibido : java.util.List.of("VERIFICAR", "RASCUNHO", "REGISTRAR", "DESCARTAR", "CANCELAR",
                    "EXCLUIR")) {
                assertFalse(rotulo.contains(proibido), rotulo);
            }
        }
    }

    /**
     * "Retornar ao SIAFI" (cartão 4): as únicas operações de navegador dos Impostos, nos dois perfis: fechar as abas
     * alheias e, sem aba do SIAFI, abrir o endereço fixo de login.
     */
    @Test
    void osDoisPerfisPodemFecharAsAbasAlheiasEAbrirOSiafiEMaisNenhumaOperacao() {
        Set<String> esperadas = Set.of(Permissions.FECHAR_ABAS_ALHEIAS, Permissions.ABRIR_SIAFI);
        assertEquals(esperadas, ImpostosPermissions.padrao().operacoes());
        assertEquals(esperadas, ImpostosPermissions.darf().operacoes());
        assertEquals("navegador.fechar_abas_alheias", Permissions.FECHAR_ABAS_ALHEIAS);
        assertEquals("navegador.abrir_siafi", Permissions.ABRIR_SIAFI);
    }
}
