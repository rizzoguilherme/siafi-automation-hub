package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.calendario.FeriadosAusentesException;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.DeducaoIncdhPage;
import br.tesouraria.siafi.core.telas.PredocDeducaoIncdhPage;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.dh.deducao.DatasDeducao;
import br.tesouraria.siafi.dh.deducao.ObservacaoDeducao;
import br.tesouraria.siafi.dh.deducao.TributosDeducao;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.AVISO;
import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.INFO;
import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.OK;

/**
 * Passos da dedução do Não Optante: a aba Dedução (Código, Natureza, Recolhedor, datas, Valor da Receita e os dois
 * Confirmar) e o Pré-Doc da Dedução (DARF, Recurso 3). Cada leitura depois de uma correção é relida; o que estava
 * diferente do pedido é corrigido e avisado. Para, sem confirmar nada, se a receita do SIAFI não bate com a soma dos
 * tributos. Nunca clica em Verificar Consistência, Salvar Rascunho ou Registrar (a página não tem essas chaves).
 */
public final class PreenchimentoDeducao {
    private static final String TELA = "Dedução";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat REAIS = new DecimalFormat("#,##0.00",
            DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));

    private final Navegador navegador;
    private final PedidoDh pedido;
    private final Feriados feriados;
    private final LocalDate emissaoContabil;
    private BigDecimal receitaConfirmada;
    private final DeducaoIncdhPage aba;
    private final PredocDeducaoIncdhPage predoc;

    public PreenchimentoDeducao(Navegador navegador, PedidoDh pedido, Feriados feriados, LocalDate emissaoContabil) {
        if (!pedido.naoOptante()) {
            throw new IllegalArgumentException("A dedução só existe no pedido Não Optante.");
        }
        this.navegador = navegador;
        this.pedido = pedido;
        this.feriados = feriados;
        this.emissaoContabil = emissaoContabil;
        this.aba = new DeducaoIncdhPage(navegador);
        this.predoc = new PredocDeducaoIncdhPage(navegador);
    }

    /**
     * Aba Dedução: lê a copiada, corrige e confere Código e Natureza, digita as datas (dia 20 do mês seguinte, pelo
     * feriado), põe o Recolhedor em edição com a soma das NFs como base, confere a Receita com a soma dos tributos e só
     * então confirma a linha e o painel. Não abre o Pré-Doc.
     */
    public ResultadoTela preencherDeducao() {
        List<Conferencia> itens = new ArrayList<>();
        DadosDeducao dados = pedido.deducao();
        aba.abrirAba();
        DeducaoIncdhPage.CamposDeducao copiada = aba.ler();
        itens.add(new Conferencia("UG Pagadora (Dedução)", "", copiada.ugPagadora(), INFO));

        String codigo = dados.codigoDaOrigem() ? lidoDaOrigem("Código de Recolhimento", copiada.codigo(), "\\d{4}", 4, itens)
                : dados.codigo();
        if (!dados.codigoDaOrigem()) {
            if (copiada.codigo().equals(codigo)) {
                itens.add(new Conferencia("Código de Recolhimento", codigo, copiada.codigo(), OK));
            } else {
                aba.digitarCodigo(codigo);
                conferirRelido("Código de Recolhimento", codigo, aba.ler().codigo());
                itens.add(new Conferencia("Código de Recolhimento", codigo,
                        "corrigido (estava " + copiada.codigo() + ")", AVISO));
            }
        }

        String natureza = dados.naturezaDaOrigem()
                ? lidoDaOrigem("Natureza de Rendimento", copiada.natureza(), "\\d{5}", 5, itens) : dados.natureza();
        if (!dados.naturezaDaOrigem()) {
            if (copiada.natureza().equals(natureza)) {
                itens.add(new Conferencia("Natureza de Rendimento", natureza, copiada.natureza(), OK));
            } else {
                aba.digitarNatureza(natureza);
                conferirRelido("Natureza de Rendimento", natureza, aba.ler().natureza());
                itens.add(new Conferencia("Natureza de Rendimento", natureza,
                        "corrigida (estava " + copiada.natureza() + ")", AVISO));
            }
        }

        LocalDate vencimento = dados.vencimento() != null ? dados.vencimento() : vencimentoDaDeducao();
        LocalDate pagamento = dados.pagamento() != null ? dados.pagamento() : vencimento;
        aba.digitarDatas(vencimento, pagamento);
        itens.add(new Conferencia("Vencimento da dedução", DATA.format(vencimento), DATA.format(vencimento), OK));
        itens.add(new Conferencia("Pagamento da dedução", DATA.format(pagamento), DATA.format(pagamento), OK));

        // A linha do Recolhedor entra em edição aqui (clica no texto ou em Incluir) e recebe o CNPJ e a base.
        boolean recolhedorDiferente = !copiada.recolhedor().equals(pedido.cnpj());
        aba.editarRecolhedor(pedido.cnpj(), pedido.total());
        itens.add(new Conferencia("Recolhedor", "CNPJ do credor do pedido",
                recolhedorDiferente ? "corrigido (o copiado era outro CNPJ)" : "CNPJ do credor do pedido",
                recolhedorDiferente ? AVISO : OK));

        // A Observação da DARF do Pré-Doc da Dedução: se não couber, para já aqui, antes de confirmar nada.
        observacaoDaDarf();

        BigDecimal receitaDoPedido = pedido.valorDaReceita();
        BigDecimal receitaDoSiafi = aba.calcularReceita(dados.percentual());
        if (receitaDoSiafi.compareTo(receitaDoPedido) != 0) {
            itens.add(new Conferencia("Valor da Receita", reais(receitaDoPedido),
                    reais(receitaDoSiafi) + " (usando o cálculo do SIAFI; diferença de "
                            + reais(receitaDoSiafi.subtract(receitaDoPedido).abs()) + ")",
                    AVISO));
        } else {
            itens.add(new Conferencia("Valor da Receita", reais(receitaDoPedido), reais(receitaDoSiafi), OK));
        }
        aba.confirmarCalculo();
        aba.confirmarLinha();

        // O total da lista de recolhimentos tem que ser a Receita calculada pelo SIAFI, antes do Confirmar do painel.
        Optional<BigDecimal> total = Dinheiro.tentar(navegador.texto("incdh.deducao.total_recolhimentos").strip());
        if (total.isEmpty() || total.get().compareTo(receitaDoSiafi) != 0) {
            throw parou("conferir o total da lista de recolhimentos", "o total na tela ("
                    + navegador.texto("incdh.deducao.total_recolhimentos").strip() + ") não é o Valor da Receita ("
                    + reais(receitaDoSiafi) + "). O Confirmar do painel não foi clicado.");
        }
        aba.confirmarPainel();
        this.receitaConfirmada = receitaDoSiafi;
        return new ResultadoTela(TELA, itens);
    }

    /**
     * Pré-Doc da Dedução (DARF): abre o Pré-Doc, Recurso 3, Período = emissão contábil e a Observação com as NFs e os
     * tributos. Lê de volta e só então confirma. Não toca em nenhum outro botão.
     */
    public ResultadoTela preencherPreDocDaDeducao() {
        String observacao = observacaoDaDarf();
        aba.abrirPredocDaDeducao();
        predoc.preencher(PredocDeducaoIncdhPage.RECURSO, emissaoContabil, observacao);
        PredocDeducaoIncdhPage.Lido lido = predoc.ler();
        if (!PredocDeducaoIncdhPage.RECURSO.equals(lido.recurso()) || !emissaoContabil.equals(lido.periodo())
                || !observacao.equals(lido.observacao())) {
            throw parou("conferir o Pré-Doc da Dedução", "o Recurso, o Período ou a Observação não ficaram como digitados. "
                    + "O Confirmar não foi clicado.");
        }
        List<Conferencia> itens = new ArrayList<>();
        itens.add(new Conferencia("Recurso (Pré-Doc da Dedução)", PredocDeducaoIncdhPage.RECURSO, lido.recurso(), OK));
        itens.add(new Conferencia("Período de Apuração", DATA.format(emissaoContabil), DATA.format(lido.periodo()), OK));
        itens.add(new Conferencia("Observação da DARF", observacao, lido.observacao(), OK));
        predoc.confirmar();
        return new ResultadoTela("Pré-Doc da Dedução", itens);
    }

    /**
     * Campo do pedido vazio: vale o que a NP copiada trouxe (só do mesmo CNPJ, conferido antes do incdh). Nada é digitado.
     * Se a tela não mostra o número esperado, para: não se confirma uma dedução com um código que ninguém conferiu.
     */
    private static String lidoDaOrigem(String campo, String copiado, String formato, int digitos, List<Conferencia> itens) {
        if (copiado == null || !copiado.matches(formato)) {
            throw parou("conferir " + campo, "o campo ficou vazio no Pedido para usar o da NP de origem, mas a aba Dedução"
                    + " copiada mostra \"" + (copiado == null ? "" : copiado) + "\" em vez de " + digitos
                    + " dígitos. Informe o valor no Pedido. Nada foi confirmado na Dedução.");
        }
        itens.add(new Conferencia(campo, "o da NP de origem", copiado, INFO));
        return copiado;
    }

    private String observacaoDaDarf() {
        try {
            return ObservacaoDeducao.montar(pedido.nfs().stream().map(NotaFiscal::numero).toList(),
                    TributosDeducao.de(pedido.deducao().percentual(), pedido.total()));
        } catch (IllegalArgumentException e) {
            throw parou("montar a Observação da DARF", e.getMessage());
        }
    }

    private LocalDate vencimentoDaDeducao() {
        try {
            return DatasDeducao.vencimento(emissaoContabil, feriados);
        } catch (FeriadosAusentesException e) {
            throw parou("calcular o vencimento da dedução", "não há feriados cadastrados para " + e.ano()
                    + "; cadastre o arquivo de feriados do ano.");
        }
    }

    private static void conferirRelido(String campo, String esperado, String lido) {
        if (!esperado.equals(lido)) {
            throw parou("corrigir " + campo, "o SIAFI não ficou com " + esperado + " depois de digitado (leu " + lido
                    + "). Nada mais foi confirmado.");
        }
    }

    private static String reais(BigDecimal valor) {
        return REAIS.format(valor);
    }

    /** Valor da Receita efetivamente calculado e confirmado no SIAFI (ou o do pedido antes da tela). */
    public BigDecimal valorDaReceita() {
        return receitaConfirmada != null ? receitaConfirmada : pedido.valorDaReceita();
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException(TELA + " (" + passo + "): " + mensagem, null);
    }
}
