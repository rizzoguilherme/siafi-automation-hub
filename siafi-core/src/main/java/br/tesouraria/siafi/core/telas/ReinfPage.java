package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.Dinheiro;

/**
 * Formulário do EFD-Reinf (evento R-4020): identificação, natureza, detalhamento do pagamento, inconsistências e leitura
 * do totalizador. Preenche e confere; NUNCA clica em Concluir e enviar nem em Salvar rascunho (o envio é do usuário), nem
 * resolve captcha. Espelha scripts/siafi_core/telas/reinf.py. Chaves de seletor em reinf.properties.
 */
public final class ReinfPage {
    private static final String TELA = "EFD-Reinf";
    private static final Pattern INCONSISTENCIAS = Pattern.compile("Inconsist[êe]ncias\\s*\\(Total:\\s*(\\d+)\\)");
    private static final Duration ESPERA_LINHAS_PADRAO = Duration.ofSeconds(20);
    private static final Pattern CONTRIBUINTE =
            Pattern.compile("Contribuinte\\s*:\\s*(\\d{2}\\.?\\d{3}\\.?\\d{3}/?\\d{4}-?\\d{2})");

    /** Uma linha da tabela do totalizador (valores em centavos). */
    public record LinhaTotalizador(String natureza, String codigoReceita, long baseCentavos, long retidoCentavos) {}

    /** O totalizador que aparece depois que o usuário envia: período, CNPJ do beneficiário (só dígitos) e as linhas. */
    public record Totalizador(String periodo, String cnpjBeneficiario, List<LinhaTotalizador> linhas) {}

    /** Um imposto do detalhamento: {@code campo} é AGREGADA, IR, CSLL, COFINS ou PIS. */
    public record Parte(String campo, long baseCentavos, long retencaoCentavos) {}

    private final Page pagina;
    private final Seletores sel;

    public ReinfPage(Page pagina, Seletores seletores) {
        this.pagina = pagina;
        this.sel = seletores;
    }

    private static String reais(long centavos) {
        return (centavos / 100) + "," + String.format("%02d", centavos % 100);
    }

    private static long numero(String texto) {
        String limpo = texto.replace("R$", "").strip();
        if (limpo.isEmpty() || limpo.equals("-")) {
            return 0;
        }
        BigDecimal valor = Dinheiro.tentar(limpo).orElseThrow(() -> new IllegalArgumentException("valor"));
        return valor.movePointRight(2).longValueExact();
    }

    private void pararSeMensagemDeErro(String passo) {
        List<String> erros = mensagensDeErro();
        if (!erros.isEmpty()) {
            String m = erros.get(0);
            throw CamposDePagina.parou(TELA, passo, m.length() > 300 ? m.substring(0, 300) : m);
        }
    }

    /** Textos das mensagens do Reinf que não são de sucesso. */
    private List<String> mensagensDeErro() {
        List<String> textos = new ArrayList<>();
        Locator mensagens = pagina.locator(sel.get("reinf.mensagens"));
        for (int i = 0; i < mensagens.count(); i++) {
            String classe = mensagens.nth(i).getAttribute("class");
            if (classe == null || !classe.contains("success")) {
                String t = mensagens.nth(i).innerText().replaceAll("\\s+", " ").strip();
                textos.add(t.length() > 400 ? t.substring(0, 400) : t);
            }
        }
        return textos;
    }

    private void clicar(String chave, String passo) {
        CamposDePagina.clicar(pagina, sel.get(chave), passo, TELA, 10000);
    }

    private void preencher(String chave, String valor, String passo) {
        CamposDePagina.preencher(pagina, sel.get(chave), valor, passo, TELA, true);
    }

    private void escolher(String chave, String valor, String passo) {
        CamposDePagina.escolher(pagina, sel.get(chave), valor, passo, TELA);
    }

    /**
     * O tipo de inscrição do estabelecimento já vem como "1 - CNPJ" por padrão: só mexe se estiver diferente. Se a lista vier
     * vazia (o Reinf mostra o padrão sem listar opções), segue sem escolher.
     */
    @SuppressWarnings("unchecked")
    private void garantirTipoCnpj() {
        Locator campo = pagina.locator(sel.get("reinf.tipo_estab"));
        if (campo.count() == 0) {
            return;
        }
        Object dados = campo.first().evaluate("e => ({v: e.value, opcoes: [...(e.options || [])].map(o => o.value)})");
        java.util.Map<String, Object> mapa = (java.util.Map<String, Object>) dados;
        List<Object> opcoes = (List<Object>) mapa.get("opcoes");
        if ("1".equals(mapa.get("v")) || opcoes.isEmpty()) {
            return;
        }
        escolher("reinf.tipo_estab", "1", "escolher o tipo de inscrição");
    }

    public void abrirInclusaoR4020() {
        abrirInclusaoR4020(Duration.ofSeconds(30));
    }

    /**
     * Chega ao formulário do R-4020 a partir de onde a tela estiver: já no formulário, na escolha do tipo (R-4010, R-4020...)
     * ou em qualquer tela (pelo menu Rendimentos Pagos/Creditados &gt; Incluir pagamento/crédito).
     */
    public void abrirInclusaoR4020(Duration timeout) {
        if (CamposDePagina.visivel(pagina, sel.get("reinf.periodo"))) {
            return;
        }
        if (!CamposDePagina.visivel(pagina, sel.get("reinf.botao_r4020"))) {
            try {
                pagina.hover(sel.get("reinf.menu_r4000"), new Page.HoverOptions().setTimeout(10000));
            } catch (PlaywrightException e) {
                throw CamposDePagina.parou(TELA, "abrir o menu R-4000",
                        "Não consegui passar o mouse no menu Rendimentos Pagos/Creditados");
            }
            clicar("reinf.menu_incluir", "abrir Incluir pagamento/crédito");
        }
        clicar("reinf.botao_r4020", "escolher o R-4020");
        try {
            pagina.waitForSelector(sel.get("reinf.periodo"), new Page.WaitForSelectorOptions().setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "abrir a inclusão R-4020", "A tela de inclusão do R-4020 não abriu");
        }
    }

    public void abrirInclusaoR4020PeloMenu() {
        abrirInclusaoR4020PeloMenu(Duration.ofSeconds(30));
    }

    /**
     * Retomada: abre um formulário NOVO do R-4020 sempre pelo menu (Rendimentos Pagos/Creditados &gt; Incluir
     * pagamento/crédito &gt; R-4020), mesmo que a tela já esteja num formulário (o meio preenchido da parada é abandonado;
     * nada é cancelado, descartado nem limpo, a ferramenta só navega pelo menu). Para se o formulário não chegar em branco.
     */
    public void abrirInclusaoR4020PeloMenu(Duration timeout) {
        try {
            pagina.hover(sel.get("reinf.menu_r4000"), new Page.HoverOptions().setTimeout(10000));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "abrir o menu R-4000",
                    "Não consegui passar o mouse no menu Rendimentos Pagos/Creditados");
        }
        clicar("reinf.menu_incluir", "abrir Incluir pagamento/crédito");
        clicar("reinf.botao_r4020", "escolher o R-4020");
        try {
            pagina.waitForSelector(sel.get("reinf.periodo"), new Page.WaitForSelectorOptions().setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "abrir a inclusão R-4020", "A tela de inclusão do R-4020 não abriu");
        }
        for (String chave : List.of("reinf.periodo", "reinf.cnpj_benef")) {
            Locator campo = pagina.locator(sel.get(chave));
            if (campo.count() > 0 && !campo.first().inputValue().isBlank()) {
                throw CamposDePagina.parou(TELA, "abrir a inclusão R-4020",
                        "O formulário do R-4020 não abriu em branco (o menu não levou a um formulário novo)");
            }
        }
    }

    /**
     * O formulário do R-4020 mostra, na legenda da identificação do evento, "(Contribuinte : &lt;CNPJ&gt; ...)". Para se
     * não achar a legenda, se ela não tiver um CNPJ ou se algum CNPJ lido for diferente do {@code cnpj} pedido. A página
     * inicial (boas-vindas) não tem essa legenda: lá quem confere é ReceitaPage.conferirBoasVindas.
     */
    public void conferirContribuinteNoFormulario(String cnpj) {
        List<String> legendas = pagina.locator(sel.get("reinf.legenda_contribuinte")).allTextContents();
        List<String> lidos = new ArrayList<>();
        for (String legenda : legendas) {
            Matcher m = CONTRIBUINTE.matcher(legenda == null ? "" : legenda);
            while (m.find()) {
                lidos.add(m.group(1).replaceAll("\\D", ""));
            }
        }
        if (lidos.isEmpty()) {
            throw CamposDePagina.parou(TELA, "conferir o contribuinte",
                    "Não achei o contribuinte no formulário do R-4020 (legenda da identificação do evento)");
        }
        if (lidos.stream().anyMatch(c -> !c.equals(cnpj))) {
            throw CamposDePagina.parou(TELA, "conferir o contribuinte",
                    "O EFD-Reinf aberto é de outro contribuinte, não o da unidade. Nada foi preenchido");
        }
    }

    public void preencherIdentificacao(String periodo, String cnpjEstab, String cnpjBenef) {
        preencherIdentificacao(periodo, cnpjEstab, cnpjBenef, Duration.ofSeconds(30));
    }

    /** Período, estabelecimento (CNPJ do batalhão) e CNPJ do beneficiário; depois Continuar. */
    public void preencherIdentificacao(String periodo, String cnpjEstab, String cnpjBenef, Duration timeout) {
        preencher("reinf.periodo", periodo, "preencher o período");
        garantirTipoCnpj();
        preencher("reinf.num_estab", cnpjEstab, "preencher o estabelecimento");
        preencher("reinf.cnpj_benef", cnpjBenef, "preencher o CNPJ do beneficiário");
        CamposDePagina.clicarComMensagem(
                pagina.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Continuar").setExact(true)),
                "continuar", TELA, "Não consegui clicar em Continuar na identificação do evento", 10000);
        try {
            pagina.waitForSelector(sel.get("reinf.incluir_natureza"),
                    new Page.WaitForSelectorOptions().setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            pararSeMensagemDeErro("continuar");
            throw CamposDePagina.parou(TELA, "continuar", "O Reinf não mostrou a área de naturezas de rendimento");
        }
    }

    /** Clica no "Salvar" do modal que contém o campo (exato: nunca em "Salvar rascunho"). */
    private void salvarModal(String seletorCampo, String passo) {
        Locator modal = pagina.locator(seletorCampo)
                .locator("xpath=ancestor::*[.//button[normalize-space()='Salvar']][1]");
        Locator salvar = modal.locator("xpath=.//button[normalize-space()='Salvar']").first();
        CamposDePagina.clicarComMensagem(salvar, passo, TELA, "Não consegui clicar em Salvar no quadro aberto", 10000);
        try {
            pagina.waitForSelector(seletorCampo, new Page.WaitForSelectorOptions()
                    .setState(WaitForSelectorState.HIDDEN).setTimeout(15000));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, passo, "O Reinf não aceitou o que foi preenchido (o quadro continuou aberto)");
        }
    }

    public void incluirNatureza(String grupo, String natureza) {
        clicar("reinf.incluir_natureza", "abrir o quadro da natureza");
        pagina.waitForSelector(sel.get("reinf.grupo"), new Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE));
        escolher("reinf.grupo", grupo, "escolher o grupo do rendimento");
        escolher("reinf.natureza", natureza, "escolher a natureza do rendimento");
        salvarModal(sel.get("reinf.natureza"), "salvar a natureza do rendimento");
    }

    /** Clica no "Incluir Novo" do bloco da natureza {@code natureza}, achada pelo código. Para se não houver exatamente um bloco. */
    private void abrirQuadroDoPagamento(String natureza) {
        if (!natureza.matches("1\\d{4}")) {
            throw CamposDePagina.parou(TELA, "abrir o quadro do detalhamento", "Código de natureza inválido");
        }
        Locator blocos = pagina.locator(sel.get("reinf.bloco_natureza").replace("{codigo}", natureza));
        if (blocos.count() != 1) {
            List<String> presentes = pagina.locator(sel.get("reinf.rotulos_naturezas")).allTextContents().stream()
                    .map(String::strip).toList();
            throw CamposDePagina.parou(TELA, "abrir o quadro do detalhamento", "Esperava 1 bloco da natureza " + natureza
                    + " e achei " + blocos.count() + " (naturezas na tela: "
                    + (presentes.isEmpty() ? "nenhuma" : String.join("; ", presentes)) + ")");
        }
        Locator botao = blocos.first().locator(sel.get("reinf.botao_pagamento_no_bloco"));
        if (botao.count() != 1) {
            throw CamposDePagina.parou(TELA, "abrir o quadro do detalhamento",
                    "Não achei o botão Incluir Novo da natureza " + natureza);
        }
        try {
            // bloco recolhido: abre
            botao.first().evaluate("b => { const d = b.closest('details'); if (d) d.open = true; }");
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "abrir o quadro do detalhamento",
                    "Não consegui clicar no Incluir Novo da natureza " + natureza);
        }
        CamposDePagina.clicarComMensagem(botao.first(), "abrir o quadro do detalhamento", TELA,
                "Não consegui clicar no Incluir Novo da natureza " + natureza, 10000);
    }

    /**
     * Detalhamento sob a natureza de código {@code natureza} (ex.: 17002). Valor bruto = a base (os impostos repetem a mesma
     * base; as bases devem ser iguais).
     */
    public void incluirPagamento(String natureza, String dataFato, List<Parte> partes, String observacao) {
        Set<Long> bases = new HashSet<>();
        for (Parte p : partes) {
            bases.add(p.baseCentavos());
        }
        if (bases.size() != 1) {
            throw CamposDePagina.parou(TELA, "preencher o valor bruto",
                    "As bases dos impostos deste detalhamento são diferentes");
        }
        abrirQuadroDoPagamento(natureza);
        pagina.waitForSelector(sel.get("reinf.data_fato"), new Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE));
        preencher("reinf.data_fato", dataFato, "preencher a data do fato gerador");
        preencher("reinf.valor_bruto", reais(bases.iterator().next()), "preencher o valor bruto");
        for (Parte p : partes) {
            String chave = p.campo().toLowerCase(Locale.ROOT);
            if (!sel.chaves().contains("reinf.base_" + chave)) {
                throw CamposDePagina.parou(TELA, "preencher os impostos", "Imposto desconhecido: " + p.campo());
            }
            preencher("reinf.base_" + chave, reais(p.baseCentavos()), "preencher a base (" + p.campo() + ")");
            preencher("reinf.retencao_" + chave, reais(p.retencaoCentavos()), "preencher a retenção (" + p.campo() + ")");
        }
        String obs = pagina.locator(sel.get("reinf.obs_pagamento")).count() > 0
                ? sel.get("reinf.obs_pagamento") : sel.get("reinf.obs_pagamento_no_quadro");
        CamposDePagina.preencher(pagina, obs, observacao, "preencher a observação", TELA, false);
        salvarModal(sel.get("reinf.data_fato"), "salvar o pagamento");
    }

    /** "Inconsistências (Total:N)" da tela. Para se não achar o contador. */
    public int lerInconsistencias() {
        String corpo = pagina.locator("body").textContent();
        Matcher achado = INCONSISTENCIAS.matcher(corpo == null ? "" : corpo);
        if (!achado.find()) {
            throw CamposDePagina.parou(TELA, "conferir as inconsistências", "Não achei o contador de inconsistências do Reinf");
        }
        return Integer.parseInt(achado.group(1));
    }

    public void esperarTotalizador(Duration timeout, Consumer<String> aoMensagem) {
        esperarTotalizador(timeout, ESPERA_LINHAS_PADRAO, aoMensagem);
    }

    /**
     * Espera o totalizador (a tela que aparece depois que o USUÁRIO envia) e as linhas da tabela dele. Se o Reinf mostrar uma
     * mensagem de erro: sem {@code aoMensagem} (nulo), para; com ele, avisa cada mensagem nova UMA vez e continua esperando (o
     * usuário pode enviar de novo na mesma tela; a ferramenta nunca clica). Se a tabela continuar sem linhas depois de
     * {@code esperaLinhas}, devolve do mesmo jeito (quem lê, para).
     */
    public void esperarTotalizador(Duration timeout, Duration esperaLinhas, Consumer<String> aoMensagem) {
        long restante = timeout.toMillis();
        java.util.TreeSet<String> vistas = new java.util.TreeSet<>();
        while (restante > 0) {
            if (pagina.locator(sel.get("reinf.totalizador")).count() > 0) {
                try {
                    pagina.waitForSelector(sel.get("reinf.totalizador_linhas"), new Page.WaitForSelectorOptions()
                            .setState(WaitForSelectorState.ATTACHED).setTimeout(esperaLinhas.toMillis()));
                } catch (PlaywrightException e) {
                    // sem linhas: quem lê o totalizador para
                }
                return;
            }
            for (String texto : mensagensDeErro()) {
                if (aoMensagem == null) {
                    throw CamposDePagina.parou(TELA, "aguardar o envio", texto);
                }
                if (vistas.add(texto)) {
                    aoMensagem.accept(texto);
                }
            }
            pagina.waitForTimeout(1000);
            restante -= 1000;
        }
        String ultima = vistas.isEmpty() ? "" : " (última mensagem do Reinf: "
                + vistas.last() + ")";
        throw CamposDePagina.parou(TELA, "aguardar o envio", "O totalizador não apareceu a tempo" + ultima);
    }

    /** (período, CNPJ do beneficiário só dígitos, linhas) do totalizador. */
    @SuppressWarnings("unchecked")
    public Totalizador lerTotalizador() {
        List<String> dados = pagina.locator(sel.get("reinf.totalizador_dados")).allTextContents().stream()
                .map(String::strip).toList();
        if (dados.size() < 3) {
            throw CamposDePagina.parou(TELA, "ler o totalizador",
                    "Os dados de identificação do totalizador estão em formato inesperado");
        }
        List<List<String>> celulas = (List<List<String>>) pagina.evaluate(
                "s => [...document.querySelectorAll(s)].map(tr => [...tr.children].map(td => td.textContent.trim()))",
                sel.get("reinf.totalizador_linhas"));
        List<LinhaTotalizador> linhas = new ArrayList<>();
        for (List<String> c : celulas) {
            if (c.size() != 6) {
                throw CamposDePagina.parou(TELA, "ler o totalizador", "A tabela do totalizador está em formato inesperado");
            }
            try {
                linhas.add(new LinhaTotalizador(c.get(0), c.get(1), numero(c.get(2)), numero(c.get(3))));
            } catch (IllegalArgumentException | ArithmeticException e) {
                throw CamposDePagina.parou(TELA, "ler o totalizador", "Valor do totalizador em formato inesperado");
            }
        }
        if (linhas.isEmpty()) {
            throw CamposDePagina.parou(TELA, "ler o totalizador", "O totalizador não tem nenhuma linha");
        }
        return new Totalizador(dados.get(0), dados.get(2).replaceAll("\\D", ""), List.copyOf(linhas));
    }

    public void incluirNovoPagamento() {
        incluirNovoPagamento(Duration.ofSeconds(20));
    }

    /**
     * Botão do totalizador que volta para a inclusão de um novo pagamento (não envia nada). Espera a tela de inclusão
     * (formulário ou escolha do tipo) aparecer antes de devolver: o Reinf volta rápido e o próximo passo não pode atropelar.
     */
    public void incluirNovoPagamento(Duration timeout) {
        CamposDePagina.clicarComMensagem(pagina.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Incluir novo pagamento")),
                "incluir novo pagamento", TELA, "Não consegui clicar em 'Incluir novo pagamento'", 10000);
        try {
            pagina.waitForSelector(sel.get("reinf.periodo") + ", " + sel.get("reinf.botao_r4020"),
                    new Page.WaitForSelectorOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "incluir novo pagamento",
                    "A tela de inclusão não voltou depois de 'Incluir novo pagamento'");
        }
    }
}
