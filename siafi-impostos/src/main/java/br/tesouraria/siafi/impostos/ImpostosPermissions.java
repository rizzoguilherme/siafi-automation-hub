package br.tesouraria.siafi.impostos;

import br.tesouraria.siafi.core.navegacao.Permissions;

import java.util.Map;
import java.util.Set;

/**
 * O que a automação de Impostos pode fazer no SIAFI. {@link #padrao()}: só leitura e navegação (GERCOMP e Documento
 * Hábil), sem escrita além da troca de UG do SIAFI (Fase C, só com a confirmação do usuário). {@link #darf()}: a NP de recolhimento da DARF (CONDH e incdh até o
 * Pré-Doc). Em nenhum perfil entram Verificar Consistência, Salvar Rascunho, Registrar nem Descartar.
 */
public final class ImpostosPermissions {
    private ImpostosPermissions() {}

    public static Permissions padrao() {
        return PADRAO;
    }

    /**
     * O que a NP de recolhimento da DARF pode fazer no SIAFI: ler o CONDH do credor de origem e preencher o incdh (Copiar
     * de, Dados Básicos, Principal Sem Orçamento, Dados de Pagamento e Pré-Doc de DARF), parando antes de qualquer
     * verificação, rascunho ou registro. Cada clique de escrita traz o trecho esperado do rótulo (já normalizado): se o
     * SIAFI mudar e o seletor passar a apontar para outro botão, o Navegador recusa. Nunca entram aqui Verificar
     * Consistência, Salvar Rascunho, Registrar, Descartar, trocar o tipo de DARF nem excluir ou retornar do Pré-Doc.
     */
    public static Permissions darf() {
        return DARF;
    }

    /**
     * "Retornar ao SIAFI" do cartão 4: fechar as outras abas do Chrome da ferramenta e voltar à do SIAFI (decisão de
     * 15/10/2026) e, se não há aba do SIAFI, levar a aba que fica ao endereço fixo de login (teste real de 15/10/2026).
     * Nos dois perfis; a DH não tem. Repetido em TelasImpostosTeste (siafi-core).
     */
    private static final Set<String> OPERACOES = Set.of(Permissions.FECHAR_ABAS_ALHEIAS, Permissions.ABRIR_SIAFI);

    private static final Set<String> CLIQUES = Set.of(
            "menu.botao_ir",
            "gercomp.botao_pesquisar", "gercomp.link_np", "gercomp.pagina_primeira", "gercomp.pagina_proxima",
            "documento_habil.aba_deducao", "documento_habil.botao_retornar",
            "documento_habil.predoc.botao", "documento_habil.predoc.retornar");
    private static final Set<String> CAMPOS = Set.of(
            "menu.comando",
            "gercomp.data_pagamento_de", "gercomp.data_pagamento_ate",
            "gercomp.data_vencimento_de", "gercomp.data_vencimento_ate");
    private static final Set<String> LISTAS = Set.of(
            "gercomp.combo_status", "gercomp.combo_tipoCompromisso", "gercomp.combo_agrupamento");

    private static final Set<String> DARF_CLIQUES = Set.of(
            "menu.botao_ir", "condh.filtro.localizar_por_filtros", "condh.filtro.botao_pesquisar",
            "condh.filtro.realizado", "condh.lista.pagina_botao");
    private static final Set<String> DARF_CAMPOS = Set.of(
            "menu.comando", "condh.filtro.credor", "condh.filtro.tipo_dh", "condh.filtro.ano_dh",
            "condh.lista.pagina_input");
    private static final Map<String, String> DARF_CLIQUES_ESCRITA = Map.ofEntries(
            // Copiar de e Dados Básicos (os mesmos controles da DH, com os mesmos rótulos).
            Map.entry("incdh.botao_copiar_de", "COPIAR DE"),
            Map.entry("incdh.copiar_de.botao_confirmar", "CONFIRMAR"),
            Map.entry("incdh.basicos.botao_incluir_origem", "INCLUIR"),
            Map.entry("incdh.basicos.origem.botao_confirmar", "CONFIRMAR"),
            Map.entry("incdh.basicos.botao_confirmar", "CONFIRMAR DADOS BASICOS"),
            // Principal Sem Orçamento: a aba, Limpar Tela (e o Confirmar da advertência), o Confirmar da situação,
            // Incluir (próximo item) e o Confirmar de cada item. Nunca o Descartar da lista.
            Map.entry("pso.aba", "PRINCIPAL SEM ORCAMENTO"),
            Map.entry("pso.limpar_tela", "LIMPAR TELA"),
            Map.entry("pso.limpar_tela_confirmar", "CONFIRMAR"),
            Map.entry("pso.situacao_confirmar", "CONFIRMAR"),
            Map.entry("pso.item_incluir", "INCLUIR"),
            Map.entry("pso.confirmar", "CONFIRMAR"),
            // Dados de Pagamento e Pré-Doc de DARF: só o Confirmar do recolhimento, o botão que abre o Pré-Doc e o
            // Confirmar do próprio Pré-Doc.
            Map.entry("incdh.pagamento.aba", "DADOS DE PAGAMENTO"),
            Map.entry("incdh_darf.recolhimento.botao_confirmar", "CONFIRMAR"),
            Map.entry("predoc_darf.botao_abrir", "PRE-DOC"),
            Map.entry("predoc_darf.confirmar", "CONFIRMAR"));
    private static final Set<String> DARF_CAMPOS_ESCRITA = Set.of(
            "incdh.tipo_documento", "incdh.copiar_de.ano", "incdh.copiar_de.numero_dh",
            "incdh.basicos.origem.data_emissao", "incdh.basicos.origem.numero", "incdh.basicos.origem.valor",
            "incdh.basicos.vencimento", "incdh.basicos.ateste", "incdh.basicos.observacao",
            "incdh_darf.recolhimento.recolhedor", "incdh_darf.recolhimento.base", "incdh_darf.recolhimento.valor",
            "pso.situacao_input", "pso.item.fonte_recurso", "pso.item.codigo_darf", "pso.item.valor",
            "predoc_darf.processo", "predoc_darf.periodo", "predoc_darf.observacao", "predoc_darf.barras");
    private static final Set<String> DARF_LISTAS_ESCRITA = Set.of("pso.item.categoria_gasto", "predoc_darf.recurso");
    // Sem transações: o comando (condh, incdh) é digitado no campo do menu e o botão Ir é clicado, sem Navegador.irPara.
    private static final Permissions DARF = new Permissions(DARF_CLIQUES, DARF_CAMPOS, Set.of(), Set.of(),
            DARF_CLIQUES_ESCRITA, DARF_CAMPOS_ESCRITA, DARF_LISTAS_ESCRITA, OPERACOES).comTrocaDeUg();

    // Sem transações: GercompPage.irPara digita o comando e clica em menu.botao_ir, sem Navegador.irPara.
    private static final Permissions PADRAO = new Permissions(CLIQUES, CAMPOS, LISTAS, Set.of(),
            Map.of(), Set.of(), Set.of(), OPERACOES).comTrocaDeUg();
}
