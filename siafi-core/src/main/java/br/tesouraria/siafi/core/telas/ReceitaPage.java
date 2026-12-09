package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Keyboard;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.net.URI;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.seletores.Seletores;

/**
 * Portal de Serviços da Receita: troca de representação, pesquisa e abertura do serviço EFD-Reinf e conferência das
 * boas-vindas do Reinf. Nunca faz login (isso é da {@code SessaoReceita}) nem resolve captcha. Espelha
 * scripts/siafi_core/telas/receita.py. Chaves de seletor em receita.properties e reinf.properties.
 */
public final class ReceitaPage {
    private static final String TELA = "Receita Federal";
    private static final String TELA_REINF = "EFD-Reinf";
    /** A barra da Receita só "acorda" depois da primeira letra: o resto pode ir rápido. */
    static final int PAUSA_APOS_PRIMEIRA_LETRA_MS = 600;
    private static final int ATRASO_DEMAIS_LETRAS_MS = 25;
    private static final Duration TIMEOUT_PADRAO = Duration.ofSeconds(30);
    private static final Duration ESPERA_CAPTCHA_PADRAO = Duration.ofMinutes(3);
    private static final String REGEX_CNPJ = "\\d{2}\\.?\\d{3}\\.?\\d{3}/?\\d{4}-?\\d{2}";

    private final Page pagina;
    private final Seletores sel;

    public ReceitaPage(Page pagina, Seletores seletores) {
        this.pagina = pagina;
        this.sel = seletores;
    }

    private static String mascaraCnpj(String c) {
        return c.substring(0, 2) + "." + c.substring(2, 5) + "." + c.substring(5, 8) + "/" + c.substring(8, 12) + "-" + c.substring(12);
    }

    /** A representação atual (quadro "Procurador de") já é o CNPJ pedido? */
    public boolean representando(String cnpj) {
        Locator atual = pagina.locator(sel.get("receita.representacao_atual"));
        if (atual.count() == 0) {
            return false;
        }
        String texto = atual.first().textContent();
        return texto != null && texto.contains(mascaraCnpj(cnpj));
    }

    public void trocarRepresentacao(String cnpj, Consumer<String> avisar) {
        trocarRepresentacao(cnpj, TIMEOUT_PADRAO, avisar, ESPERA_CAPTCHA_PADRAO);
    }

    /**
     * Usuário > Representar no CNPJ pedido. Se já é ele, não faz nada. Usa as Representações Recentes se o CNPJ estiver
     * lá; senão digita o CNPJ e escolhe o perfil Procurador. Depois fecha o menu pelo X. O captcha, se a Receita pedir, é
     * do usuário: a ferramenta espera.
     */
    public void trocarRepresentacao(String cnpj, Duration timeout, Consumer<String> avisar, Duration esperaCaptcha) {
        Consumer<String> aviso = avisar == null ? t -> { } : avisar;
        int timeoutMs = (int) timeout.toMillis();
        CamposDePagina.clicar(pagina, sel.get("receita.avatar"), "abrir o menu de representação", TELA, 10000);
        try {
            pagina.waitForSelector(sel.get("receita.campo_cnpj"), new Page.WaitForSelectorOptions()
                    .setState(WaitForSelectorState.ATTACHED).setTimeout(timeoutMs));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "trocar a representação", "O menu de representação não abriu");
        }
        if (representando(cnpj)) {
            fecharMenu();
            return;
        }
        Locator cartoes = pagina.locator(sel.get("receita.cartao_representacao"))
                .filter(new Locator.FilterOptions().setHasText(mascaraCnpj(cnpj)));
        if (cartoes.count() > 1) {
            throw CamposDePagina.parou(TELA, "trocar a representação",
                    "O CNPJ aparece mais de uma vez nas representações recentes");
        }
        String avisoCaptcha = "Se a Receita pedir captcha, resolva-o na tela (eu não resolvo). Aguardo até "
                + esperaCaptcha.toMinutes() + " minutos...";
        if (cartoes.count() == 1) {
            aviso.accept("Representando pelo cartão das Representações Recentes...");
            Locator botao = cartoes.first().locator(sel.get("receita.botao_representar"));
            CamposDePagina.clicar(pagina, botao.first(), sel.get("receita.botao_representar"),
                    "representar pelo cartão", TELA, 10000);
            aviso.accept(avisoCaptcha);
            esperarRepresentacao(cnpj, esperaCaptcha, null);
        } else {
            aviso.accept("O batalhão não está nas Representações Recentes: digitando o CNPJ e escolhendo o perfil Procurador...");
            representarPeloFormulario(cnpj, timeoutMs);
            aviso.accept(avisoCaptcha);
            esperarRepresentacao(cnpj, esperaCaptcha, pagina.locator(sel.get("receita.botao_representar_form")));
        }
        fecharMenu();
    }

    /** Digita o CNPJ, escolhe o perfil (Procurador) e deixa o Representar para quem espera (captcha). Para se algo não bater. */
    private void representarPeloFormulario(String cnpj, int timeoutMs) {
        Locator campo = pagina.locator(sel.get("receita.campo_cnpj")).first();
        if (!campo.isVisible()) {
            CamposDePagina.clicar(pagina, sel.get("receita.expandir_troca"), "expandir a troca de representação", TELA, 10000);
        }
        campo.fill(cnpj);
        if (!campo.inputValue().replaceAll("\\D", "").equals(cnpj)) {
            throw CamposDePagina.parou(TELA, "trocar a representação", "O campo do CNPJ não ficou com o valor esperado");
        }
        campo.press("Tab");
        try {
            pagina.click(sel.get("receita.perfil_input"), new Page.ClickOptions().setTimeout(timeoutMs));
            pagina.waitForSelector(sel.get("receita.perfil_opcao"), new Page.WaitForSelectorOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "trocar a representação", "A Receita não listou perfis de representação para esse CNPJ");
        }
        Locator opcoes = pagina.locator(sel.get("receita.perfil_opcao"));
        List<String> textos = opcoes.allTextContents().stream().map(String::strip).toList();
        String nome = sel.get("receita.perfil_nome").toUpperCase(Locale.ROOT);
        List<Integer> escolha = indices(textos, t -> t.toUpperCase(Locale.ROOT).equals(nome));
        if (escolha.isEmpty()) {
            escolha = indices(textos, t -> t.toUpperCase(Locale.ROOT).contains(nome));
        }
        if (escolha.size() != 1) {
            throw CamposDePagina.parou(TELA, "trocar a representação", "Esperava um perfil '" + sel.get("receita.perfil_nome")
                    + "' e a lista tem: " + (textos.isEmpty() ? "nada" : String.join(", ", textos)));
        }
        opcoes.nth(escolha.get(0)).click();
    }

    private static List<Integer> indices(List<String> textos, java.util.function.Predicate<String> teste) {
        List<Integer> r = new ArrayList<>();
        for (int i = 0; i < textos.size(); i++) {
            if (teste.test(textos.get(i))) {
                r.add(i);
            }
        }
        return r;
    }

    /**
     * Espera a representação ficar no CNPJ pedido. Se há {@code botao} (Representar do formulário), clica nele uma vez, assim
     * que ele estiver habilitado: se a Receita pedir captcha, ele só habilita depois que O USUÁRIO resolver.
     */
    private void esperarRepresentacao(String cnpj, Duration espera, Locator botao) {
        boolean clicou = false;
        long decorrido = 0;
        while (decorrido < espera.toMillis()) {
            if (representando(cnpj)) {
                return;
            }
            if (botao != null && !clicou && botao.count() > 0 && botao.first().isEnabled()) {
                CamposDePagina.clicar(pagina, botao.first(), sel.get("receita.botao_representar_form"),
                        "representar", TELA, 10000);
                clicou = true;
            }
            pagina.waitForTimeout(500);
            decorrido += 500;
        }
        throw CamposDePagina.parou(TELA, "trocar a representação", "A representação não mudou para o CNPJ pedido "
                + "(se a Receita pediu captcha, ele precisa ser resolvido na tela)");
    }

    /** Fecha o menu do usuário pelo X (se estiver aberto), para liberar a barra de pesquisa. */
    public void fecharMenu() {
        Locator botao = pagina.locator(sel.get("receita.fechar_menu"));
        for (int i = 0; i < botao.count(); i++) {
            if (botao.nth(i).isVisible()) {
                CamposDePagina.clicar(pagina, botao.nth(i), sel.get("receita.fechar_menu"), "fechar o menu", TELA, 10000);
                return;
            }
        }
    }

    public Page abrirReinf(String textoServico) {
        return abrirReinf(textoServico, Duration.ofSeconds(60));
    }

    /** Pesquisa o serviço, confere que há um único resultado e o abre. Devolve a aba nova do Reinf. */
    public Page abrirReinf(String textoServico, Duration timeout) {
        int timeoutMs = (int) timeout.toMillis();
        // Se a página já está no resultado da busca com exatamente este serviço, clica nele sem pesquisar de novo.
        Locator jaListados = pagina.locator(sel.get("receita.bloco_servico"));
        if (jaListados.count() > 0) {
            List<Integer> compativeis = servicosCompativeis(jaListados, new ArrayList<>());
            if (compativeis.size() == 1) {
                return abrirAba(jaListados.nth(compativeis.get(0)).locator(sel.get("receita.titulo_servico")).first(), timeoutMs);
            }
        }
        Locator campo = focarBusca();
        // Se já houver texto pesquisado, o teclado escreveria ao lado dele: limpa antes de digitar.
        try {
            campo.fill("", new Locator.FillOptions().setTimeout(2000));
        } catch (PlaywrightException e) {
            // campo que não aceita fill: o Control+A abaixo limpa
        }
        pagina.keyboard().press("Control+A");
        pagina.keyboard().press("Backspace");
        // Teclas de verdade (a barra reage a keyup/keydown): a primeira letra devagar, com uma pausa; o restante rápido.
        pagina.keyboard().type(textoServico.substring(0, 1));
        pagina.waitForTimeout(PAUSA_APOS_PRIMEIRA_LETRA_MS);
        pagina.keyboard().type(textoServico.substring(1), new Keyboard.TypeOptions().setDelay(ATRASO_DEMAIS_LETRAS_MS));
        pagina.waitForTimeout(400); // deixa a barra assentar (ela filtra sugestões enquanto digita)
        if (!campo.inputValue().strip().equals(textoServico)) {
            throw CamposDePagina.parou(TELA, "pesquisar o serviço",
                    "O texto da pesquisa não ficou na barra de pesquisa. " + diagnosticoBusca());
        }
        pagina.keyboard().press("Enter");
        try {
            pagina.waitForSelector(sel.get("receita.bloco_servico"), new Page.WaitForSelectorOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA, "pesquisar o serviço",
                    "A pesquisa não trouxe resultado (a aba está em: " + host(pagina.url()) + ")");
        }
        Locator blocos = pagina.locator(sel.get("receita.bloco_servico"));
        List<String> titulos = new ArrayList<>();
        List<Integer> escolhidos = servicosCompativeis(blocos, titulos);
        if (escolhidos.size() != 1) {
            throw CamposDePagina.parou(TELA, "pesquisar o serviço", "Esperava 1 serviço com '" + sel.get("receita.servico_titulo")
                    + "' no título e achei " + escolhidos.size() + ". Resultados da pesquisa: " + String.join("; ", titulos));
        }
        return abrirAba(blocos.nth(escolhidos.get(0)).locator(sel.get("receita.titulo_servico")).first(), timeoutMs);
    }

    /** Os blocos do resultado da busca que têm o título e a descrição esperados; {@code titulos} recebe todos os títulos. */
    private List<Integer> servicosCompativeis(Locator blocos, List<String> titulos) {
        List<Integer> escolhidos = new ArrayList<>();
        String tituloEsperado = normalizar(sel.get("receita.servico_titulo"));
        String descricaoEsperada = normalizar(sel.get("receita.servico_descricao"));
        for (int i = 0; i < blocos.count(); i++) {
            String titulo = normalizar(blocos.nth(i).locator(sel.get("receita.titulo_servico")).first().textContent());
            String descricao = normalizar(blocos.nth(i).locator(sel.get("receita.descricao_servico")).first().textContent());
            titulos.add(titulo);
            if (titulo.contains(tituloEsperado) && descricao.startsWith(descricaoEsperada)) {
                escolhidos.add(i);
            }
        }
        return escolhidos;
    }

    /** Clica no link do serviço e devolve a aba nova que ele abre. */
    private Page abrirAba(Locator link, int timeoutMs) {
        return pagina.context().waitForPage(new BrowserContext.WaitForPageOptions().setTimeout(timeoutMs),
                () -> CamposDePagina.clicar(pagina, link, sel.get("receita.titulo_servico"), "abrir o serviço", TELA, 10000));
    }

    /** Põe o foco na barra de pesquisa: clique direto; se não der, pela lupa; se não der, foco por script. Nenhuma tentativa espera mais de 5 s. */
    private Locator focarBusca() {
        Locator campo = pagina.locator(sel.get("receita.busca"));
        if (campo.count() == 0) {
            throw CamposDePagina.parou(TELA, "pesquisar o serviço", "Não achei a barra de pesquisa da Receita nesta página");
        }
        Locator alvo = campo.first();
        try {
            if (!alvo.isVisible()) {
                Locator lupa = pagina.locator(sel.get("receita.abrir_busca") + ":visible");
                if (lupa.count() > 0) {
                    lupa.first().click(new Locator.ClickOptions().setTimeout(5000));
                }
            }
            alvo.click(new Locator.ClickOptions().setTimeout(5000));
            return alvo;
        } catch (PlaywrightException e) {
            // cai no foco por script; o texto vai pelo teclado
        }
        alvo.evaluate("e => e.focus()");
        return alvo;
    }

    /** O que há com a barra de pesquisa: quantos elementos, o tamanho e o que está por cima do centro dela. */
    private String diagnosticoBusca() {
        try {
            return String.valueOf(pagina.evaluate("s => { const els = document.querySelectorAll(s);"
                    + " if (!els.length) return 'a barra não existe nesta página';"
                    + " const r = els[0].getBoundingClientRect();"
                    + " const topo = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);"
                    + " const nome = topo ? topo.tagName.toLowerCase() + '.' + String(topo.className).slice(0, 50) : 'nada';"
                    + " return `elementos com esse id: ${els.length}; tamanho: ${Math.round(r.width)}x${Math.round(r.height)}; `"
                    + " + `por cima do centro: ${nome}`; }", sel.get("receita.busca")));
        } catch (PlaywrightException e) {
            return "sem diagnóstico";
        }
    }

    /** Sem acento, sem diferença de maiúsculas e com os espaços colapsados (para comparar títulos). */
    static String normalizar(String texto) {
        String t = texto == null ? "" : texto;
        String semAcento = Normalizer.normalize(t, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");
        return semAcento.replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }

    private static String host(String url) {
        try {
            String h = URI.create(url).getHost();
            return h == null ? "?" : h;
        } catch (IllegalArgumentException e) {
            return "?";
        }
    }

    /** Só o formato do texto (letras viram X, dígitos 9), para diagnóstico sem expor CNPJ nem nome. */
    private static String formaCurta(String texto) {
        String f = CamposDePagina.forma(texto.replaceAll("\\s+", " ").strip());
        return f.length() > 80 ? f.substring(0, 80) : f;
    }

    public void conferirBoasVindas(String cnpj) {
        conferirBoasVindas(cnpj, Duration.ofSeconds(90));
    }

    /**
     * A página do Reinf (esta página) diz "Bem vindo !" e, no {@code app-home}, "&lt;CNPJ&gt; - &lt;nome&gt;" com o CNPJ do
     * batalhão? Senão, para. A linha do CNPJ pode chegar depois do "Bem vindo !": espera ela aparecer. Aceita o CNPJ com ou
     * sem máscara, em qualquer lugar do texto.
     */
    public void conferirBoasVindas(String cnpj, Duration timeout) {
        String home = sel.get("reinf.boas_vindas");
        int timeoutMs = (int) timeout.toMillis();
        try {
            pagina.waitForSelector(home + ":has-text('Bem')", new Page.WaitForSelectorOptions().setTimeout(timeoutMs));
        } catch (PlaywrightException e) {
            throw CamposDePagina.parou(TELA_REINF, "abrir o Reinf", "A tela de boas-vindas do Reinf não apareceu. "
                    + "Faça a autenticação na aba nova e rode de novo");
        }
        try {
            pagina.waitForFunction("([s, r]) => { const e = document.querySelector(s);"
                    + " return !!e && new RegExp(r).test(e.textContent); }", List.of(home, REGEX_CNPJ),
                    new Page.WaitForFunctionOptions().setTimeout(Math.min(timeoutMs, 30000)));
        } catch (PlaywrightException e) {
            String texto = pagina.locator(home).first().textContent();
            throw CamposDePagina.parou(TELA_REINF, "conferir o contribuinte",
                    "Não achei, nas boas-vindas do Reinf, o CNPJ do batalhão. Formato lido: " + formaCurta(texto == null ? "" : texto));
        }
        String texto = pagina.locator(home).first().textContent();
        Matcher m = Pattern.compile(REGEX_CNPJ).matcher(texto == null ? "" : texto);
        boolean achou = false;
        while (m.find()) {
            achou |= m.group().replaceAll("\\D", "").equals(cnpj);
        }
        if (!achou) {
            throw CamposDePagina.parou(TELA_REINF, "conferir o contribuinte",
                    "O Reinf abriu para outro CNPJ, não o do batalhão informado");
        }
    }
}
