package br.tesouraria.siafi.core.telas;

import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.seletores.Seletores;

import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Apoio dos testes das telas GERCOMP e Documento Hábil: as permissões (só leitura e navegação) que a
 * ImpostosPermissions da Task 1.4 deve conter e os seletores padrão como Properties (para páginas sintéticas).
 */
final class TelasImpostosTeste {
    private TelasImpostosTeste() {}

    static final Set<String> CLIQUES = Set.of(
            "menu.botao_ir",
            "gercomp.botao_pesquisar", "gercomp.link_np", "gercomp.pagina_primeira", "gercomp.pagina_proxima",
            "documento_habil.aba_deducao", "documento_habil.botao_retornar",
            "documento_habil.predoc.botao", "documento_habil.predoc.retornar");
    static final Set<String> CAMPOS = Set.of(
            "menu.comando",
            "gercomp.data_pagamento_de", "gercomp.data_pagamento_ate",
            "gercomp.data_vencimento_de", "gercomp.data_vencimento_ate");
    static final Set<String> LISTAS = Set.of(
            "gercomp.combo_status", "gercomp.combo_tipoCompromisso", "gercomp.combo_agrupamento");

    /** "Retornar ao SIAFI" (cartão 4): nos dois perfis, como em ImpostosPermissions. */
    static final Set<String> OPERACOES = Set.of(Permissions.FECHAR_ABAS_ALHEIAS, Permissions.ABRIR_SIAFI);

    static Permissions permissoes() {
        return new Permissions(CLIQUES, CAMPOS, LISTAS, Set.of(), Map.of(), Set.of(), Set.of(), OPERACOES).comTrocaDeUg();
    }

    // ---- NP de recolhimento da DARF (Tasks 4.3 a 4.5): o que a ImpostosPermissions.darf() deve conter ----

    static final Set<String> DARF_CLIQUES = Set.of(
            "menu.botao_ir", "condh.filtro.localizar_por_filtros", "condh.filtro.botao_pesquisar",
            "condh.filtro.realizado", "condh.lista.pagina_botao");
    static final Set<String> DARF_CAMPOS = Set.of(
            "menu.comando", "condh.filtro.credor", "condh.filtro.tipo_dh", "condh.filtro.ano_dh",
            "condh.lista.pagina_input");
    static final Map<String, String> DARF_CLIQUES_ESCRITA = Map.ofEntries(
            Map.entry("incdh.botao_copiar_de", "COPIAR DE"),
            Map.entry("incdh.copiar_de.botao_confirmar", "CONFIRMAR"),
            Map.entry("incdh.basicos.botao_incluir_origem", "INCLUIR"),
            Map.entry("incdh.basicos.origem.botao_confirmar", "CONFIRMAR"),
            Map.entry("incdh.basicos.botao_confirmar", "CONFIRMAR DADOS BASICOS"),
            Map.entry("incdh.pagamento.aba", "DADOS DE PAGAMENTO"),
            Map.entry("incdh_darf.recolhimento.botao_confirmar", "CONFIRMAR"),
            Map.entry("pso.aba", "PRINCIPAL SEM ORCAMENTO"),
            Map.entry("pso.limpar_tela", "LIMPAR TELA"),
            Map.entry("pso.limpar_tela_confirmar", "CONFIRMAR"),
            Map.entry("pso.situacao_confirmar", "CONFIRMAR"),
            Map.entry("pso.item_incluir", "INCLUIR"),
            Map.entry("pso.confirmar", "CONFIRMAR"),
            Map.entry("predoc_darf.botao_abrir", "PRE-DOC"),
            Map.entry("predoc_darf.confirmar", "CONFIRMAR"));
    static final Set<String> DARF_CAMPOS_ESCRITA = Set.of(
            "incdh.tipo_documento", "incdh.copiar_de.ano", "incdh.copiar_de.numero_dh",
            "incdh.basicos.origem.data_emissao", "incdh.basicos.origem.numero", "incdh.basicos.origem.valor",
            "incdh.basicos.vencimento", "incdh.basicos.ateste", "incdh.basicos.observacao",
            "incdh_darf.recolhimento.recolhedor", "incdh_darf.recolhimento.base", "incdh_darf.recolhimento.valor",
            "pso.situacao_input", "pso.item.fonte_recurso", "pso.item.codigo_darf", "pso.item.valor",
            "predoc_darf.processo", "predoc_darf.periodo", "predoc_darf.observacao", "predoc_darf.barras");
    static final Set<String> DARF_LISTAS_ESCRITA = Set.of("pso.item.categoria_gasto", "predoc_darf.recurso");

    /** As permissões da NP de recolhimento da DARF (o mesmo conteúdo de ImpostosPermissions.darf()). */
    static Permissions permissoesDarf() {
        return new Permissions(DARF_CLIQUES, DARF_CAMPOS, Set.of(), Set.of(), DARF_CLIQUES_ESCRITA,
                DARF_CAMPOS_ESCRITA, DARF_LISTAS_ESCRITA, OPERACOES).comTrocaDeUg();
    }

    static Properties seletoresPadrao() {
        Seletores padrao = Seletores.padrao();
        Properties p = new Properties();
        for (String chave : padrao.chaves()) {
            p.setProperty(chave, padrao.get(chave));
        }
        return p;
    }
}
