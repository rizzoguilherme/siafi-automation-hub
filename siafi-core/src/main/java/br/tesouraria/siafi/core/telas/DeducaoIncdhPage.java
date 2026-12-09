package br.tesouraria.siafi.core.telas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Aba Dedução do incdh (Não Optante, material): a linha de recolhimento copiada da origem (UG pagadora, Código, Natureza,
 * Recolhedor), o popup de cálculo da receita e o Pré-Doc da dedução. Neutra: não conhece nenhuma automação. Chaves de
 * seletor em incdh_deducao.properties.
 *
 * <p>Os únicos cliques desta tela são a aba, o texto do Recolhedor e o Incluir da lista de recolhedores (só para pôr a linha
 * em edição), o botão % (abre o popup), Calcular, os três Confirmar (popup, linha e painel) e o Pré-Doc da dedução. Nunca Verificar Consistência, Salvar Rascunho, Registrar, Descartar, Excluir Selecionados nem
 * btnExcluirAcrescimos. A ferramenta não confirma o popup sozinha: quem chama confere a Receita antes.
 */
public final class DeducaoIncdhPage {
    private static final String TELA = "incdh (Dedução)";
    private static final Pattern CODIGO = Pattern.compile("\\d{4}");
    private static final Pattern NATUREZA = Pattern.compile("\\d{5}");
    private static final Pattern CNPJ = Pattern.compile("\\d{11}|\\d{14}");
    private static final Pattern PERCENTUAL = Pattern.compile("\\d{1,2},\\d{1,2}");

    /**
     * A aba Dedução como a tela a mostra depois da cópia. {@code linhasDeRecolhedor} é sempre 1 quando {@link #ler()}
     * devolve (com outro número ele para); o Recolhedor é o da única linha.
     */
    public record CamposDeducao(String ugPagadora, String codigo, String natureza, int linhasDeRecolhedor, String recolhedor) {}

    private final Navegador navegador;

    public DeducaoIncdhPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** Clica na aba Dedução (se ainda não está aberta) e espera o painel. Se o SIAFI responder com aviso, para. */
    public void abrirAba() {
        if (!navegador.existe("incdh.deducao.aba_ja_aberta")) {
            new IncdhPage(navegador).abrirAba("incdh.deducao.aba", "incdh.deducao.painel",
                    "o painel da aba Dedução não abriu");
            return;
        }
        if (!navegador.aguardarResultado("incdh.deducao.painel")) {
            throw parou("abrir a aba Dedução", "O painel da Dedução não apareceu");
        }
    }

    /**
     * Lê a aba Dedução copiada (só leitura). Para se não houver exatamente uma linha de Recolhedor: a ferramenta não
     * adivinha qual linha conferir.
     */
    public CamposDeducao ler() {
        String passo = "ler a aba Dedução copiada";
        String ug = navegador.valor("incdh.deducao.ug_pagadora").strip();
        String codigo = navegador.valor("incdh.deducao.codigo").strip();
        String natureza = navegador.valor("incdh.deducao.natureza").strip();
        // A linha copiada vem em texto ou, como no SIAFI real, já aberta para edição (campo): as duas contam como uma linha.
        int emTexto = navegador.contar("incdh.deducao.recolhedor_lido");
        int emEdicao = navegador.contar("incdh.deducao.recolhedor");
        int linhas = emTexto + emEdicao;
        if (linhas != 1) {
            throw parou(passo, "Esperava uma linha de Recolhedor na Dedução; achei " + linhas);
        }
        String recolhedor = (emTexto == 1 ? navegador.texto("incdh.deducao.recolhedor_lido")
                : navegador.valor("incdh.deducao.recolhedor")).strip();
        return new CamposDeducao(ug, codigo, natureza, linhas, recolhedor);
    }

    /** Código de Recolhimento (4 dígitos), digitado e relido. */
    public void digitarCodigo(String codigo) {
        if (!CODIGO.matcher(codigo).matches()) {
            throw new IllegalArgumentException("Código de Recolhimento deve ter 4 dígitos");
        }
        navegador.preencherConferindo("incdh.deducao.codigo", codigo, true, contexto("digitar o Código de Recolhimento"));
    }

    /** Natureza de Rendimento (5 dígitos), digitada e relida. */
    public void digitarNatureza(String natureza) {
        if (!NATUREZA.matcher(natureza).matches()) {
            throw new IllegalArgumentException("Natureza de Rendimento deve ter 5 dígitos");
        }
        navegador.preencherConferindo("incdh.deducao.natureza", natureza, true, contexto("digitar a Natureza de Rendimento"));
    }

    /** Data de Vencimento e de Pagamento da dedução (quem chama passa as duas datas, que são iguais), relidas. */
    public void digitarDatas(LocalDate vencimento, LocalDate pagamento) {
        navegador.preencherConferindo("incdh.deducao.data_vencimento", AcoesDeTela.data(vencimento), true,
                contexto("digitar a Data de Vencimento da dedução"));
        navegador.preencherConferindo("incdh.deducao.data_pagamento", AcoesDeTela.data(pagamento), true,
                contexto("digitar a Data de Pagamento da dedução"));
    }

    /**
     * Coloca a linha de Recolhedor em edição e digita Recolhedor = CNPJ do credor e Base de Cálculo = {@code base} (soma
     * das NFs), relidos. Decisão de 22/10/2026: se o campo já está aberto, usa; senão, se a lista não tem linha, clica
     * Incluir; se tem uma linha copiada, clica no texto do Recolhedor. Confere que o campo abriu (senão para). Nunca
     * clica em Alterar Selecionados.
     */
    public void editarRecolhedor(String cnpj, BigDecimal base) {
        if (!CNPJ.matcher(cnpj).matches()) {
            throw new IllegalArgumentException("CPF/CNPJ do Recolhedor deve ter 11 ou 14 dígitos");
        }
        if (base.signum() <= 0) {
            throw new IllegalArgumentException("A Base de Cálculo do Recolhedor deve ser maior que zero");
        }
        String passo = "editar a linha do Recolhedor";
        int emEdicao = navegador.contar("incdh.deducao.recolhedor");
        if (emEdicao > 1) {
            throw parou(passo, "Achei " + emEdicao + " campos de Recolhedor em edição; esperava 1");
        }
        if (emEdicao == 0) {
            int copiadas = navegador.contar("incdh.deducao.recolhedor_texto");
            if (copiadas == 0) {
                AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.recolhedor_incluir");
            } else if (copiadas == 1) {
                AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.recolhedor_texto");
            } else {
                throw parou(passo, "Esperava uma linha de Recolhedor na Dedução; achei " + copiadas);
            }
            if (!navegador.aguardarVisivel("incdh.deducao.recolhedor")) {
                throw parou(passo, "O campo do Recolhedor não entrou em edição depois do clique");
            }
        }
        navegador.preencherConferindo("incdh.deducao.recolhedor", cnpj, true, contexto("preencher o Recolhedor"));
        navegador.preencherConferindo("incdh.deducao.base", AcoesDeTela.reais(centavosDe(base)), true,
                contexto("preencher a Base de Cálculo"));
    }

    /**
     * Abre o popup de cálculo (botão %), confere que a base do popup é a da linha, digita o percentual (conferido como
     * número: o SIAFI pode mostrar "2,20" para "2,2"), clica em Calcular, espera e devolve a Receita que o popup mostra.
     * Não confirma o popup: quem chama confere o valor com a soma dos tributos e chama {@link #confirmarCalculo()}.
     *
     * @param percentual um dos percentuais aceitos (ex.: {@code 2,2}), já normalizado
     */
    public BigDecimal calcularReceita(String percentual) {
        if (!PERCENTUAL.matcher(percentual).matches()) {
            throw new IllegalArgumentException("Percentual em formato inesperado (use vírgula, ex.: 2,2)");
        }
        String passo = "calcular a Receita";
        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.abrir_calculo");
        if (!navegador.aguardarVisivel("incdh.deducao.popup_percentual")) {
            throw parou(passo, "O popup de cálculo da receita não abriu");
        }
        long baseLinha = AcoesDeTela.centavos(TELA, passo, navegador.valor("incdh.deducao.base"));
        long basePopup = AcoesDeTela.centavos(TELA, passo, navegador.valor("incdh.deducao.popup_base"));
        if (basePopup != baseLinha) {
            throw new ParadaNoSiafiException(TELA + " (" + passo + "): a base de cálculo do popup não é a da linha de "
                    + "Recolhedor.", "popup: " + AcoesDeTela.reais(basePopup) + " | linha: " + AcoesDeTela.reais(baseLinha));
        }

        // Máscara de valor com duas casas: digita só os dígitos ("2,2" vira 220 e o campo mostra "2,20").
        navegador.digitar("incdh.deducao.popup_percentual", digitosDoPercentual(percentual));
        navegador.sairDoCampo("incdh.deducao.popup_percentual");
        String lido = navegador.valor("incdh.deducao.popup_percentual").strip();
        if (!mesmoPercentual(lido, percentual)) {
            throw new ParadaNoSiafiException(TELA + " (" + passo + "): o percentual no popup não ficou com o valor digitado.",
                    "digitado: " + percentual + " | lido: " + lido);
        }

        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.popup_calcular");
        long receita = AcoesDeTela.centavos(TELA, passo, navegador.texto("incdh.deducao.popup_receita").strip());
        return BigDecimal.valueOf(receita, 2);
    }

    /** Valor da Receita da linha de recolhimento (campo em edição, só lido). Vale depois do Confirmar do popup. */
    public BigDecimal lerValorReceitaDaLinha() {
        long centavos = AcoesDeTela.centavos(TELA, "ler o Valor da Receita da linha",
                navegador.valor("incdh.deducao.valor_receita_linha"));
        return BigDecimal.valueOf(centavos, 2);
    }

    /** Confirmar do popup de cálculo, depois que quem chama conferiu a Receita. */
    public void confirmarCalculo() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.popup_confirmar");
    }

    /** Confirmar da linha de recolhimento. */
    public void confirmarLinha() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.linha_confirmar");
    }

    /** Confirmar do painel da aba Dedução. */
    public void confirmarPainel() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.painel_confirmar");
    }

    /** Clica no Pré-Doc da dedução (só habilita depois dos dois Confirmar). Quem chama lê o Pré-Doc. */
    public void abrirPredocDaDeducao() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.deducao.botao_predoc");
    }

    /** "2,2" vira "220"; "1,24" vira "124" (duas casas, sem a vírgula). */
    static String digitosDoPercentual(String percentual) {
        String[] partes = percentual.split(",");
        String casas = partes.length > 1 ? partes[1] : "";
        return partes[0] + (casas + "00").substring(0, 2);
    }

    private static boolean mesmoPercentual(String lido, String digitado) {
        try {
            return new BigDecimal(lido.replace(',', '.')).compareTo(new BigDecimal(digitado.replace(',', '.'))) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Reais em centavos (sem mais de duas casas). */
    private static long centavosDe(BigDecimal valor) {
        try {
            return valor.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Valor com mais de duas casas decimais");
        }
    }

    private static String contexto(String passo) {
        return TELA + " (" + passo + ")";
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return AcoesDeTela.parou(TELA, passo, mensagem);
    }
}
