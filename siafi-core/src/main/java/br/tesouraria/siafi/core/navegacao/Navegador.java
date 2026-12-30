package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.texto.Texto;

/**
 * Único ponto de acesso à página do SIAFI. Só executa as ações das listas abaixo, recusa rótulos proibidos,
 * usa timeout curto em tudo e converte qualquer problema em ParadaNoSiafiException. Nunca repete uma ação sozinho.
 */
public final class Navegador {
    /** Rótulos que a ferramenta nunca clica por nenhuma chave (regras de segurança do CLAUDE.md), já normalizados. */
    static final List<String> ROTULOS_PROIBIDOS = List.of(
            "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "REGISTRAR", "ALTERAR", "CANCELAR", "EXCLUIR",
            // "Descartar" é o cancelar do SIAFI nas telas do incdh.
            "DESCARTAR");
    /** Onde um controle pode trazer o rótulo; o mesmo elemento que é lido é o que é clicado. */
    private static final String LER_ROTULOS = "e => [e.value, e.textContent, e.alt, e.title,"
            + " e.getAttribute && e.getAttribute('aria-label')].filter(x => typeof x === 'string')"
            + ".map(x => x.trim()).filter(x => x).join(' | ')";
    private static final Pattern TEXT_AREA_MAX_LENGTH = Pattern.compile("textAreaMaxLength\\(\\s*this\\s*,\\s*(\\d+)\\s*\\)");
    private static final Duration AUSENCIA_MAXIMA = Duration.ofMillis(1500);
    /** A mensagem do SIAFI já está na tela quando a rede acalma; basta uma espera curta para conferir. */
    private static final Duration ESPERA_MENSAGEM_MAXIMA = Duration.ofMillis(400);

    private static final Duration FATIA_DA_ESPERA = Duration.ofMillis(150);
    /** Tempo máximo de espera (best-effort) pela rede ociosa. */
    private static final Duration REDE_MAXIMA = Duration.ofSeconds(3);

    /** Com {@code -Dsiafi.tempos=true} cada espera longa vai para a saída de erro (só a chave do seletor e a duração). */
    private static final boolean MEDIR_TEMPOS = Boolean.getBoolean("siafi.tempos");

    private final Page pagina;
    private final Seletores seletores;
    private final GuardaDialogos dialogos;
    private final Duration limite;
    private final Duration ausencia;
    /** Com limite curto (testes) a espera pela mensagem encolhe junto: no máximo um quarto do limite. */
    private final Duration esperaMensagem;
    private final Permissions permissoes;

    public Navegador(Page pagina, Seletores seletores, GuardaDialogos dialogos, Duration limite,
                     Permissions permissoes) {
        this.permissoes = permissoes;
        this.pagina = pagina;
        this.seletores = seletores;
        this.dialogos = dialogos;
        this.limite = limite;
        Duration quarto = limite.dividedBy(4);
        this.esperaMensagem = quarto.compareTo(ESPERA_MENSAGEM_MAXIMA) < 0 ? quarto : ESPERA_MENSAGEM_MAXIMA;
        this.ausencia = limite.compareTo(AUSENCIA_MAXIMA) < 0 ? limite : AUSENCIA_MAXIMA;
        pagina.setDefaultTimeout(limite.toMillis());
    }

    // ---- leitura -------------------------------------------------------------------------------------------

    /** O título da página atual (só leitura): a janela usa para confirmar que a conexão funciona. */
    public String titulo() {
        return executar("pagina.titulo", pagina::title);
    }

    public boolean existe(String chave) {
        dialogos.limpar();
        return aguardar(chave, localizar(chave, null).first(), WaitForSelectorState.ATTACHED, ausencia);
    }

    public boolean existe(String chave, int linha) {
        dialogos.limpar();
        return aguardar(chave, localizar(chave, linha).first(), WaitForSelectorState.ATTACHED, ausencia);
    }

    /** Se a caixa de marcar está marcada (só leitura). */
    public boolean marcado(String chave) {
        Locator alvo = localizar(chave, null).first();
        return executar(chave, () -> alvo.isChecked(new Locator.IsCheckedOptions().setTimeout(ms(limite))));
    }

    public boolean aparece(String chave) {
        dialogos.limpar();
        return aguardar(chave, localizar(chave, null).first(), WaitForSelectorState.VISIBLE, ausencia);
    }

    /** Como {@link #aparece(String)} para uma chave com {@code {linha}} (a partir de 0). */
    public boolean aparece(String chave, int linha) {
        dialogos.limpar();
        return aguardar(chave, localizar(chave, linha).first(), WaitForSelectorState.VISIBLE, ausencia);
    }

    /** Opções de uma lista, como {@code valor=texto} (só leitura): serve para dizer ao usuário o que a lista tem. */
    public List<String> opcoes(String chave, int linha) {
        Locator alvo = localizar(chave, linha).first();
        return executar(chave, () -> {
            Object lidas = alvo.locator("option").evaluateAll(
                    "els => els.map(e => (e.value || '(vazio)') + '=' + e.textContent.trim())");
            List<String> lista = new ArrayList<>();
            if (lidas instanceof List<?> itens) {
                for (Object item : itens) {
                    lista.add(String.valueOf(item));
                }
            }
            return lista;
        });
    }

    /**
     * Os trechos de texto de uma área da tela (só leitura): o texto visível do elemento e de cada descendente, mais os
     * valores dos campos e listas dentro dele. Serve para conferir o que o SIAFI mostra quando a linha confirmada
     * vira texto sem ids de leitura. Trechos de 3000 caracteres ou mais (a página inteira) são descartados.
     */
    public List<String> trechosDaArea(String chave) {
        Locator alvo = localizar(chave, null).first();
        if (!existe(chave)) {
            return List.of();
        }
        return executar(chave, () -> {
            Object lidas = alvo.evaluate("raiz => [raiz, ...raiz.querySelectorAll('*:not(script):not(style)')].map(e =>"
                    + " (e.innerText || '') + ' ' + [...e.querySelectorAll('input,select')].map(i => i.value).join(' '))"
                    + ".filter(t => t.length < 3000)");
            List<String> lista = new ArrayList<>();
            if (lidas instanceof List<?> itens) {
                for (Object item : itens) {
                    lista.add(String.valueOf(item));
                }
            }
            return lista;
        });
    }

    /**
     * O texto visível de uma área seguido do {@code id=valor} de cada campo e lista dentro dela (só leitura), para
     * diagnóstico: quem chama troca os dígitos antes de mostrar. Vazio se a área não existe.
     */
    public String resumoDaArea(String chave) {
        if (!existe(chave)) {
            return "";
        }
        Locator alvo = localizar(chave, null).first();
        return executar(chave, () -> String.valueOf(alvo.evaluate("e => (e.innerText || '') + ' || '"
                + " + [...e.querySelectorAll('input,select')].map(i => (i.id.split(':').pop()) + '=' + i.value).join(' ')")));
    }

    /** Conta os elementos um a um (a contagem direta do Playwright não tem timeout e travaria com um diálogo aberto). */
    public int contar(String chave) {
        dialogos.limpar();
        int quantos = 0;
        while (aguardar(chave, localizar(chave, null).nth(quantos), WaitForSelectorState.ATTACHED, ausencia)) {
            quantos++;
        }
        return quantos;
    }

    /**
     * Conta quantos elementos há, sabendo quantos se espera: espera só o de número {@code esperado} aparecer (volta
     * na hora se já está) e lê a contagem uma vez, sem a espera de ausência do {@link #contar(String)}. Se o esperado
     * não aparecer, espera o {@code ausencia} e devolve o que há; quem chama compara com o esperado e para.
     */
    public int contarExatamente(String chave, int esperado) {
        long inicio = System.nanoTime();
        try {
            return contarExatamenteSemMedir(chave, esperado);
        } finally {
            medir("contarExatamente " + chave, inicio);
        }
    }

    private int contarExatamenteSemMedir(String chave, int esperado) {
        dialogos.limpar();
        if (esperado > 0) {
            aguardar(chave, localizar(chave, null).nth(esperado - 1), WaitForSelectorState.ATTACHED, ausencia);
        }
        if (dialogos.pendente().isPresent()) {
            throw parou(chave);
        }
        Locator todos = localizar(chave, null);
        try {
            return todos.count();
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
    }

    public String texto(String chave) {
        return lerTexto(chave, localizar(chave, null));
    }

    public String texto(String chave, int linha) {
        return lerTexto(chave, localizar(chave, linha));
    }

    public String valor(String chave) {
        return valorDe(chave, null);
    }

    /** Como {@link #valor(String)} para uma chave com {@code {linha}} (linha da tabela, a partir de 0). */
    public String valor(String chave, int linha) {
        return valorDe(chave, linha);
    }

    private String valorDe(String chave, Integer linha) {
        Locator alvo = localizar(chave, linha).first();
        return executar(chave, () -> alvo.inputValue(new Locator.InputValueOptions().setTimeout(ms(limite))));
    }

    // ---- ações (listas fechadas) ---------------------------------------------------------------------------

    public void clicar(String chave) {
        clicarCom(chave, null);
    }

    public void clicar(String chave, int linha) {
        clicarCom(chave, linha);
    }

    /**
     * Espera, até o limite, o elemento estar na página, visível, habilitado e parado no mesmo lugar em duas leituras
     * seguidas (só leitura, nada é clicado nem digitado). O SIAFI redesenha trechos da tela depois de uma ação (ex.: o
     * Pré-Doc, depois do Confirmar) e agir antes disso falha. Se não ficar pronto a tempo, para sem ter agido.
     */
    public void aguardarPronto(String chave) {
        aguardarProntoEm(chave, null);
    }

    public void aguardarPronto(String chave, int linha) {
        aguardarProntoEm(chave, linha);
    }

    private void aguardarProntoEm(String chave, Integer linha) {
        dialogos.limpar();
        Locator alvo = localizar(chave, linha).first();
        long fim = System.nanoTime() + limite.toNanos();
        String anterior = null;
        while (true) {
            try {
                String agora = null;
                if (alvo.isVisible() && alvo.isEnabled(new Locator.IsEnabledOptions().setTimeout(ms(limite)))) {
                    var caixa = alvo.boundingBox(new Locator.BoundingBoxOptions().setTimeout(ms(limite)));
                    agora = caixa == null ? null : caixa.x + "," + caixa.y + "," + caixa.width + "," + caixa.height;
                }
                if (agora != null && agora.equals(anterior)) {
                    return;
                }
                anterior = agora;
            } catch (TimeoutError e) {
                anterior = null;
            } catch (PlaywrightException e) {
                if (!desanexado(e)) {
                    throw conexaoPerdida(e, chave);
                }
                anterior = null;
            }
            conferirDialogoPendente(chave);
            if (System.nanoTime() >= fim) {
                throw new ParadaNoSiafiException("Tela inesperada: " + chave + " não ficou pronto a tempo (presente, "
                        + "visível, habilitado e parado). Nada foi clicado nem digitado; confira a tela do SIAFI.", null);
            }
            pagina.waitForTimeout(150);
        }
    }

    /**
     * Passa o mouse por cima de um item (só navegação, como um clique de leitura): abre submenus do SIAFI que só
     * aparecem com o mouse em cima ("Configurar Acesso"). Só chaves de {@code cliques}; não clica em nada.
     */
    public void passarMouse(String chave) {
        exigir(permissoes.cliques(), Set.of(), chave, "Passar o mouse");
        Locator alvo = localizar(chave, null).first();
        executar(chave, () -> {
            alvo.hover(new Locator.HoverOptions().setTimeout(ms(limite)));
            return null;
        });
    }

    public void digitar(String chave, String valor) {
        digitarEm(chave, null, valor);
    }

    /** Como {@link #digitar(String, String)} para uma chave com {@code {linha}} (a partir de 0). */
    public void digitar(String chave, int linha, String valor) {
        digitarEm(chave, linha, valor);
    }

    private void digitarEm(String chave, Integer linha, String valor) {
        digitarEm(chave, linha, valor, false);
    }

    private void digitarEm(String chave, Integer linha, String valor, boolean teclaATecla) {
        exigir(permissoes.campos(), permissoes.camposEscrita(), chave, "Campo");
        if (permissoes.camposEscrita().contains(chave)) {
            conferirAbaUnica();
        }
        aguardarProntoEm(chave, linha);
        Locator alvo = localizar(chave, linha).first();
        executar(chave, () -> {
            if (teclaATecla || CAMPOS_COM_MASCARA_DE_VALOR.contains(chave)) {
                // A máscara do SIAFI (valores e subelemento) não aceita o valor de uma vez: limpa e digita tecla a tecla.
                alvo.fill("", new Locator.FillOptions().setTimeout(ms(limite)));
                alvo.pressSequentially(valor,
                        new Locator.PressSequentiallyOptions().setTimeout(ms(limite)));
            } else {
                alvo.fill(valor, new Locator.FillOptions().setTimeout(ms(limite)));
            }
            return null;
        });
    }

    private static final java.util.Set<String> CAMPOS_COM_MASCARA_DE_VALOR = java.util.Set.of(
            "incdh.basicos.origem.valor", "incdh.principal.valor_total", "incdh.pagamento.valor_favorecido",
            // Percentual do popup de cálculo (maxlength 5, "0,00"): máscara de valor, só dígitos, preenche da direita.
            "incdh.deducao.popup_percentual",
            // maskedInput('99'): o fill não dispara as teclas da máscara e o campo volta vazio.
            "incdh.principal.subelemento",
            // Campo "página" do CONDH: setMask('9999'), mesma limitação do subelemento.
            "condh.lista.pagina_input",
            // NP de recolhimento da DARF (impostos): valores com a mesma máscara.
            "pso.item.valor", "incdh_darf.recolhimento.valor", "incdh_darf.recolhimento.base");

    public void selecionar(String chave, String valor) {
        selecionarEm(chave, null, valor);
    }

    /** Como {@link #selecionar(String, String)} para uma chave com {@code {linha}} (a partir de 0). */
    public void selecionar(String chave, int linha, String valor) {
        selecionarEm(chave, linha, valor);
    }

    private void selecionarEm(String chave, Integer linha, String valor) {
        exigir(permissoes.listas(), permissoes.listasEscrita(), chave, "Lista");
        if (permissoes.listasEscrita().contains(chave)) {
            conferirAbaUnica();
        }
        Locator alvo = localizar(chave, linha).first();
        executar(chave, () -> {
            alvo.selectOption(valor, new Locator.SelectOptionOptions().setTimeout(ms(limite)));
            return null;
        });
        aguardarAjaxTerminar();
    }

    /**
     * Tira o foco do campo (como um Tab) e dá ao SIAFI um tempo para terminar o que o blur dispara (ex.: o empenho
     * recarrega o subelemento por A4J). O NETWORKIDLE não serve aqui: ele só acontece uma vez por página. Só campos
     * já permitidos para digitação; não clica em nada.
     */
    public void sairDoCampo(String chave) {
        sairDoCampoEm(chave, null);
    }

    public void sairDoCampo(String chave, int linha) {
        sairDoCampoEm(chave, linha);
    }

    private void sairDoCampoEm(String chave, Integer linha) {
        exigir(permissoes.campos(), permissoes.camposEscrita(), chave, "Campo");
        Locator alvo = localizar(chave, linha).first();
        long inicio = System.nanoTime();
        // Em vez de uma espera fixa, acompanha as requisições que o blur dispara: segue quando não há nenhuma aberta e
        // ficou quieto por ESPERA_APOS_SAIR_DO_CAMPO. O teto é o limite de espera (no máximo TETO_APOS_SAIR_DO_CAMPO).
        Duration teto = limite.compareTo(TETO_APOS_SAIR_DO_CAMPO) < 0 ? limite : TETO_APOS_SAIR_DO_CAMPO;
        aguardarRequisicoes(() -> executar(chave, () -> {
            alvo.blur(new Locator.BlurOptions().setTimeout(ms(limite)));
            return null;
        }), ESPERA_APOS_SAIR_DO_CAMPO, teto);
        medir("sairDoCampo " + chave + " (espera por requisições)", inicio);
        aguardarCarregamento();
    }

    private static final Duration ESPERA_APOS_SAIR_DO_CAMPO = Duration.ofMillis(500);
    private static final Duration TETO_APOS_SAIR_DO_CAMPO = Duration.ofSeconds(3);

    /** Digita e relê o campo: se o SIAFI não guardou exatamente o digitado (sem contar espaços), para. */
    public void digitarConferindo(String chave, String valor) {
        digitarConferindoEm(chave, null, valor);
    }

    /** Como {@link #digitarConferindo(String, String)} para uma chave com {@code {linha}} (a partir de 0). */
    public void digitarConferindo(String chave, int linha, String valor) {
        digitarConferindoEm(chave, linha, valor);
    }

    private void digitarConferindoEm(String chave, Integer linha, String valor) {
        digitarEm(chave, linha, valor);
        // Um diálogo aberto pela própria digitação (oninput/onchange) seria limpo pela releitura: para antes.
        conferirDialogoPendente(chave);
        // O fim da digitação pode disparar uma requisição que redesenha a linha: relê só depois que ela terminar.
        aguardarAjaxTerminar();
        String lido = valorDe(chave, linha);
        if (!semEspacos(lido).equals(semEspacos(valor))) {
            throw new ParadaNoSiafiException("O campo " + chave + " não guardou o valor digitado.",
                    "digitado: " + valor + " | lido: " + lido);
        }
    }

    /**
     * Conta contábil com máscara do SIAFI (ex.: {@code 1.1.5.6.1.01.00}): o SIAFI deixa os dígitos fixos preenchidos e os
     * demais como {@code _}. Digita tecla a tecla só o que falta, se o que já está bate com a conta esperada, e relê. A
     * máscara esvazia o campo ao sair dele se sobrar {@code _}, por isso nunca se digita pela metade. Campo sem {@code _}
     * (já completo) segue o caminho comum de digitar e conferir.
     */
    public void digitarConta(String chave, int linha, String esperada) {
        exigir(permissoes.campos(), permissoes.camposEscrita(), chave, "Campo");
        String atual = valorDe(chave, linha).strip();
        if (!atual.contains("_")) {
            digitarConferindoEm(chave, linha, esperada);
            return;
        }
        String faltam = digitosQueFaltam(chave, atual, esperada);
        if (permissoes.camposEscrita().contains(chave)) {
            conferirAbaUnica();
        }
        Locator alvo = localizar(chave, linha).first();
        // Digita só o que falta: refazer depois de uma digitação parcial erraria a conta, por isso não repete.
        executarUmaVez(chave, () -> {
            alvo.focus(new Locator.FocusOptions().setTimeout(ms(limite)));
            alvo.pressSequentially(faltam, new Locator.PressSequentiallyOptions().setTimeout(ms(limite)));
            return null;
        });
        conferirDialogoPendente(chave);
        aguardarAjaxTerminar();
        String lido = valorDe(chave, linha).strip();
        if (!lido.equals(esperada)) {
            throw new ParadaNoSiafiException("O campo " + chave + " não guardou a conta digitada.",
                    "digitado (só os dígitos que faltavam): " + faltam + " | esperado: " + esperada + " | lido: " + lido);
        }
    }

    private static String digitosQueFaltam(String chave, String atual, String esperada) {
        if (atual.length() != esperada.length()) {
            throw new ParadaNoSiafiException("O campo " + chave + " não tem o formato esperado da conta.",
                    "esperado: " + esperada + " | lido: " + atual);
        }
        StringBuilder faltam = new StringBuilder();
        for (int i = 0; i < atual.length(); i++) {
            char lido = atual.charAt(i);
            char certo = esperada.charAt(i);
            if (lido == '_') {
                if (!Character.isDigit(certo)) {
                    throw new ParadaNoSiafiException("O campo " + chave + " não tem o formato esperado da conta.",
                            "esperado: " + esperada + " | lido: " + atual);
                }
                faltam.append(certo);
            } else if (lido != certo) {
                throw new ParadaNoSiafiException("O SIAFI já preencheu em " + chave + " dígitos que não batem com a tabela.",
                        "esperado: " + esperada + " | lido: " + atual);
            }
        }
        return faltam.toString();
    }

    /**
     * Digita só dígitos num campo numérico e relê: aceita zeros à esquerda que o SIAFI acrescente (compara como
     * número), mas qualquer outra diferença para.
     */
    public void digitarNumeroConferindo(String chave, String digitos) {
        if (!digitos.matches("\\d+")) {
            throw new IllegalArgumentException("Só dígitos em " + chave);
        }
        digitarEm(chave, null, digitos);
        conferirDialogoPendente(chave);
        String lido = valorDe(chave, null).strip();
        if (!lido.matches("\\d+")
                || !lido.replaceFirst("^0+(?=\\d)", "").equals(digitos.replaceFirst("^0+(?=\\d)", ""))) {
            throw new ParadaNoSiafiException("O campo " + chave + " não guardou o número digitado.",
                    "digitado: " + digitos + " | lido: " + lido);
        }
    }

    /**
     * Preenche e relê o campo (espelha {@code campos.preencher} do laboratório Python): digita de uma vez e, se a máscara
     * do SIAFI estragou o texto (valores, códigos, datas), limpa e digita tecla a tecla uma única vez. Se ainda assim o
     * campo não ficar igual (com {@code soDigitos}, comparando só os dígitos), para: nunca segue com valor errado. A
     * mensagem diz o formato esperado e o lido (dígitos viram 9, letras X), sem expor o conteúdo. Devolve o valor lido.
     *
     * @param contexto o que identifica o passo na mensagem de erro (ex.: "Pré-Doc de DARF (preencher o Processo)")
     */
    public String preencherConferindo(String chave, String valor, boolean soDigitos, String contexto) {
        return preencherConferindoEm(chave, null, valor, soDigitos, contexto);
    }

    /** Como {@link #preencherConferindo(String, String, boolean, String)} para uma chave com {@code {linha}}. */
    public String preencherConferindo(String chave, int linha, String valor, boolean soDigitos, String contexto) {
        return preencherConferindoEm(chave, linha, valor, soDigitos, contexto);
    }

    private String preencherConferindoEm(String chave, Integer linha, String valor, boolean soDigitos, String contexto) {
        String esperado = soDigitos ? valor.replaceAll("\\D", "") : valor;
        digitarEm(chave, linha, valor, false);
        conferirDialogoPendente(chave);
        aguardarAjaxTerminar();
        String lido = valorDe(chave, linha);
        if (!comparavel(lido, soDigitos).equals(esperado)) {
            digitarEm(chave, linha, esperado, true);
            conferirDialogoPendente(chave);
            aguardarAjaxTerminar();
            lido = valorDe(chave, linha);
        }
        if (!comparavel(lido, soDigitos).equals(esperado)) {
            throw new ParadaNoSiafiException(contexto + ": Um campo não ficou com o valor esperado depois de preencher (formato "
                    + "esperado: " + forma(valor) + "; ficou: " + forma(lido) + ").", null);
        }
        return lido;
    }

    private static String comparavel(String lido, boolean soDigitos) {
        return soDigitos ? lido.replaceAll("\\D", "") : lido;
    }

    /** Só o formato (dígitos viram 9, letras X), para mensagens sem CNPJ, valor nem nome. */
    private static String forma(String valor) {
        String f = valor.replaceAll("[\\p{L}]", "X").replaceAll("\\d", "9");
        return f.length() > 40 ? f.substring(0, 40) : f;
    }

    private static String semEspacos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\s+", "");
    }

    /**
     * O limite do campo: o maxlength ou, na falta dele, o número de {@code textAreaMaxLength(this, N)} no onkeyup
     * (é assim que o SIAFI limita a Observação). Vazio se o campo não declara limite.
     */
    public OptionalInt limiteDeCaracteres(String chave) {
        return limiteDe(chave, null);
    }

    /** Como {@link #limiteDeCaracteres(String)} para uma chave com {@code {linha}} (a partir de 0). */
    public OptionalInt limiteDeCaracteres(String chave, int linha) {
        return limiteDe(chave, linha);
    }

    private OptionalInt limiteDe(String chave, Integer linha) {
        Locator alvo = localizar(chave, linha).first();
        String lido = executar(chave,
                () -> alvo.getAttribute("maxlength", new Locator.GetAttributeOptions().setTimeout(ms(limite))));
        OptionalInt doMaxlength = positivo(lido);
        if (doMaxlength.isPresent()) {
            return doMaxlength;
        }
        String onkeyup = executar(chave,
                () -> alvo.getAttribute("onkeyup", new Locator.GetAttributeOptions().setTimeout(ms(limite))));
        if (onkeyup == null) {
            return OptionalInt.empty();
        }
        Matcher m = TEXT_AREA_MAX_LENGTH.matcher(onkeyup);
        return m.find() ? positivo(m.group(1)) : OptionalInt.empty();
    }

    private static OptionalInt positivo(String texto) {
        if (texto == null) {
            return OptionalInt.empty();
        }
        try {
            int maximo = Integer.parseInt(texto.strip());
            return maximo > 0 ? OptionalInt.of(maximo) : OptionalInt.empty();
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }

    public static final String AVISO_ABA_UNICA = "ATENÇÃO: mantenha só UMA aba aberta no Chrome da ferramenta, a do "
            + "SIAFI (qualquer outra aba, de qualquer site, conta). Se abrir outra durante o preenchimento, "
            + "a ferramenta trava e você precisa recomeçar.";

    /** Para se o navegador tem mais de uma aba de página (http ou file); abas em branco não contam. */
    public void conferirAbaUnica() {
        try {
            List<String> outras = pagina.context().pages().stream()
                    .filter(aba -> aba != pagina)
                    .map(Page::url)
                    .filter(url -> url.startsWith("http") || url.startsWith("file:"))
                    .map(Navegador::enderecoResumido)
                    .toList();
            if (!outras.isEmpty()) {
                throw new ParadaNoSiafiException(mensagemDeAbaExtra(outras), null);
            }
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
    }

    /**
     * "Retornar ao SIAFI": fecha as outras abas do Chrome da ferramenta (inclusive em branco) e traz a do SIAFI para a
     * frente; sem nenhuma aba do SIAFI, deixa uma aba só e a leva ao endereço fixo de login (ver {@link AbasAlheias}).
     * Só com a permissão {@link Permissions#FECHAR_ABAS_ALHEIAS} e, para abrir o login, também
     * {@link Permissions#ABRIR_SIAFI}, conferidas antes de fechar qualquer aba (os Impostos; a DH não as tem). Não chama
     * {@link #conferirAbaUnica()}: serve justamente para sair de várias abas.
     */
    public AbasAlheias.Resultado fecharAbasAlheias() {
        exigir(permissoes.operacoes(), Permissions.FECHAR_ABAS_ALHEIAS, "Operação");
        try {
            // a aba ligada pode ter sido fechada pelo usuário: as outras abas continuam no mesmo contexto
            List<Page> abas = pagina.context().pages();
            if (AbasAlheias.precisaAbrirSiafi(abas)) {
                exigir(permissoes.operacoes(), Permissions.ABRIR_SIAFI, "Operação");
            }
            return AbasAlheias.fechar(abas, pagina);
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
    }

    /**
     * A parada por aba extra, para o usuário: o site de cada outra aba com página (sem caminho nem parâmetros) e o que
     * fazer. Abas em branco não contam e podem ficar.
     */
    static String mensagemDeAbaExtra(List<String> sitesDasOutras) {
        String sites = String.join(", ", sitesDasOutras);
        return (sitesDasOutras.size() == 1
                ? "Há outra aba com página aberta no Chrome da ferramenta: " + sites + ". Feche essa aba"
                : "Há outras " + sitesDasOutras.size() + " abas com página abertas no Chrome da ferramenta: " + sites
                        + ". Feche essas abas")
                + " (abas em branco podem ficar) e clique no mesmo botão de novo. A ferramenta trabalha numa aba só,"
                + " a do SIAFI.";
    }

    /** Só o site da aba (sem caminho nem parâmetros, que podem ter dados do usuário). */
    private static String enderecoResumido(String url) {
        if (url.startsWith("file:")) {
            return "arquivo local";
        }
        int inicio = url.indexOf("://");
        String semEsquema = inicio >= 0 ? url.substring(inicio + 3) : url;
        int fim = semEsquema.indexOf('/');
        return fim >= 0 ? semEsquema.substring(0, fim) : semEsquema;
    }

    /** Vai a uma transação pelo campo de comando do SIAFI, como o usuário faria. */
    public void irPara(String transacao) {
        exigir(permissoes.transacoes(), transacao, "Transação");
        // Uma mensagem que já estava na tela (ex.: AT0053 de uma pesquisa sem resultado, que quem chamou tratou) some
        // quando a transação abre: espera sumir, para não confundi-la com uma resposta nova. Se não sumir, vale a regra
        // de sempre (a mensagem do SIAFI vence e a ferramenta para).
        // Vale para os dois lugares onde o SIAFI mostra mensagem: a página e o iframe do CONNE.
        List<String> mensagensAntigas = Stream.of("siafi.mensagem", "conne.mensagem").filter(this::existe).toList();
        digitar("menu.comando", transacao);
        clicar("menu.botao_ir");
        for (String chave : mensagensAntigas) {
            aguardar(chave, localizar(chave, null).first(), WaitForSelectorState.DETACHED, limite);
        }
        aguardarResultado(switch (transacao) {
            case "condh" -> "condh.filtro.localizar_contendo_documento";
            case "incdh" -> "incdh.tipo_documento";
            default -> "conne.filtro.ano";
        });
    }

    /**
     * Espera a rede acalmar (sem exigir: o SIAFI mantém requisições abertas) e para se o SIAFI mostrou uma mensagem
     * de erro ou aviso (com o texto dela).
     */
    public void aguardarCarregamento() {
        long inicio = System.nanoTime();
        conferirDialogoPendente("carregamento da página");
        aguardarRedeAcalmar();
        conferirMensagemDoSiafi();
        medir("aguardarCarregamento", inicio);
    }

    private static void medir(String rotulo, long inicioNanos) {
        if (MEDIR_TEMPOS) {
            System.err.println("[tempo] " + rotulo + ": " + (System.nanoTime() - inicioNanos) / 1_000_000 + " ms");
        }
    }

    /**
     * Depois de uma ação: espera até o limite o elemento esperado OU uma mensagem do SIAFI aparecer. A mensagem do
     * SIAFI sempre vence (para com o texto dela). Devolve se o elemento esperado apareceu; quem chama decide o que
     * fazer quando não apareceu.
     */
    public boolean aguardarResultado(String chaveEsperada) {
        return aguardarUmDe(chaveEsperada).isPresent();
    }

    /**
     * Como {@link #aguardarResultado}, mas aceita mais de um resultado possível (por exemplo, a lista ou o detalhe
     * aberto direto). Devolve a chave que apareceu, ou vazio se nenhuma apareceu até o limite.
     */
    public Optional<String> aguardarUmDe(String... chaves) {
        conferirDialogoPendente(String.join(" ou ", chaves));
        aguardarRedeAcalmar();
        // O Playwright não aceita locators de iframe dentro de um "ou": uma busca combinada na página principal e outra
        // dentro do iframe do CONNE, alternadas em fatias curtas até o limite.
        List<String> naPaginaChaves = new ArrayList<>();
        List<String> noIframeChaves = new ArrayList<>();
        for (String chave : chaves) {
            boolean noConne = chave.startsWith("conne.") && !chave.equals("conne.frame");
            (noConne ? noIframeChaves : naPaginaChaves).add(chave);
        }
        naPaginaChaves.add("siafi.mensagem");
        noIframeChaves.add("conne.mensagem");
        Locator naPagina = combinar(false, naPaginaChaves);
        Locator noIframe = combinar(true, noIframeChaves);
        String rotulo = String.join(" ou ", chaves);
        long fim = System.nanoTime() + limite.toNanos();
        boolean algumApareceu = false;
        do {
            algumApareceu = aguardar(rotulo, naPagina, WaitForSelectorState.ATTACHED, FATIA_DA_ESPERA)
                    || aguardar(rotulo, noIframe, WaitForSelectorState.ATTACHED, FATIA_DA_ESPERA);
        } while (!algumApareceu && System.nanoTime() < fim);
        conferirMensagemDoSiafi();
        // Se só apareceu a mensagem, ela já parou a leitura acima; aqui o que apareceu foi um elemento esperado.
        if (!algumApareceu) {
            return Optional.empty();
        }
        for (String chave : chaves) {
            if (aguardar(chave, localizar(chave, null).first(), WaitForSelectorState.ATTACHED, esperaMensagem)) {
                return Optional.of(chave);
            }
        }
        return Optional.empty();
    }

    /**
     * Espera depois de uma ação que abre um elemento (painel, advertência, campo) que precisa ficar VISÍVEL, não só
     * presente. Para se há um diálogo pendente, espera a rede e espera o elemento até o limite; uma mensagem do SIAFI
     * sempre vence (para com o texto dela, mesmo que o elemento também tenha aparecido). Devolve se o elemento ficou
     * visível; quem chama decide o que fazer quando não ficou.
     */
    public boolean aguardarVisivel(String chave) {
        return aguardarVisivelEm(chave, null);
    }

    /** Como {@link #aguardarVisivel(String)} para uma chave com {@code {linha}} (a partir de 0). */
    public boolean aguardarVisivel(String chave, int linha) {
        return aguardarVisivelEm(chave, linha);
    }

    private boolean aguardarVisivelEm(String chave, Integer linha) {
        conferirDialogoPendente(chave);
        aguardarRedeAcalmar();
        Locator alvo = localizar(chave, linha).first();
        Locator mensagem = localizar("siafi.mensagem", null).first();
        long fim = System.nanoTime() + limite.toNanos();
        boolean visivel = false;
        boolean comMensagem = false;
        do {
            visivel = aguardar(chave, alvo, WaitForSelectorState.VISIBLE, FATIA_DA_ESPERA);
            if (!visivel) {
                comMensagem = aguardar("siafi.mensagem", mensagem, WaitForSelectorState.ATTACHED, FATIA_DA_ESPERA);
            }
        } while (!visivel && !comMensagem && System.nanoTime() < fim);
        conferirMensagemDoSiafi();
        return visivel;
    }

    private Locator combinar(boolean noIframe, List<String> chaves) {
        Locator junto = null;
        for (String chave : chaves) {
            String seletor = seletores.get(chave);
            Locator um = (noIframe
                    ? pagina.frameLocator(seletores.get("conne.frame")).locator(seletor)
                    : pagina.locator(seletor)).first();
            junto = junto == null ? um : junto.or(um);
        }
        // O "ou" de dois elementos presentes dá dois resultados: o waitFor exige um só.
        return junto.first();
    }

    /** NETWORKIDLE é só uma ajuda: a tela do Angular/A4J pode nem abrir documento novo, e a rede pode nunca acalmar. */
    private void aguardarRedeAcalmar() {
        Duration espera = limite.compareTo(REDE_MAXIMA) < 0 ? limite : REDE_MAXIMA;
        try {
            pagina.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(ms(espera)));
        } catch (TimeoutError e) {
            if (dialogos.pendente().isPresent()) {
                throw parou("carregamento da página");
            }
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
        aguardarAjaxTerminar();
    }

    /**
     * O NETWORKIDLE só acontece uma vez por página; as requisições A4J do SIAFI (empenho, subelemento, liquidado)
     * acendem o indicador "Processando" ({@code ajaxStatusMainframe.start}). Espera ele sumir (best-effort: se ficar
     * preso, as conferências seguintes é que param). Sem o indicador na página, volta na hora.
     */
    private void aguardarAjaxTerminar() {
        Duration espera = limite.compareTo(REDE_MAXIMA) < 0 ? limite : REDE_MAXIMA;
        try {
            pagina.locator("[id='ajaxStatusMainframe.start']").first().waitFor(
                    new Locator.WaitForOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.HIDDEN)
                            .setTimeout(ms(espera)));
        } catch (TimeoutError e) {
            if (dialogos.pendente().isPresent()) {
                throw parou("carregamento da página");
            }
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
    }

    /**
     * Espelha {@code executar_e_esperar_ajax} do laboratório Python: registra os ouvintes de requisição, executa a
     * ação (ex.: escolher um combo) que faz o SIAFI redesenhar a tela e devolve quando não há requisição aberta e
     * passou o tempo {@code quieto}. Passado o {@code limiteDaEspera}, devolve do mesmo jeito: quem chama confere os
     * valores antes de seguir.
     */
    public void aguardarRequisicoes(Runnable acao, Duration quieto, Duration limiteDaEspera) {
        long[] abertas = {0};
        long[] ultimo = {System.nanoTime()};
        Consumer<Request> aoIniciar = r -> {
            abertas[0]++;
            ultimo[0] = System.nanoTime();
        };
        Consumer<Request> aoTerminar = r -> {
            abertas[0] = Math.max(0, abertas[0] - 1);
            ultimo[0] = System.nanoTime();
        };
        pagina.onRequest(aoIniciar);
        pagina.onRequestFinished(aoTerminar);
        pagina.onRequestFailed(aoTerminar);
        try {
            acao.run();
            ultimo[0] = System.nanoTime();
            long fim = System.nanoTime() + limiteDaEspera.toNanos();
            while (System.nanoTime() < fim) {
                if (abertas[0] == 0 && System.nanoTime() - ultimo[0] >= quieto.toNanos()) {
                    return;
                }
                pagina.waitForTimeout(50);
            }
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        } finally {
            try {
                pagina.offRequest(aoIniciar);
                pagina.offRequestFinished(aoTerminar);
                pagina.offRequestFailed(aoTerminar);
            } catch (PlaywrightException ignorado) {
                // página já fechada: nada a desligar
            }
        }
    }

    // ---- internos ------------------------------------------------------------------------------------------

    private void clicarCom(String chave, Integer linha) {
        String esperado = permissoes.cliquesEscrita().get(chave);
        if (esperado == null) {
            exigir(permissoes.cliques(), Set.of(), chave, "Clique");
        } else {
            conferirAbaUnica();
        }
        aguardarProntoEm(chave, linha);
        Locator alvo = localizar(chave, linha).first();
        executarUmaVez(chave, () -> {
            ElementHandle elemento = null;
            Object lido = null;
            // Só a obtenção do botão e a leitura do rótulo (nada é clicado ainda) repetem se o SIAFI redesenhar o botão
            // no meio (ex.: o Pré-Doc, depois do Confirmar). O clique em si nunca é repetido.
            for (int tentativa = 1; elemento == null; tentativa++) {
                try {
                    elemento = alvo.elementHandle(new Locator.ElementHandleOptions().setTimeout(ms(limite)));
                    lido = elemento.evaluate(LER_ROTULOS);
                } catch (PlaywrightException e) {
                    if (elemento != null) {
                        elemento.dispose();
                        elemento = null;
                    }
                    if (e instanceof TimeoutError || !desanexado(e) || tentativa >= 3) {
                        throw e;
                    }
                    pagina.waitForTimeout(300);
                }
            }
            try {
                // Defesa extra: se o SIAFI mudar e o seletor passar a apontar para outro botão, não clica.
                String rotulo = lido == null ? "" : lido.toString();
                String normalizado = Texto.normalizar(rotulo);
                for (String proibido : ROTULOS_PROIBIDOS) {
                    if (normalizado.contains(proibido)) {
                        throw new ParadaNoSiafiException("Recusei clicar em um controle proibido (" + chave + ").", rotulo);
                    }
                }
                if (esperado != null && !normalizado.contains(esperado)) {
                    throw new ParadaNoSiafiException("Recusei clicar em um controle proibido (" + chave
                            + "): o rótulo não é o esperado (" + esperado + ").", rotulo);
                }
                // Um diálogo que abriu enquanto o rótulo era lido para antes do clique, com o texto dele.
                conferirDialogoPendente(chave);
                try {
                    elemento.click(new ElementHandle.ClickOptions().setTimeout(ms(limite)));
                } catch (TimeoutError e) {
                    // O clique pode já ter chegado ao SIAFI: nada é repetido e o usuário precisa conferir a tela.
                    throw ParadaNoSiafiException.cliqueSemResposta("O clique (" + chave + ") pode já ter sido feito no SIAFI, mas a tela não "
                            + "respondeu a tempo. Confira a tela antes de qualquer outra ação; nada foi repetido.",
                            dialogos.pendente().orElse(null));
                }
            } finally {
                elemento.dispose();
            }
            return null;
        });
    }

    /** O Playwright diz que o elemento saiu da página (o SIAFI redesenhou o trecho) antes de agir sobre ele. */
    private static boolean desanexado(PlaywrightException e) {
        return e.getMessage() != null && e.getMessage().contains("not attached to the DOM");
    }

    private static void exigir(Set<String> permitidos, String chave, String tipo) {
        exigir(permitidos, Set.of(), chave, tipo);
    }

    private static void exigir(Set<String> permitidos, Set<String> deEscrita, String chave, String tipo) {
        if (!permitidos.contains(chave) && !deEscrita.contains(chave)) {
            throw new IllegalArgumentException(tipo + " não permitido: " + chave);
        }
    }

    /** Um diálogo aberto por uma ação anterior não é limpo pelas esperas: elas param e mostram o texto dele. */
    private void conferirDialogoPendente(String onde) {
        if (dialogos.pendente().isPresent()) {
            throw parou(onde);
        }
    }

    private Locator localizar(String chave, Integer linha) {
        String seletor = linha == null ? seletores.get(chave) : seletores.get(chave, linha);
        if (chave.startsWith("conne.") && !chave.equals("conne.frame")) {
            return pagina.frameLocator(seletores.get("conne.frame")).locator(seletor);
        }
        return pagina.locator(seletor);
    }

    private String lerTexto(String chave, Locator localizador) {
        Locator alvo = localizador.first();
        return executar(chave, () -> {
            String texto = alvo.textContent(new Locator.TextContentOptions().setTimeout(ms(limite)));
            return texto == null ? "" : texto.strip();
        });
    }

    /**
     * O SIAFI mostra erros e avisos no bloco "mensagens" (telas JSF, como o CONDH) e num componente de mensagem
     * dentro do iframe (CONNE). Qualquer mensagem em qualquer um dos dois para a ferramenta.
     */
    private void conferirMensagemDoSiafi() {
        if (dialogos.pendente().isPresent()) {
            throw parou("mensagem do SIAFI");
        }
        for (String chave : List.of("siafi.mensagem", "conne.mensagem")) {
            Locator mensagem = localizar(chave, null);
            int presentes;
            try {
                presentes = mensagem.count();
            } catch (PlaywrightException e) {
                throw conexaoPerdida(e);
            }
            if (presentes > 0) {
                String texto = executar(chave,
                        () -> mensagem.first().textContent(new Locator.TextContentOptions().setTimeout(ms(limite))));
                throw new ParadaNoSiafiException("O SIAFI mostrou uma mensagem de erro ou aviso.",
                        texto == null ? "" : texto.strip());
            }
        }
        conferirPainelModal();
    }

    /** Um painel modal visível do SIAFI (alerta ou erro) para tudo, com o texto dele. Os botões dele nunca são clicados. */
    private void conferirPainelModal() {
        if (!seletores.chaves().contains("siafi.modal")) {
            return;
        }
        Locator modal = localizar("siafi.modal", null);
        if (executar("siafi.modal", modal::count) > 0) {
            Locator mensagem = localizar("siafi.modal_texto", null);
            Locator fonte = executar("siafi.modal_texto", mensagem::count) > 0 ? mensagem.first() : modal.first();
            String texto = executar("siafi.modal",
                    () -> fonte.textContent(new Locator.TextContentOptions().setTimeout(ms(limite))));
            throw new ParadaNoSiafiException("O SIAFI abriu um painel de aviso ou erro (não foi fechado).",
                    texto == null ? "" : texto.strip().replaceAll("\\s+", " "));
        }
    }

    private boolean aguardar(String chave, Locator alvo, WaitForSelectorState estado, Duration espera) {
        try {
            alvo.waitFor(new Locator.WaitForOptions().setState(estado).setTimeout(ms(espera)));
            return true;
        } catch (TimeoutError e) {
            if (dialogos.pendente().isPresent()) {
                throw parou(chave);
            }
            return false;
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e);
        }
    }

    /**
     * Executa uma leitura ou uma escrita que pode ser refeita sem efeito extra (ler, preencher o campo inteiro, tirar o
     * foco). Se o SIAFI redesenhar o trecho no meio ("not attached to the DOM"), refaz até o limite, relocalizando o
     * elemento. Cliques não passam por aqui: ver {@link #executarUmaVez}.
     */
    private <T> T executar(String chave, Supplier<T> acao) {
        dialogos.limpar();
        long fim = System.nanoTime() + limite.toNanos();
        while (true) {
            try {
                return acao.get();
            } catch (TimeoutError e) {
                throw parou(chave);
            } catch (PlaywrightException e) {
                if (!desanexado(e) || System.nanoTime() >= fim) {
                    throw conexaoPerdida(e, chave);
                }
                pagina.waitForTimeout(150);
            }
        }
    }

    /** Como {@link #executar}, mas sem nunca refazer: para ações que podem já ter tido efeito (o clique). */
    private <T> T executarUmaVez(String chave, Supplier<T> acao) {
        dialogos.limpar();
        try {
            return acao.get();
        } catch (TimeoutError e) {
            throw parou(chave);
        } catch (PlaywrightException e) {
            throw conexaoPerdida(e, chave);
        }
    }

    private ParadaNoSiafiException parou(String chave) {
        Optional<String> aviso = dialogos.pendente();
        if (aviso.isPresent()) {
            return new ParadaNoSiafiException("O SIAFI mostrou um aviso e a leitura parou em " + chave + ".", aviso.get());
        }
        return new ParadaNoSiafiException("Tela inesperada: não consegui ler " + chave + " a tempo. Confira a tela do SIAFI.", null);
    }

    private static ParadaNoSiafiException conexaoPerdida(PlaywrightException e) {
        return conexaoPerdida(e, null);
    }

    /** {@code chave} é o campo ou botão em que o erro ocorreu (null se não há um); só aparece na mensagem. */
    private static ParadaNoSiafiException conexaoPerdida(PlaywrightException e, String chave) {
        String motivo = motivoDoPlaywright(e.getMessage());
        return new ParadaNoSiafiException("Perdi a conexão com a aba do SIAFI"
                + (chave == null ? "" : " em " + chave) + " (" + e.getClass().getSimpleName()
                + (motivo.isEmpty() ? "" : ": " + motivo) + ").", null);
    }

    /**
     * Resume a mensagem do Playwright para uma linha. Erros vindos do navegador chegam como {@code Error {} seguido de
     * {@code message='...'} e {@code name='...'}: a primeira linha sozinha não diz nada, então usa essas duas. Distingue
     * aba fechada de navegação no meio da leitura.
     */
    static String motivoDoPlaywright(String mensagem) {
        if (mensagem == null || mensagem.isBlank()) {
            return "";
        }
        String texto = null;
        String nome = null;
        for (String linha : mensagem.strip().split("\\R")) {
            String l = linha.strip();
            if (texto == null && l.startsWith("message='")) {
                texto = l.substring("message='".length()).replaceAll("'$", "");
            } else if (nome == null && l.startsWith("name='")) {
                nome = l.substring("name='".length()).replaceAll("'$", "");
            }
        }
        String motivo = texto == null ? mensagem.strip().split("\\R", 2)[0]
                : (nome == null ? texto : nome + " - " + texto);
        return motivo.length() > 200 ? motivo.substring(0, 200) + "..." : motivo;
    }

    private static double ms(Duration duracao) {
        return duracao.toMillis();
    }
}
