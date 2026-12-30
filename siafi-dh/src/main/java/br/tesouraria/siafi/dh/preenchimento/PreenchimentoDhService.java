package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.Observacao;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.Vencimento;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.core.telas.ItemEmpenho;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;
import br.tesouraria.siafi.core.telas.DetacustosIncdhPage;
import br.tesouraria.siafi.core.telas.IncdhPage;
import br.tesouraria.siafi.dh.LinhaPco;
import br.tesouraria.siafi.dh.regras.SubelementoRule;
import br.tesouraria.siafi.core.texto.Texto;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.AVISO;
import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.INFO;
import static br.tesouraria.siafi.dh.preenchimento.Conferencia.Nivel.OK;

/**
 * Preenche o incdh (NP Optante, "Copiar de") até confirmar o Pré-Doc, sempre parando antes de Verificar
 * Consistência, Salvar Rascunho e Registrar. Cada digitação é relida do campo; qualquer divergência, mensagem ou
 * diálogo é ParadaNoSiafiException, sem repetir nem pular nada.
 */
public final class PreenchimentoDhService {
    private static final String TIPO_DOCUMENTO = "NP";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Navegador navegador;
    /** Os passos do incdh que as automações compartilham (Copiar de, linha de origem, abas, Valor do Documento). */
    private final IncdhPage tela;
    private final PedidoDh pedido;
    private final TipoDespesa tipo;
    private final boolean corrigir;
    private boolean trocaForcada;
    /** Data de Emissão Contábil lida nos Dados Básicos (só o Não Optante usa, para o dia 20 da dedução); nula se não lida. */
    private LocalDate emissaoContabil;
    /** Os passos da Dedução, criados na primeira vez que o Não Optante chega a eles. */
    private PreenchimentoDeducao deducao;
    private final List<ResultadoTela> resultados = new ArrayList<>();
    private Consumer<ResultadoTela> exibir = r -> { };
    /** Índice da tela em andamento (a que ainda não terminou). */
    private int proximo;
    /** O que falta de uma tela cujo último clique ficou sem resposta a tempo; nulo se não há. */
    private Supplier<ResultadoTela> aposClique;

    public PreenchimentoDhService(Navegador navegador, PedidoDh pedido) {
        this(navegador, pedido, null, false);
    }

    /**
     * Com {@code tipo} informado o Principal Com Orçamento é conferido contra a tabela do tipo de despesa:
     * {@code corrigir} falso só avisa (mesma NE); verdadeiro corrige o que divergir (por CNPJ).
     */
    public PreenchimentoDhService(Navegador navegador, PedidoDh pedido, TipoDespesa tipo, boolean corrigir) {
        this.navegador = navegador;
        this.tela = new IncdhPage(navegador);
        this.pedido = pedido;
        this.tipo = tipo;
        this.corrigir = corrigir;
    }

    /**
     * Só para teste real supervisionado: no modo por CNPJ, faz Limpar Tela e digita de novo a situação do tipo mesmo
     * que a tela já esteja certa, e deixa o laço de correção redigitar o resto. O resultado final é o mesmo da tela.
     */
    public PreenchimentoDhService comTrocaForcada() {
        this.trocaForcada = true;
        return this;
    }

    /** Abre o incdh, deixa o Tipo de Documento em NP, usa "Copiar de" com a DH de origem e confirma. */
    public ResultadoTela iniciarComCopiarDe() {
        try {
            navegador.conferirAbaUnica();
        } catch (ParadaNoSiafiException e) {
            throw e.comoSemEfeito(); // ainda nada foi escrito: basta fechar a aba extra e Preencher de novo
        }
        List<Conferencia> itens = new ArrayList<>();
        navegador.irPara("incdh");
        if (!navegador.existe("incdh.tipo_documento")) {
            throw new ParadaNoSiafiException("Tela inesperada: o incdh não abriu (falta o Tipo de Documento).", null);
        }
        // O campo é de texto e costuma vir com NP: só digita se não for isso, e lê de volta de qualquer jeito.
        String tipo = tela.informarTipoDocumento(TIPO_DOCUMENTO);
        itens.add(new Conferencia("Tipo de Documento", TIPO_DOCUMENTO, tipo, OK));

        tela.abrirPainelCopiarDe();
        // UG Emitente e Ano já vêm preenchidos pelo SIAFI. A UG só é lida e exibida. O Ano precisa ser o da origem: se
        // ela é do exercício anterior, a ferramenta digita o Ano (ok do usuário em 29/12/2026).
        String ug = navegador.valor("incdh.copiar_de.ug").strip();
        boolean digitouAno = pedido.anoOrigem().isPresent() && tela.informarAnoCopiarDe(pedido.anoOrigem().getAsInt());
        String ano = navegador.valor("incdh.copiar_de.ano").strip();
        itens.add(new Conferencia("UG Emitente (Copiar de)", "", ug, INFO));
        itens.add(digitouAno
                ? new Conferencia("Ano (Copiar de)", String.valueOf(pedido.anoOrigem().getAsInt()), ano, OK)
                : new Conferencia("Ano (Copiar de)", "", ano, INFO));
        // O campo só recebe o número de sequência (6 dígitos, numérico): o "NP" não é digitado.
        tela.informarNumeroCopiarDe(pedido.sequenciaOrigem());
        itens.add(new Conferencia("DH de origem", pedido.sequenciaOrigem(),
                navegador.valor("incdh.copiar_de.numero_dh").strip(), OK));
        return comRetomada("incdh.copiar_de.botao_confirmar", () -> {
            tela.aguardarDadosBasicos();
            return new ResultadoTela("Copiar de", itens);
        });
    }

    /**
     * Dados Básicos: uma linha de origem por NF, vencimento, ateste, Observação, Confirmar Dados Básicos, confere o
     * Valor do Documento com a soma das NFs. A aba Encargo não é aberta: que a origem é Optante (sem Encargos nem
     * Deduções) já foi conferido na lista do CONDH.
     */
    public ResultadoTela preencherDadosBasicos() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        String observacao = pedido.observacao();
        verificarAntesDeDigitar(observacao);

        itens.add(conferirCredor());

        List<NotaFiscal> nfs = pedido.nfs();
        for (int i = 0; i < nfs.size(); i++) {
            itens.addAll(incluirLinhaDeOrigem(i, nfs.get(i)));
        }

        navegador.conferirAbaUnica();
        itens.add(conferirEmissaoContabil());
        navegador.digitarConferindo("incdh.basicos.vencimento", data(pedido.vencimento()));
        itens.add(new Conferencia("Vencimento", data(pedido.vencimento()),
                navegador.valor("incdh.basicos.vencimento").strip(), OK));
        navegador.digitarConferindo("incdh.basicos.ateste", data(pedido.ateste()));
        itens.add(new Conferencia("Ateste", data(pedido.ateste()),
                navegador.valor("incdh.basicos.ateste").strip(), OK));
        navegador.digitarConferindo("incdh.basicos.observacao", observacao);
        itens.add(new Conferencia("Observação", observacao, navegador.valor("incdh.basicos.observacao"), OK));
        if (Observacao.temModeloSalc(observacao)) {
            itens.add(new Conferencia("Observação", "sem XX",
                    "contém XX (modelo da SALC): confira o texto", AVISO));
        }

        return comRetomada("incdh.basicos.botao_confirmar", () -> {
            // Não há pop-up depois de Confirmar Dados Básicos: um diálogo ou uma mensagem aqui para com o texto dele.
            navegador.aguardarCarregamento();
            itens.add(conferirValorDoDocumento());
            return new ResultadoTela("Dados Básicos", itens);
        });
    }

    /**
     * Lê (só leitura) a Data de Emissão Contábil que o SIAFI preencheu e avisa se o vencimento do pedido não é o
     * sugerido a partir dela (emissão + 7 dias, próximo dia útil). Só aviso: o vencimento pode ter sido editado.
     */
    private Conferencia conferirEmissaoContabil() {
        String lida = navegador.valor("incdh.basicos.emissao_contabil").strip();
        LocalDate emissao;
        try {
            emissao = LocalDate.parse(lida, DATA);
        } catch (java.time.format.DateTimeParseException e) {
            return new Conferencia("Emissão contábil", "", lida,
                    AVISO);
        }
        emissaoContabil = emissao;
        try {
            LocalDate sugerido = Vencimento.sugerir(emissao, Feriados.padrao());
            if (!sugerido.equals(pedido.vencimento())) {
                return new Conferencia("Emissão contábil", "vencimento sugerido " + data(sugerido),
                        lida + " (vencimento do pedido: " + data(pedido.vencimento()) + ")", AVISO);
            }
        } catch (RuntimeException e) {
            return new Conferencia("Emissão contábil", "", lida + " (não consegui calcular o vencimento sugerido)",
                    AVISO);
        }
        return new Conferencia("Emissão contábil", "", lida, INFO);
    }

    /**
     * Principal Com Orçamento: clica a aba, lê e exibe a situação (nunca a compara com um código), confere Tem
     * contrato NÃO, a NE, o subelemento e Liquidado SIM, e só então digita o valor total e confirma. As contas vêm
     * do "Copiar de": são lidas e exibidas, nunca alteradas. Não clica a aba seguinte.
     */
    public ResultadoTela preencherPrincipalComOrcamento() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        // Uma mensagem do SIAFI (ex.: AT0048), mesmo tardia, ou um diálogo ao trocar de aba para aqui, com o texto dele.
        abrirAba("incdh.principal.aba", "incdh.principal.situacao", "a aba Principal Com Orçamento não abriu.");
        String situacao = navegador.texto("incdh.principal.situacao").strip();
        String nomeSituacao = navegador.existe("incdh.principal.nome_situacao")
                ? navegador.texto("incdh.principal.nome_situacao").strip() : "";
        itens.add(new Conferencia("Situação", "", nomeSituacao.isEmpty() ? situacao : situacao + " - " + nomeSituacao, INFO));

        String temContrato = navegador.texto("incdh.principal.tem_contrato").strip();
        if (!"NAO".equals(Texto.normalizar(temContrato))) {
            throw new ParadaNoSiafiException("Tem Contrato? deveria ser NÃO e está \"" + temContrato + "\".", null);
        }
        itens.add(new Conferencia("Tem Contrato?", "NÃO", temContrato, OK));

        // v1: um único item (um subelemento). Mais de um é tela que a ferramenta não preenche.
        int quantos = navegador.contarExatamente("incdh.principal.itens", 1);
        if (quantos != 1) {
            throw new ParadaNoSiafiException("Esperava um único item na aba Principal Com Orçamento, mas encontrei " + quantos
                    + ". A v1 só preenche um subelemento.", null);
        }
        if (tipo != null) {
            // Origem informada pelo usuário, mas de outra NE (ex.: a sugestão do mesmo CNPJ): não serve só para avisar,
            // porque o item não é desta NE. Corrige como na busca por CNPJ, dizendo o que a origem trazia.
            String neDaOrigem = navegador.valor("incdh.principal.ne", 0).strip();
            boolean origemDeOutraNe = !corrigir && !pedido.ne().formatado().equals(Texto.normalizar(neDaOrigem));
            if (origemDeOutraNe) {
                itens.add(new Conferencia("Origem de outra NE", pedido.ne().formatado(),
                        neDaOrigem + " (a DH de origem é de outra NE: empenho, subelemento e contas serão corrigidos)", AVISO));
            }
            itens.addAll(corrigir || origemDeOutraNe ? verificarECorrigirPrincipal() : avisarDivergenciasDaTabela());
        }
        String ne = navegador.valor("incdh.principal.ne", 0).strip();
        String subelemento = navegador.valor("incdh.principal.subelemento", 0).strip();
        String liquidado = navegador.texto("incdh.principal.liquidado", 0).strip();
        var avaliacao = SubelementoRule.conferir(pedido.ne(), pedido.subelementoEsperado(),
                new PrincipalOrcamento(situacao, temContrato, List.of(new ItemEmpenho(ne, subelemento, liquidado))));
        if (!avaliacao.aceita()) {
            throw new ParadaNoSiafiException(String.join(" ", avaliacao.motivos()), null);
        }
        itens.add(new Conferencia("NE", pedido.ne().formatado(), ne, OK));
        itens.add(new Conferencia("Subelemento", pedido.subelementoEsperado(), subelemento, OK));
        if (!"SIM".equals(Texto.normalizar(liquidado))) {
            throw new ParadaNoSiafiException("Liquidado? deveria ser SIM e está \"" + liquidado + "\".", null);
        }
        itens.add(new Conferencia("Liquidado?", "SIM", liquidado, OK));

        // As contas só são lidas (se faltarem, a leitura para a ferramenta antes de digitar o valor).
        itens.add(new Conferencia("Conta Variação Patrimonial Diminutiva", "",
                navegador.valor("incdh.principal.conta_estoque", 0).strip(), INFO));
        itens.add(new Conferencia("Contas a Pagar", "",
                navegador.valor("incdh.principal.conta_a_pagar", 0).strip(), INFO));

        // Tudo conferido: só agora o valor é digitado (sem truncar se não couber). Com divisão, é o da primeira linha.
        String total = dinheiro(pedido.linhas().get(0).valor());
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.principal.valor_total", 0);
        if (limite.isEmpty() || total.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("Não posso digitar o valor total " + total + " no campo do item (limite "
                    + (limite.isEmpty() ? "ilegível" : limite.getAsInt()) + ").", null);
        }
        navegador.digitarConferindo("incdh.principal.valor_total", 0, total);
        itens.add(new Conferencia(pedido.dividido() ? "Valor da linha 1" : "Valor total", total,
                navegador.valor("incdh.principal.valor_total", 0).strip(), OK));

        return comRetomada("incdh.principal.botao_confirmar", () -> {
            // Mensagem ou diálogo depois do Confirmar: para com o texto. A aba seguinte não é clicada aqui.
            navegador.aguardarCarregamento();
            incluirLinhasAdicionais(itens);
            return new ResultadoTela("Principal Com Orçamento", itens);
        });
    }

    /**
     * Divisão do valor: a linha anterior já está confirmada (valor digitado, Confirmar clicado). Para cada linha seguinte
     * clica Incluir, preenche empenho, subelemento, Liquidado e as contas (relendo cada campo), digita o valor e confirma.
     * Qualquer divergência para: nada é repetido nem corrigido às cegas.
     */
    private void incluirLinhasAdicionais(List<Conferencia> itens) {
        List<LinhaPco> linhas = pedido.linhas();
        if (linhas.size() < 2) {
            return;
        }
        if (tipo == null) {
            throw new ParadaNoSiafiException("A divisão tem mais de uma linha, mas não sei o tipo de despesa da NE (as contas das"
                    + " linhas novas vêm dele). A primeira linha foi confirmada; as demais não foram incluídas.", null);
        }
        for (int i = 1; i < linhas.size(); i++) {
            LinhaPco linha = linhas.get(i);
            String rotulo = "Linha " + (i + 1) + " (" + linha.ne().formatado() + ", subelemento " + linha.subelemento() + ")";
            navegador.clicar("incdh.principal.botao_incluir");
            navegador.aguardarCarregamento();
            if (!navegador.existe("incdh.principal.ne", i)) {
                throw new ParadaNoSiafiException("Tela inesperada: depois do Incluir a linha " + (i + 1)
                        + " do Principal Com Orçamento não abriu. As linhas anteriores já foram confirmadas.", null);
            }
            AjustesPrincipal.Esperado esperado = new AjustesPrincipal.Esperado(tipo, linha.ne().formatado(), linha.subelemento());
            for (AjustesPrincipal.Ajuste ajuste : List.of(AjustesPrincipal.Ajuste.EMPENHO, AjustesPrincipal.Ajuste.SUBELEMENTO,
                    AjustesPrincipal.Ajuste.LIQUIDADO, AjustesPrincipal.Ajuste.CONTA_A, AjustesPrincipal.Ajuste.CONTA_B)) {
                if (AjustesPrincipal.divergencias(lerPrincipal(i), esperado).contains(ajuste)) {
                    aplicarAjuste(ajuste, esperado, i);
                    navegador.aguardarCarregamento();
                }
            }
            AjustesPrincipal.Lido lido = lerPrincipal(i);
            List<AjustesPrincipal.Ajuste> sobra = new ArrayList<>(AjustesPrincipal.divergencias(lido, esperado));
            sobra.remove(AjustesPrincipal.Ajuste.SITUACAO);
            if (!sobra.isEmpty()) {
                throw new ParadaNoSiafiException(rotulo + ": depois de preencher ainda diverge do esperado: " + sobra
                        + ". O Confirmar desta linha não foi clicado.", null);
            }
            itens.add(new Conferencia(rotulo, linha.ne().formatado() + " / " + linha.subelemento(),
                    lido.empenho() + " / " + lido.subelemento(), OK));
            String valor = dinheiro(linha.valor());
            OptionalInt limite = navegador.limiteDeCaracteres("incdh.principal.valor_total", i);
            if (limite.isEmpty() || valor.length() > limite.getAsInt()) {
                throw new ParadaNoSiafiException("Não posso digitar o valor " + valor + " no campo da linha " + (i + 1) + " (limite "
                        + (limite.isEmpty() ? "ilegível" : limite.getAsInt()) + ").", null);
            }
            navegador.digitarConferindo("incdh.principal.valor_total", i, valor);
            itens.add(new Conferencia("Valor da linha " + (i + 1), valor,
                    navegador.valor("incdh.principal.valor_total", i).strip(), OK));
            navegador.clicar("incdh.principal.botao_confirmar");
            navegador.aguardarCarregamento();
        }
    }

    /**
     * Dados de Pagamento: clica a aba (o Confirmar do Principal não muda de aba), confere a data de pagamento com o
     * vencimento (só aviso), digita o valor do favorecido, confirma e clica o Pré-Doc. Uma mensagem do SIAFI (ex.:
     * ER0287, vencimento ausente) ou um diálogo para aqui com o texto dele, sem aceitar nem fechar.
     */
    public ResultadoTela preencherDadosDePagamento() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        abrirAba("incdh.pagamento.aba", "incdh.pagamento.data_pagamento", "a aba Dados de Pagamento não abriu.");

        String previsto = data(pedido.vencimento());
        String pagamento = navegador.valor("incdh.pagamento.data_pagamento").strip();
        if (previsto.equals(pagamento)) {
            itens.add(new Conferencia("Data de Pagamento", previsto, pagamento, OK));
        } else {
            itens.add(new Conferencia("Data de Pagamento", previsto,
                    pagamento + " (diferente do vencimento: confira antes de registrar)", AVISO));
        }

        // v1: um único favorecido.
        int quantos = navegador.contarExatamente("incdh.pagamento.linhas", 1);
        if (quantos != 1) {
            throw new ParadaNoSiafiException("Esperava uma única linha em Dados de Pagamento, mas encontrei " + quantos
                    + ". A v1 só preenche um favorecido.", null);
        }
        itens.add(conferirFavorecidoDoPagamento());
        String total = dinheiro(pedido.total());
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.pagamento.valor_favorecido", 0);
        if (limite.isEmpty() || total.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("Não posso digitar o valor " + total + " no campo do favorecido (limite "
                    + (limite.isEmpty() ? "ilegível" : limite.getAsInt()) + ").", null);
        }
        navegador.digitarConferindo("incdh.pagamento.valor_favorecido", 0, total);
        itens.add(new Conferencia("Valor do favorecido", total,
                navegador.valor("incdh.pagamento.valor_favorecido", 0).strip(), OK));

        return comRetomada("incdh.pagamento.botao_confirmar", () -> {
            navegador.aguardarCarregamento();
            // O SIAFI habilita o Pré-Doc depois do Confirmar, mas ele precisa ser clicado (uma vez só: se este clique
            // ficar sem resposta, a retomada só espera o Pré-Doc).
            // O botão chega desabilitado e o SIAFI o troca por outro depois do Confirmar: o clique só acontece
            // quando ele estiver pronto (o próprio clicar espera).
            return comRetomada(() -> navegador.clicar("incdh.pagamento.botao_predoc", 0), () -> {
                if (!navegador.aguardarResultado("incdh.predoc.observacao")) {
                    throw new ParadaNoSiafiException("Tela inesperada: o Pré-Doc não abriu.", null);
                }
                return new ResultadoTela("Dados de Pagamento", itens);
            });
        });
    }

    /**
     * Pré-Doc (OB Crédito): lê favorecido, valor e dados bancários (só exibidos, nunca digitados), confere o valor
     * com o total, digita a mesma Observação dos Dados Básicos e clica o Confirmar do Pré-Doc. É o último clique da
     * ferramenta: esta classe não tem nenhum método que clique depois dele (Verificar, Salvar e Registrar são do usuário).
     */
    public ResultadoTela preencherPreDoc() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        if (!navegador.existe("incdh.predoc.observacao")) {
            throw new ParadaNoSiafiException("Tela inesperada: não estou no Pré-Doc do incdh.", null);
        }
        // Tudo é lido e conferido antes de digitar a primeira coisa.
        String observacao = pedido.observacao();
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.predoc.observacao");
        if (limite.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o limite de caracteres da Observação do Pré-Doc.", null);
        }
        if (observacao.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("A Observação tem " + observacao.length() + " caracteres e o campo do Pré-Doc aceita "
                    + limite.getAsInt() + ". Encurte a descrição; a ferramenta não trunca.", null);
        }

        itens.add(new Conferencia("Favorecido", "", navegador.texto("incdh.predoc.favorecido").strip() + " - "
                + navegador.texto("incdh.predoc.nome_favorecido").strip(), INFO));
        String lido = navegador.texto("incdh.predoc.valor", 0).strip();
        String esperado = dinheiro(pedido.total());
        Optional<BigDecimal> valor = Dinheiro.tentar(lido);
        if (valor.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o valor do Pré-Doc (esperado " + esperado + ").",
                    lido.isEmpty() ? null : lido);
        }
        if (valor.get().compareTo(pedido.total()) != 0) {
            throw new ParadaNoSiafiException("O valor do Pré-Doc (" + lido + ") não bate com o total (" + esperado + ").", null);
        }
        itens.add(new Conferencia("Valor do Pré-Doc", esperado, lido, OK));
        // Dados bancários: só leitura, mostrados ao usuário. Se a leitura falhar, a mensagem nunca traz o valor.
        itens.add(new Conferencia("Banco (favorecido)", "", navegador.valor("incdh.predoc.banco_favorecido").strip(), INFO));
        itens.add(new Conferencia("Agência (favorecido)", "", navegador.valor("incdh.predoc.agencia_favorecido").strip(), INFO));
        itens.add(new Conferencia("Conta (favorecido)", "", navegador.valor("incdh.predoc.conta_favorecido").strip(), INFO));
        itens.add(new Conferencia("Banco (pagador)", "", navegador.valor("incdh.predoc.banco_pagador").strip(), INFO));
        itens.add(new Conferencia("Agência (pagador)", "", navegador.valor("incdh.predoc.agencia_pagador").strip(), INFO));
        itens.add(new Conferencia("Conta (pagador)", "", navegador.valor("incdh.predoc.conta_pagador").strip(), INFO));

        navegador.digitarConferindo("incdh.predoc.observacao", observacao);
        itens.add(new Conferencia("Observação", observacao, navegador.valor("incdh.predoc.observacao"), OK));
        if (Observacao.temModeloSalc(observacao)) {
            itens.add(new Conferencia("Observação", "sem XX",
                    "contém XX (modelo da SALC): confira o texto", AVISO));
        }

        // Origem de outro credor: a Observação já está digitada (para o usuário só corrigir o favorecido e os dados
        // bancários), mas a ferramenta para aqui, sem clicar Confirmar. Dados bancários nunca são digitados.
        if (tipo != null && corrigir) {
            String favorecido = navegador.texto("incdh.predoc.favorecido").strip();
            if (!favorecidoEhDoPedido(favorecido, pedido.cnpj())) {
                throw new ParadaNoSiafiException("O favorecido do Pré-Doc (" + favorecido + ") não é o CNPJ do pedido ("
                        + pedido.cnpj() + "). A origem trouxe outro credor. A Observação já foi preenchida; o Confirmar do "
                        + "Pré-Doc não foi clicado. Corrija o favorecido e os dados bancários na tela, ou descarte o rascunho.",
                        null);
            }
        }

        // Último clique da ferramenta. Só o Confirmar do Pré-Doc, pela chave mapeada (nunca por texto).
        return comRetomada("incdh.predoc.botao_confirmar", () -> {
            navegador.aguardarCarregamento();
            return new ResultadoTela("Pré-Doc", itens);
        });
    }

    // ---- Não Optante (material): Dedução, Pré-Doc da Dedução, pagamento e Pré-Doc final ---------------------

    /**
     * Aba Detacustos (só serviço, DSP001). O Centro de Custo é da unidade: a "Copiar de" traz a linha da própria UG, então
     * nada é digitado nem fixado no código; a ferramenta confere (UG Beneficiada = a principal, 160 + os três últimos
     * dígitos da Emitente; centro e SIORG preenchidos, valor da linha igual ao total e ao "a informar") e só então clica o ✔ da linha. Depois confere que
     * o "informado" chegou ao total. Qualquer divergência para antes do clique.
     */
    private ResultadoTela preencherDetacustos() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        String ug = tela.lerUgEmitente();
        // A beneficiária é sempre a principal (160xxx): os três últimos dígitos da Emitente (ex.: 167777 -> 160777).
        String principal = "160" + ug.substring(3);
        itens.add(new Conferencia("UG Emitente", "", ug, INFO));

        DetacustosIncdhPage aba = new DetacustosIncdhPage(navegador);
        aba.abrirAba();
        DetacustosIncdhPage.Linha linha = aba.ler();
        if (linha.centroCusto().isEmpty() || linha.siorg().isEmpty()) {
            throw new ParadaNoSiafiException("Detacustos: a linha copiada está sem Centro de Custo ou sem SIORG. "
                    + "Nada foi confirmado no Detacustos.", null);
        }
        if (!linha.ugBeneficiada().equals(principal)) {
            throw new ParadaNoSiafiException("Detacustos: a UG Beneficiada (" + linha.ugBeneficiada()
                    + ") deveria ser a principal (" + principal + ", para a UG Emitente " + ug
                    + "). Nada foi confirmado no Detacustos.", null);
        }
        itens.add(new Conferencia("Centro de Custo", "", linha.centroCusto(), INFO));
        itens.add(new Conferencia("SIORG", "", linha.siorg(), INFO));
        itens.add(new Conferencia("UG Beneficiada", principal, linha.ugBeneficiada(), OK));

        String total = dinheiro(pedido.total());
        String aInformar = aba.lerAInformar();
        for (String lido : List.of(linha.valor(), aInformar)) {
            Optional<BigDecimal> valor = Dinheiro.tentar(lido);
            if (valor.isEmpty() || valor.get().compareTo(pedido.total()) != 0) {
                throw new ParadaNoSiafiException("Detacustos: o valor (" + lido + ") não bate com o total (" + total
                        + "). Nada foi confirmado no Detacustos.", null);
            }
        }
        itens.add(new Conferencia("Valor do centro de custo", total, linha.valor(), OK));

        return comRetomada(aba::confirmarLinha, () -> {
            navegador.aguardarCarregamento();
            String informado = aba.lerInformado();
            Optional<BigDecimal> valor = Dinheiro.tentar(informado);
            if (valor.isEmpty() || valor.get().compareTo(pedido.total()) != 0) {
                throw new ParadaNoSiafiException("Detacustos: depois do ✔, o \"Centro de Custo informado\" ficou em "
                        + informado + " (esperado " + total + ").", null);
            }
            itens.add(new Conferencia("Centro de Custo informado", total, informado, OK));
            return new ResultadoTela("Detacustos", itens);
        });
    }

    /** Aba Dedução (só no Não Optante; a lógica fica em PreenchimentoDeducao). */
    private ResultadoTela preencherDeducaoNaoOptante() {
        navegador.conferirAbaUnica();
        return deducao().preencherDeducao();
    }

    /** Pré-Doc da Dedução (DARF, Recurso 3). */
    private ResultadoTela preencherPreDocDaDeducaoNaoOptante() {
        navegador.conferirAbaUnica();
        return deducao().preencherPreDocDaDeducao();
    }

    private PreenchimentoDeducao deducao() {
        if (deducao == null) {
            if (emissaoContabil == null) {
                throw new ParadaNoSiafiException("Dedução: não consegui ler a Data de Emissão Contábil nos Dados Básicos. "
                        + "Nada foi confirmado na Dedução.", null);
            }
            Feriados feriados;
            try {
                feriados = Feriados.padrao();
            } catch (RuntimeException e) {
                throw new ParadaNoSiafiException("Dedução: não consegui carregar os feriados para o vencimento ("
                        + e.getMessage() + "). Nada foi confirmado na Dedução.", null);
            }
            deducao = new PreenchimentoDeducao(navegador, pedido, feriados, emissaoContabil);
        }
        return deducao;
    }

    /**
     * Dados de Pagamento do Não Optante: data (só aviso se diferente do vencimento), favorecido (Incluir se a lista não
     * tem linha; o CNPJ do pedido se for diferente, avisando), valor = soma das NFs menos a Receita. Confirmar, e abre o
     * Pré-Doc.
     */
    private BigDecimal liquidoNaoOptante() {
        BigDecimal receita = deducao != null ? deducao.valorDaReceita() : pedido.valorDaReceita();
        return pedido.total().subtract(receita);
    }

    ResultadoTela preencherDadosDePagamentoNaoOptante() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        abrirAba("incdh.pagamento.aba", "incdh.pagamento.data_pagamento", "a aba Dados de Pagamento não abriu.");

        String previsto = data(pedido.vencimento());
        String pagamento = navegador.valor("incdh.pagamento.data_pagamento").strip();
        if (previsto.equals(pagamento)) {
            itens.add(new Conferencia("Data de Pagamento", previsto, pagamento, OK));
        } else {
            itens.add(new Conferencia("Data de Pagamento", previsto,
                    pagamento + " (diferente do vencimento: confira antes de registrar)", AVISO));
        }

        tela.incluirFavorecidoSeNaoHouver();
        itens.add(conferirFavorecidoDoPagamento(true));
        String liquido = dinheiro(liquidoNaoOptante());
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.pagamento.valor_favorecido", 0);
        if (limite.isEmpty() || liquido.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("Não posso digitar o valor " + liquido + " no campo do favorecido (limite "
                    + (limite.isEmpty() ? "ilegível" : limite.getAsInt()) + ").", null);
        }
        navegador.digitarConferindo("incdh.pagamento.valor_favorecido", 0, liquido);
        itens.add(new Conferencia("Valor do favorecido", liquido,
                navegador.valor("incdh.pagamento.valor_favorecido", 0).strip(), OK));

        return comRetomada("incdh.pagamento.botao_confirmar", () -> {
            navegador.aguardarCarregamento();
            return comRetomada(() -> navegador.clicar("incdh.pagamento.botao_predoc", 0), () -> {
                if (!navegador.aguardarResultado("incdh.predoc.observacao")) {
                    throw new ParadaNoSiafiException("Tela inesperada: o Pré-Doc não abriu.", null);
                }
                return new ResultadoTela("Dados de Pagamento", itens);
            });
        });
    }

    /**
     * Pré-Doc final do Não Optante (OB Crédito): garante o tipo de OB, digita a Observação dos Dados Básicos, confere o
     * valor (soma das NFs menos a Receita) e o favorecido (tem que ser o CNPJ do pedido, senão para sem confirmar), e
     * clica o Confirmar do Pré-Doc. Dados bancários só são exibidos.
     */
    ResultadoTela preencherPreDocNaoOptante() {
        navegador.conferirAbaUnica();
        List<Conferencia> itens = new ArrayList<>();
        if (!navegador.existe("incdh.predoc.observacao")) {
            throw new ParadaNoSiafiException("Tela inesperada: não estou no Pré-Doc do incdh.", null);
        }
        tela.garantirTipoOb("OB Crédito");
        String observacao = pedido.observacao();
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.predoc.observacao");
        if (limite.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o limite de caracteres da Observação do Pré-Doc.", null);
        }
        if (observacao.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("A Observação tem " + observacao.length() + " caracteres e o campo do Pré-Doc aceita "
                    + limite.getAsInt() + ". Encurte a descrição; a ferramenta não trunca.", null);
        }

        itens.add(new Conferencia("Favorecido", "", navegador.texto("incdh.predoc.favorecido").strip() + " - "
                + navegador.texto("incdh.predoc.nome_favorecido").strip(), INFO));
        String esperado = dinheiro(liquidoNaoOptante());
        String lido = navegador.texto("incdh.predoc.valor", 0).strip();
        Optional<BigDecimal> valor = Dinheiro.tentar(lido);
        if (valor.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o valor do Pré-Doc (esperado " + esperado + ").",
                    lido.isEmpty() ? null : lido);
        }
        if (valor.get().compareTo(liquidoNaoOptante()) != 0) {
            throw new ParadaNoSiafiException("O valor do Pré-Doc (" + lido + ") não bate com o valor do favorecido ("
                    + esperado + ").", null);
        }
        itens.add(new Conferencia("Valor do Pré-Doc", esperado, lido, OK));
        // Dados bancários: só leitura, mostrados ao usuário (o Não Optante não os digita).
        itens.add(new Conferencia("Banco (favorecido)", "", navegador.valor("incdh.predoc.banco_favorecido").strip(), INFO));
        itens.add(new Conferencia("Agência (favorecido)", "", navegador.valor("incdh.predoc.agencia_favorecido").strip(), INFO));
        itens.add(new Conferencia("Conta (favorecido)", "", navegador.valor("incdh.predoc.conta_favorecido").strip(), INFO));
        itens.add(new Conferencia("Banco (pagador)", "", navegador.valor("incdh.predoc.banco_pagador").strip(), INFO));
        itens.add(new Conferencia("Agência (pagador)", "", navegador.valor("incdh.predoc.agencia_pagador").strip(), INFO));
        itens.add(new Conferencia("Conta (pagador)", "", navegador.valor("incdh.predoc.conta_pagador").strip(), INFO));

        navegador.digitarConferindo("incdh.predoc.observacao", observacao);
        itens.add(new Conferencia("Observação", observacao, navegador.valor("incdh.predoc.observacao"), OK));
        if (Observacao.temModeloSalc(observacao)) {
            itens.add(new Conferencia("Observação", "sem XX", "contém XX (modelo da SALC): confira o texto", AVISO));
        }
        String favorecido = navegador.texto("incdh.predoc.favorecido").strip();
        if (!favorecidoEhDoPedido(favorecido, pedido.cnpj())) {
            throw new ParadaNoSiafiException("O favorecido do Pré-Doc não é o CNPJ do pedido. A Observação já foi preenchida; "
                    + "o Confirmar do Pré-Doc não foi clicado. Corrija o favorecido na tela, ou descarte o rascunho.", null);
        }

        return comRetomada("incdh.predoc.botao_confirmar", () -> {
            navegador.aguardarCarregamento();
            return new ResultadoTela("Pré-Doc", itens);
        });
    }

    /**
     * Dá o clique e segue com {@code depois} (só espera e leitura). Se o clique ficar sem resposta a tempo, guarda
     * {@code depois} para {@link #retomar()}: o clique nunca é repetido, só a espera pela tela que ele deveria abrir.
     */
    private ResultadoTela comRetomada(String chave, Supplier<ResultadoTela> depois) {
        return comRetomada(() -> navegador.clicar(chave), depois);
    }

    private ResultadoTela comRetomada(Runnable clique, Supplier<ResultadoTela> depois) {
        try {
            clique.run();
        } catch (ParadaNoSiafiException e) {
            if (e.cliqueSemResposta()) {
                aposClique = depois;
            }
            throw e;
        }
        return depois.get();
    }

    /** Há uma tela esperando depois de um clique que ficou sem resposta a tempo. */
    public boolean podeRetomar() {
        return aposClique != null;
    }

    /**
     * "Tentar Novamente": não clica em nada. Espera, de novo, a tela que o último clique deveria abrir, faz as
     * leituras e conferências que faltavam dela e segue com as telas seguintes. Se a tela não vier, para outra vez.
     */
    public List<ResultadoTela> retomar() {
        if (aposClique == null) {
            throw new IllegalStateException("Não há clique sem resposta para retomar.");
        }
        navegador.conferirAbaUnica();
        Supplier<ResultadoTela> pendente = aposClique;
        aposClique = null;
        concluirPasso(pendente.get());
        return continuar();
    }

    /**
     * Preenche as cinco telas em ordem, passando cada resultado a {@code exibir} antes de seguir para a próxima. Qualquer
     * {@link ParadaNoSiafiException} interrompe tudo e propaga: nada é repetido e nenhuma tela seguinte é tocada. Termina no
     * Confirmar do Pré-Doc; Verificar Consistência, Salvar Rascunho e Registrar são do usuário.
     */
    public List<ResultadoTela> preencherTudo(Consumer<ResultadoTela> exibir) {
        this.exibir = exibir;
        resultados.clear();
        proximo = 0;
        aposClique = null;
        return continuar();
    }

    /** Um passo do preenchimento: o nome (mostrado no teste de ordem) e o que ele faz. */
    record Passo(String nome, Supplier<ResultadoTela> executar) {
    }

    /**
     * Os passos na ordem da execução. Optante: como sempre. Não Optante: Dedução e Pré-Doc da Dedução antes do pagamento,
     * e o Pré-Doc final com OB Crédito.
     */
    private List<Passo> passos() {
        if (pedido.naoOptante()) {
            List<Passo> passos = new ArrayList<>(List.of(
                    new Passo("Copiar de", this::iniciarComCopiarDe),
                    new Passo("Dados Básicos", this::preencherDadosBasicos),
                    new Passo("Principal Com Orçamento", this::preencherPrincipalComOrcamento)));
            if (tipo == TipoDespesa.SERVICO) {
                passos.add(new Passo("Detacustos", this::preencherDetacustos));
            }
            passos.addAll(List.of(
                    new Passo("Dedução", this::preencherDeducaoNaoOptante),
                    new Passo("Pré-Doc da Dedução", this::preencherPreDocDaDeducaoNaoOptante),
                    new Passo("Dados de Pagamento", this::preencherDadosDePagamentoNaoOptante),
                    new Passo("Pré-Doc", this::preencherPreDocNaoOptante)));
            return passos;
        }
        return List.of(
                new Passo("Copiar de", this::iniciarComCopiarDe),
                new Passo("Dados Básicos", this::preencherDadosBasicos),
                new Passo("Principal Com Orçamento", this::preencherPrincipalComOrcamento),
                new Passo("Dados de Pagamento", this::preencherDadosDePagamento),
                new Passo("Pré-Doc", this::preencherPreDoc));
    }

    /** Os nomes dos passos na ordem em que serão executados (o teste de ordem usa; não clica nada). */
    List<String> nomesDosPassos() {
        return passos().stream().map(Passo::nome).toList();
    }

    private List<ResultadoTela> continuar() {
        List<Passo> passos = passos();
        while (proximo < passos.size()) {
            concluirPasso(passos.get(proximo).executar().get());
        }
        return List.copyOf(resultados);
    }

    private void concluirPasso(ResultadoTela resultado) {
        resultados.add(resultado);
        proximo++;
        exibir.accept(resultado);
    }

    // ---- passos --------------------------------------------------------------------------------------------

    private AjustesPrincipal.Esperado esperadoDaTabela() {
        return new AjustesPrincipal.Esperado(tipo, pedido.ne().formatado(), pedido.subelementoEsperado());
    }

    private AjustesPrincipal.Lido lerPrincipal() {
        return lerPrincipal(0);
    }

    private AjustesPrincipal.Lido lerPrincipal(int linha) {
        return new AjustesPrincipal.Lido(
                navegador.texto("incdh.principal.situacao").strip(),
                navegador.valor("incdh.principal.ne", linha).strip(),
                navegador.valor("incdh.principal.subelemento", linha).strip(),
                navegador.texto("incdh.principal.liquidado", linha).strip(),
                navegador.valor("incdh.principal.conta_estoque", linha).strip(),
                navegador.valor("incdh.principal.conta_a_pagar", linha).strip());
    }

    /** Modo mesma NE: lê e avisa o que diverge da tabela do tipo de despesa; não altera nada. */
    List<Conferencia> avisarDivergenciasDaTabela() {
        AjustesPrincipal.Esperado esperado = esperadoDaTabela();
        AjustesPrincipal.Lido lido = lerPrincipal();
        List<Conferencia> itens = new ArrayList<>();
        for (AjustesPrincipal.Ajuste ajuste : AjustesPrincipal.divergencias(lido, esperado)) {
            itens.add(new Conferencia(AjustesPrincipal.nome(ajuste, tipo),
                    AjustesPrincipal.esperadoDe(ajuste, esperado), AjustesPrincipal.lidoDe(ajuste, lido)
                    + " (diferente da tabela de " + tipo + ": confira antes de registrar)", AVISO));
        }
        return itens;
    }

    /** Modo por CNPJ: corrige só o que diverge, nesta ordem, relendo tudo antes de cada passo e no fim. */
    List<Conferencia> verificarECorrigirPrincipal() {
        AjustesPrincipal.Esperado esperado = esperadoDaTabela();
        List<Conferencia> itens = new ArrayList<>();
        List<String> corrigidos = new ArrayList<>();
        try {
            // O que a origem trouxe, lido antes de qualquer escrita: a troca de situação apaga o item, e o aviso de
            // correção precisa dizer o que a origem tinha, não o que sobrou depois do Limpar Tela.
            AjustesPrincipal.Lido origem = lerPrincipal();
            if (trocaForcada) {
                trocarSituacao(esperado.tipo().situacao());
                corrigidos.add("Situação (troca forçada)");
                itens.add(new Conferencia("Situação", esperado.tipo().situacao(),
                        "troca forçada para teste (Limpar Tela e digitada de novo)", AVISO));
                navegador.aguardarCarregamento();
            }
            for (AjustesPrincipal.Ajuste ajuste : List.of(AjustesPrincipal.Ajuste.SITUACAO,
                    AjustesPrincipal.Ajuste.EMPENHO, AjustesPrincipal.Ajuste.SUBELEMENTO,
                    AjustesPrincipal.Ajuste.LIQUIDADO, AjustesPrincipal.Ajuste.CONTA_A,
                    AjustesPrincipal.Ajuste.CONTA_B)) {
                AjustesPrincipal.Lido atual = lerPrincipal();
                if (!AjustesPrincipal.divergencias(atual, esperado).contains(ajuste)) {
                    continue;
                }
                aplicarAjuste(ajuste, esperado);
                String nome = AjustesPrincipal.nome(ajuste, tipo);
                corrigidos.add(nome);
                itens.add(new Conferencia(nome, AjustesPrincipal.esperadoDe(ajuste, esperado),
                        "corrigido (" + AjustesPrincipal.origemTinha(ajuste, origem, atual) + ")", AVISO));
                // O SIAFI pode redesenhar a linha depois de uma escrita: espera assentar antes de reler.
                navegador.aguardarCarregamento();
            }
            navegador.aguardarCarregamento();
            AjustesPrincipal.Lido fim = lerPrincipal();
            List<AjustesPrincipal.Ajuste> sobra = AjustesPrincipal.divergencias(fim, esperado);
            if (!sobra.isEmpty()) {
                throw new ParadaNoSiafiException("Depois das correções o Principal Com Orçamento ainda diverge da tabela de "
                        + tipo + ": " + sobra + ".", null);
            }
        } catch (ParadaNoSiafiException e) {
            if (corrigidos.isEmpty()) {
                throw e;
            }
            throw new ParadaNoSiafiException(e.onde() + " Campos já corrigidos antes da parada: "
                    + String.join(", ", corrigidos) + ".", e.respostaSiafi());
        }
        return itens;
    }

    private void aplicarAjuste(AjustesPrincipal.Ajuste ajuste, AjustesPrincipal.Esperado esperado) {
        aplicarAjuste(ajuste, esperado, 0);
    }

    private void aplicarAjuste(AjustesPrincipal.Ajuste ajuste, AjustesPrincipal.Esperado esperado, int linha) {
        switch (ajuste) {
            case SITUACAO -> trocarSituacao(esperado.tipo().situacao());
            case EMPENHO -> {
                navegador.digitarConferindo("incdh.principal.ne", linha, esperado.empenho());
                // Sair do empenho faz o SIAFI recarregar o subelemento: espera antes de digitar o próximo campo.
                navegador.sairDoCampo("incdh.principal.ne", linha);
            }
            case SUBELEMENTO -> navegador.digitarConferindo("incdh.principal.subelemento", linha, esperado.subelemento());
            case LIQUIDADO -> navegador.selecionar("incdh.principal.liquidado_lista", linha, "SIM");
            // O SIAFI deixa os dígitos fixos da conta preenchidos e os demais como "_": só se digita o que falta.
            case CONTA_A -> navegador.digitarConta("incdh.principal.conta_estoque", linha, esperado.tipo().contaA());
            case CONTA_B -> navegador.digitarConta("incdh.principal.conta_a_pagar", linha, TipoDespesa.CONTA_A_PAGAR);
        }
    }

    /** Limpar Tela apaga o item: o laço de verificarECorrigirPrincipal relê e digita de novo o que divergir. */
    private void trocarSituacao(String situacao) {
        navegador.clicar("incdh.principal.situacao_limpar");
        // Espera até o limite; uma mensagem do SIAFI junto com a advertência para antes de confirmá-la.
        if (!navegador.aguardarVisivel("incdh.principal.limpar_tela_confirmar")) {
            throw new ParadaNoSiafiException("Tela inesperada: a advertência de limpar a tela não apareceu.", null);
        }
        navegador.clicar("incdh.principal.limpar_tela_confirmar");
        if (!navegador.aguardarVisivel("incdh.principal.situacao_input")) {
            throw new ParadaNoSiafiException("Tela inesperada: o campo de situação não abriu depois de limpar a tela.", null);
        }
        navegador.digitarConferindo("incdh.principal.situacao_input", situacao);
        navegador.clicar("incdh.principal.situacao_confirmar");
        navegador.aguardarCarregamento();
        if (!navegador.aguardarResultado("incdh.principal.situacao")) {
            throw new ParadaNoSiafiException("Tela inesperada: a situação não voltou a aparecer depois do Confirmar.", null);
        }
        String lido = navegador.texto("incdh.principal.situacao").strip();
        if (!situacao.equals(Texto.normalizar(lido))) {
            throw new ParadaNoSiafiException("A situação não ficou em " + situacao + ".", "lido: " + lido);
        }
        String contrato = navegador.texto("incdh.principal.tem_contrato").strip();
        if (!"NAO".equals(Texto.normalizar(contrato))) {
            throw new ParadaNoSiafiException("Depois de trocar a situação, Tem Contrato? deveria ser NÃO e está \"" + contrato
                    + "\".", null);
        }
    }

    /**
     * Clica a aba (pela chave de escrita), espera o campo esperado e, mesmo depois que ele apareceu, espera a tela
     * assentar e confere de novo se o SIAFI mostrou mensagem ou diálogo (ex.: AT0048, ER0287 tardios). Só então
     * quem chama pode ler ou digitar.
     */
    private void abrirAba(String chaveDaAba, String chaveEsperada, String falha) {
        tela.abrirAba(chaveDaAba, chaveEsperada, falha);
    }

    /** Tudo o que dá para recusar antes de digitar a primeira coisa. */
    private void verificarAntesDeDigitar(String observacao) {
        if (!navegador.existe("incdh.basicos.botao_incluir_origem")) {
            throw new ParadaNoSiafiException("Tela inesperada: não estou nos Dados Básicos do incdh.", null);
        }
        // O limite da Observação não é maxlength: vem do onkeyup do campo. Nunca truncar.
        OptionalInt limite = navegador.limiteDeCaracteres("incdh.basicos.observacao");
        if (limite.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o limite de caracteres da Observação.", null);
        }
        if (observacao.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("A Observação tem " + observacao.length() + " caracteres e o campo aceita "
                    + limite.getAsInt() + ". Encurte a descrição; a ferramenta não trunca.", null);
        }
        for (NotaFiscal nf : pedido.nfs()) {
            if (nf.valor().stripTrailingZeros().scale() > 2) {
                throw new ParadaNoSiafiException("O valor de uma NF tem mais de duas casas decimais.", null);
            }
        }
    }

    private List<Conferencia> incluirLinhaDeOrigem(int linha, NotaFiscal nf) {
        // Só a linha em edição tem campos _input: exatamente um de cada, senão pode ser a linha errada.
        // O número é montado e conferido contra o limite lido do campo antes de digitar qualquer coisa na linha.
        OptionalInt limite = tela.abrirLinhaDeOrigem(List.of("data_emissao", "numero", "valor"));
        if (limite.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o limite de caracteres do Número Doc. Origem.", null);
        }
        // Monta sem limite (qualquer outro problema do pedido propaga com a própria mensagem) e confere o tamanho aqui.
        String numero = pedido.numeroDocOrigem(nf, Integer.MAX_VALUE);
        if (numero.length() > limite.getAsInt()) {
            throw new ParadaNoSiafiException("O Número Doc. Origem da NF " + (linha + 1) + " tem " + numero.length()
                    + " caracteres e o campo aceita " + limite.getAsInt()
                    + ". Encurte o apelido; a ferramenta não trunca.", null);
        }
        String valor = dinheiro(nf.valor());

        List<Conferencia> itens = new ArrayList<>();
        conferirEmitente(linha);
        navegador.digitarConferindo("incdh.basicos.origem.data_emissao", data(nf.emissao()));
        navegador.digitarConferindo("incdh.basicos.origem.numero", numero);
        navegador.digitarConferindo("incdh.basicos.origem.valor", valor);
        itens.add(new Conferencia("Número Doc. Origem (NF " + nf.numero() + ")", numero,
                navegador.valor("incdh.basicos.origem.numero").strip(), OK));
        itens.add(new Conferencia("Valor (NF " + nf.numero() + ")", valor,
                navegador.valor("incdh.basicos.origem.valor").strip(), OK));

        tela.confirmarLinhaDeOrigem(linha);
        return itens;
    }

    /**
     * Emitente da linha em edição: o SIAFI o traz com o CNPJ do credor. Com campo editável, digita e confere; se o
     * SIAFI o mostrar só como texto, apenas confere que é o CNPJ do pedido. Qualquer outra forma: para.
     */
    private void conferirEmitente(int linha) {
        int campos = navegador.contarExatamente("incdh.basicos.origem.emitente", 1);
        if (campos == 1) {
            navegador.digitarConferindo("incdh.basicos.origem.emitente", pedido.cnpj());
            return;
        }
        if (campos == 0 && navegador.existe("incdh.basicos.origem.emitente_texto", linha)) {
            String lido = navegador.texto("incdh.basicos.origem.emitente_texto", linha);
            if (!lido.replaceAll("\\D", "").equals(pedido.cnpj().replaceAll("\\D", ""))) {
                throw new ParadaNoSiafiException("O Emitente da linha de origem não é o CNPJ do pedido.",
                        "emitente: " + lido.replaceAll("\\d", "9"));
            }
            return;
        }
        throw new ParadaNoSiafiException("Tela inesperada: não achei o Emitente da linha de origem em edição (campos: "
                + campos + ").", null);
    }

    /**
     * Código do Credor dos Dados Básicos: o "Copiar de" traz o da NP de origem, e o SIAFI o propaga para o favorecido
     * das telas seguintes. Por CNPJ, se for outro, troca pelo CNPJ do pedido (o SIAFI só troca, sem aviso) e confere;
     * na mesma NE só avisa. O CNPJ não é dado bancário.
     */
    private Conferencia conferirCredor() {
        String atual = navegador.valor("incdh.basicos.credor").strip();
        if (favorecidoEhDoPedido(atual, pedido.cnpj())) {
            return new Conferencia("Credor", pedido.cnpj(), atual, OK);
        }
        if (!corrigir) {
            return new Conferencia("Credor", pedido.cnpj(), atual + " (diferente do CNPJ do pedido: confira)", AVISO);
        }
        navegador.digitar("incdh.basicos.credor", pedido.cnpj());
        navegador.sairDoCampo("incdh.basicos.credor");
        String lido = navegador.valor("incdh.basicos.credor").strip();
        if (!favorecidoEhDoPedido(lido, pedido.cnpj())) {
            throw new ParadaNoSiafiException("O Código do Credor dos Dados Básicos não ficou com o CNPJ do pedido depois de "
                    + "trocado. Confira a tela do SIAFI; nada foi repetido.", null);
        }
        return new Conferencia("Credor", pedido.cnpj(), "corrigido (" + AjustesPrincipal.tinha(atual) + ")", AVISO);
    }

    /**
     * Favorecido da linha de Dados de Pagamento: vem do Código do Credor dos Dados Básicos, mas o SIAFI exige que
     * esteja certo antes do Confirmar (senão AT0132). Por CNPJ, se for outro, troca pelo CNPJ do pedido; na mesma NE
     * só avisa.
     */
    private Conferencia conferirFavorecidoDoPagamento() {
        return conferirFavorecidoDoPagamento(corrigir);
    }

    /** Com {@code corrigirAgora} falso só avisa; verdadeiro troca pelo CNPJ do pedido e relê. O Não Optante corrige sempre. */
    private Conferencia conferirFavorecidoDoPagamento(boolean corrigirAgora) {
        String atual = navegador.valor("incdh.pagamento.favorecido", 0).strip();
        if (favorecidoEhDoPedido(atual, pedido.cnpj())) {
            return new Conferencia("Favorecido", pedido.cnpj(), atual, OK);
        }
        if (!corrigirAgora) {
            return new Conferencia("Favorecido", pedido.cnpj(), atual + " (diferente do CNPJ do pedido: confira)",
                    AVISO);
        }
        navegador.digitar("incdh.pagamento.favorecido", 0, pedido.cnpj());
        navegador.sairDoCampo("incdh.pagamento.favorecido", 0);
        String lido = navegador.valor("incdh.pagamento.favorecido", 0).strip();
        if (!favorecidoEhDoPedido(lido, pedido.cnpj())) {
            throw new ParadaNoSiafiException("O Favorecido de Dados de Pagamento não ficou com o CNPJ do pedido depois de "
                    + "trocado. O Confirmar não foi clicado; confira a tela do SIAFI.", null);
        }
        return new Conferencia("Favorecido", pedido.cnpj(), "corrigido (" + AjustesPrincipal.tinha(atual) + ")", AVISO);
    }

    private Conferencia conferirValorDoDocumento() {
        String esperado = dinheiro(pedido.total());
        // O SIAFI preenche o Valor do Documento depois do Confirmar, de forma assíncrona: só relê, nunca digita.
        String lido = lerValorDoDocumento();
        long fim = System.nanoTime() + java.time.Duration.ofSeconds(8).toNanos();
        while (!bateComATotal(lido) && System.nanoTime() < fim) {
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            lido = lerValorDoDocumento();
        }
        Optional<BigDecimal> valor = Dinheiro.tentar(lido);
        if (valor.isEmpty()) {
            throw new ParadaNoSiafiException("O Valor do Documento não veio preenchido pelo SIAFI (esperado " + esperado + ").",
                    lido.isEmpty() ? null : lido);
        }
        if (valor.get().compareTo(pedido.total()) != 0) {
            throw new ParadaNoSiafiException("O Valor do Documento no SIAFI (" + lido + ") não bate com a soma das NFs ("
                    + esperado + ").", null);
        }
        return new Conferencia("Valor do Documento", esperado, lido, OK);
    }

    private String lerValorDoDocumento() {
        return tela.lerTextoDoValorDocumento();
    }

    private boolean bateComATotal(String lido) {
        return Dinheiro.tentar(lido).filter(v -> v.compareTo(pedido.total()) == 0).isPresent();
    }

    /** Só os dígitos do favorecido lido têm de ser exatamente o CNPJ do pedido. */
    static boolean favorecidoEhDoPedido(String textoDoFavorecido, String cnpj) {
        return textoDoFavorecido != null && textoDoFavorecido.replaceAll("\\D", "").equals(cnpj);
    }

    private static String data(LocalDate data) {
        return DATA.format(data);
    }

    /** 1.575,40: ponto de milhar, vírgula e duas casas, como o SIAFI mostra. */
    private static String dinheiro(BigDecimal valor) {
        DecimalFormat formato =
                new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("pt-BR")));
        return formato.format(valor);
    }
}
