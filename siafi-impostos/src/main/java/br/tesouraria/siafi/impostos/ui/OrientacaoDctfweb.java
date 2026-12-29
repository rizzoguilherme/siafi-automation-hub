package br.tesouraria.siafi.impostos.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Cartão 3 (DCTFWeb): só orientação. A ferramenta não opera a Receita além do R-4020 e não clica em nada no
 * navegador; o usuário faz os passos, baixa o PDF da guia e o informa aqui ou no cartão 4 (decisão de 15/10/2026: o
 * PDF é opcional neste cartão). O texto dos passos é o da seção 1 de
 * {@code docs/superpowers/specs/2026-10-13-darf-impostos-fase3-design.md}.
 */
public final class OrientacaoDctfweb {
    private static final List<String> PASSOS = List.of(
            "Página inicial da Receita Federal, pesquisar dctfweb, abrir o primeiro resultado.",
            "Conferir se Débito apurado bate com o total da planilha.",
            "Editar; Expandir/Contrair duas vezes; conferir os valores (ex.: 6147-06 PRODUTOS-RETIDO POR ORGAO PUBLICO).",
            "Se conferir: Voltar, Transmitir Declaração, Transmitir sem efetuar vinculações.",
            "Baixar o PDF da guia de pagamento e informar o caminho (aqui ou no cartão 4).");

    /** Do segundo pagamento do mês em diante: a declaração do mês já foi transmitida e paga em parte. */
    private static final List<String> PASSOS_DA_RETIFICADORA = List.of(
            "No EFD-Reinf, fechar de novo o período (R-4099) já com os novos beneficiários; se ele estava fechado, reabrir "
                    + "antes. Isso gera a DCTFWeb retificadora.",
            "Na DCTFWeb do mesmo mês: se estiver Ativa, Retificar e depois Editar; se já estiver Em andamento, direto em "
                    + "Editar.",
            "Conferir se Débito apurado bate com o total do mês inteiro (o que já foi pago mais o novo), não só com a "
                    + "planilha nova.",
            "Em Créditos Vinculáveis, Pagamento: Importar da RFB a DARF já paga (ou informar o número dela) e Aplicar "
                    + "Vinculação Automática.",
            "Conferir se o Saldo a Pagar é só a diferença nova. Se for o mês inteiro, não transmitir: a DARF anterior não "
                    + "foi abatida.",
            "Transmitir, assinar e baixar o PDF da nova guia de pagamento; informar o caminho (aqui ou no cartão 4).");

    private OrientacaoDctfweb() { }

    public static List<String> passos() { return PASSOS; }

    /** Os passos do pagamento {@code numero} do mês: o segundo em diante é uma retificadora. */
    public static List<String> passos(int numero) { return numero > 1 ? PASSOS_DA_RETIFICADORA : PASSOS; }

    /**
     * "Pronto" vale com todos os passos marcados. O PDF é opcional (o cartão 4 também o pede); se foi escolhido, o
     * arquivo precisa existir.
     */
    public static boolean podeConcluir(List<Boolean> marcados, Path pdf) { return podeConcluir(1, marcados, pdf); }

    /** Como acima, com os passos do pagamento {@code numero} do mês. */
    public static boolean podeConcluir(int numero, List<Boolean> marcados, Path pdf) {
        return marcados.size() == passos(numero).size() && marcados.stream().allMatch(Boolean::booleanValue)
                && (pdf == null || Files.isRegularFile(pdf));
    }

    /**
     * Fecha o cartão e, se veio um PDF, grava-o no estado. Sem PDF, a guia já informada (no cartão 4 ou num Pronto
     * anterior) continua valendo. Não usa o navegador. Se a condição não vale, lança {@link IllegalArgumentException}
     * e nada muda.
     */
    public static void concluir(EstadoImpostos estado, List<Boolean> marcados, Path pdf) {
        if (!podeConcluir(estado.numeroPagamento(), marcados, pdf)) {
            throw new IllegalArgumentException(
                    "Marque todos os passos. O PDF da guia é opcional aqui, mas, se informado, o arquivo precisa existir.");
        }
        if (estado.situacao(Fase.DCTFWEB) == Situacao.CONCLUIDO) estado.refazer(Fase.DCTFWEB);
        estado.iniciar(Fase.DCTFWEB);
        if (pdf != null) estado.guiaPdf(pdf);
        estado.concluir(Fase.DCTFWEB);
    }
}
