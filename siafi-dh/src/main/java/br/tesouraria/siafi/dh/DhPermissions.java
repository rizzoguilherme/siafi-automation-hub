package br.tesouraria.siafi.dh;

import br.tesouraria.siafi.core.navegacao.Permissions;

import java.util.Map;
import java.util.Set;

/** O que a automação de DH NP Optante pode fazer no SIAFI (conne, condh e incdh). */
public final class DhPermissions {
    private DhPermissions() {}

    public static Permissions padrao() {
        return PADRAO;
    }

    private static final Set<String> CLIQUES = Set.of(
            "menu.botao_ir",
            "conne.botao_total_subelemento",
            "conne.subelemento_botao_n",
            "conne.subelemento_seta_n",
            "conne.filtro.botao_pesquisar",
            "conne.lista.numero",
            "condh.filtro.localizar_contendo_documento",
            "condh.filtro.localizar_por_filtros",
            "condh.filtro.botao_pesquisar",
            "condh.lista.link_detalhe",
            "condh.lista.pagina_botao",
            "condh.filtro.realizado",
            "condh.detalhe.aba_principal",
            "condh.detalhe.aba_deducao",
            "condh.detalhe.botao_retornar");
    private static final Set<String> CAMPOS = Set.of(
            "menu.comando", "conne.filtro.ano", "conne.filtro.numero", "condh.filtro.ano", "condh.filtro.numero",
            "condh.filtro.credor", "condh.filtro.tipo_dh", "condh.filtro.ano_dh", "condh.filtro.numero_dh",
            "condh.lista.pagina_input");
    private static final Set<String> LISTAS = Set.of("condh.filtro.tipo");
    private static final Set<String> TRANSACOES = Set.of("conne", "condh", "incdh");

    private static final Permissions PADRAO = new Permissions(CLIQUES, CAMPOS, LISTAS, TRANSACOES,
Map.ofEntries(
                    // Copiar de e Dados Básicos. Os trechos são do rótulo normalizado e o mais estrito possível.
                    Map.entry("incdh.botao_copiar_de", "COPIAR DE"),
                    Map.entry("incdh.copiar_de.botao_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.basicos.botao_incluir_origem", "INCLUIR"),
                    Map.entry("incdh.basicos.origem.botao_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.basicos.botao_confirmar", "CONFIRMAR DADOS BASICOS"),
                    // Principal Com Orçamento: a aba (clicada aqui, não na tela anterior) e o Confirmar do item.
                    // Nunca o Descartar (lista_PCO_painel_cancelar) nem os outros botões da tela.
                    Map.entry("incdh.principal.aba", "PRINCIPAL COM ORCAMENTO"),
                    Map.entry("incdh.principal.botao_confirmar", "CONFIRMAR"),
                    // Divisão do valor: o Incluir da lista, só depois do Confirmar da linha anterior.
                    Map.entry("incdh.principal.botao_incluir", "INCLUIR"),
                    // Troca de situação: Limpar Tela, o Confirmar da advertência AT0004 e o Confirmar ao lado do
                    // campo de situação. Nunca o Retornar nem o Incluir Outra Situação.
                    Map.entry("incdh.principal.situacao_limpar", "LIMPAR TELA"),
                    Map.entry("incdh.principal.limpar_tela_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.principal.situacao_confirmar", "CONFIRMAR"),
                    // Dados de Pagamento e Pré-Doc. No Pré-Doc só o Confirmar do próprio Pré-Doc (btnConfirmarPredoc) e o
                    // Confirmar do aviso da troca de tipo de OB (btnConfirmarTrocaTipoOB, só para OB Crédito). Nunca o de
                    // excluir o Pré-Doc (btnExcluirPredocConfirmar).
                    Map.entry("incdh.pagamento.aba", "DADOS DE PAGAMENTO"),
                    Map.entry("incdh.pagamento.botao_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.pagamento.botao_predoc", "PRE-DOC"),
                    Map.entry("incdh.predoc.botao_confirmar", "CONFIRMAR"),
                    // Incluir do pagamento: só quando a lista de Dados de Pagamento não tem favorecido (Não Optante).
                    Map.entry("incdh.pagamento.incluir", "INCLUIR"),
                    // Aba Dedução (Não Optante). Só estes cliques: nunca o Descartar do painel, o Excluir Selecionados,
                    // modal_limpar_* nem btnExcluirAcrescimos. O botão % não tem texto: a chave fixa o id, e o trecho vazio
                    // só dispensa a conferência do rótulo (as proibições de rótulo valem sempre).
                    Map.entry("incdh.deducao.aba", "DEDUCAO"),
                    Map.entry("incdh.deducao.abrir_calculo", ""),
                    Map.entry("incdh.deducao.popup_calcular", "CALCULAR"),
                    Map.entry("incdh.deducao.popup_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.deducao.linha_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.deducao.painel_confirmar", "CONFIRMAR"),
                    Map.entry("incdh.deducao.botao_predoc", "PRE-DOC"),
                    // Edição do Recolhedor: clicar no texto copiado (rótulo vazio: é só o CNPJ) e o Incluir da lista de
                    // recolhedores (só se a lista não tem linha). Nunca Alterar Selecionados.
                    Map.entry("incdh.deducao.recolhedor_texto", ""),
                    Map.entry("incdh.deducao.recolhedor_incluir", "INCLUIR"),
                    // Pré-Doc da Dedução (Recurso 3) e a troca de tipo de OB do Pré-Doc. Só os Confirmar.
                    Map.entry("incdh.predoc_deducao.confirmar", "CONFIRMAR"),
                    Map.entry("incdh.predoc.tipo_ob_confirmar", "CONFIRMAR"),
                    // Aba Detacustos (serviço): a aba e o Confirmar (✔, sem texto: a chave fixa o aria-label) da linha.
                    // Nunca o Descartar, o Incluir Detalhamento nem o Informar por Centro de Custo.
                    Map.entry("incdh.detacustos.aba", "DETACUSTOS"),
                    Map.entry("incdh.detacustos.linha_confirmar", "")),
            Set.of("incdh.tipo_documento", "incdh.copiar_de.ano", "incdh.copiar_de.numero_dh",
                    "incdh.basicos.credor", "incdh.pagamento.favorecido", "incdh.basicos.origem.emitente", "incdh.basicos.origem.data_emissao",
                    "incdh.basicos.origem.numero", "incdh.basicos.origem.valor",
                    "incdh.basicos.vencimento", "incdh.basicos.ateste", "incdh.basicos.observacao",
                    "incdh.principal.valor_total", "incdh.pagamento.valor_favorecido", "incdh.predoc.observacao",
                    "incdh.principal.ne", "incdh.principal.subelemento",
                    "incdh.principal.conta_estoque", "incdh.principal.conta_a_pagar", "incdh.principal.situacao_input",
                    "incdh.deducao.codigo", "incdh.deducao.natureza", "incdh.deducao.data_vencimento",
                    "incdh.deducao.data_pagamento", "incdh.deducao.recolhedor", "incdh.deducao.base",
                    "incdh.deducao.popup_percentual",
                    "incdh.predoc_deducao.periodo", "incdh.predoc_deducao.observacao"),
            Set.of("incdh.principal.liquidado_lista", "incdh.predoc_deducao.recurso", "incdh.predoc.tipo_ob")
).comTrocaDeUg(); // Fase C: a Conferir pode trocar a UG do SIAFI, só com a confirmação do usuário
}
