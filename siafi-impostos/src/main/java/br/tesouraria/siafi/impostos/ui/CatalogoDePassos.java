package br.tesouraria.siafi.impostos.ui;

import java.util.List;

/** Lista fixa de passos de cada cartão, todos PENDENTE. O cartão 3 (DCTFWeb) é manual: não tem passos de fluxo. */
public final class CatalogoDePassos {
    private CatalogoDePassos() { }

    public static List<Passo> de(Fase f) {
        return switch (f) {
            case PLANILHA -> List.of(
                    p("ug", "Conferir a unidade gestora do SIAFI", false),
                    p("ler", "Ler a planilha", false),
                    p("gercomp", "Abrir o GERCOMP e pesquisar", false),
                    p("nps", "Ler cada nota de pagamento", false),
                    p("comparar", "Comparar com a planilha", false),
                    p("gravar", "Gravar o arquivo conferido", false));
            case REINF -> List.of(
                    p("login", "Conferir o login na Receita", false),
                    p("captcha", "Resolver o captcha", true),
                    p("representar", "Representar o CNPJ da unidade", false),
                    p("abrir", "Abrir o EFD-Reinf", false),
                    p("serpro", "Abrir o SERPRO", true),
                    // os três últimos se repetem a cada beneficiário
                    p("preencher", "Preencher naturezas e detalhamentos", false),
                    p("enviar", "Enviar no Reinf (Concluir e enviar)", true),
                    p("totalizador", "Conferir o totalizador", false));
            case DCTFWEB -> List.of();
            case GUIA_NP -> List.of(
                    p("guia", "Ler e conferir o PDF da DARF", false),
                    p("ug", "Conferir a unidade gestora do SIAFI", false),
                    p("origem", "Escolher a nota de pagamento de origem", true),
                    p("copiar", "Copiar a nota de pagamento", false),
                    p("basicos", "Dados Básicos", false),
                    p("pso", "Principal Sem Orçamento", false),
                    p("pagamento", "Dados de Pagamento", false),
                    p("predoc", "Pré-Doc", false),
                    p("registrar", "Conferir e registrar", true));
        };
    }

    private static Passo p(String id, String titulo, boolean seu) {
        return new Passo(id, titulo, EstadoPasso.PENDENTE, "", seu);
    }
}
