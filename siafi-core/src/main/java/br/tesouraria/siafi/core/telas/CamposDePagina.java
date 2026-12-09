package br.tesouraria.siafi.core.telas;

import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import java.util.List;
import java.util.Locale;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.Texto;

/**
 * Cliques e campos das telas fora do SIAFI (Receita, EFD-Reinf), direto sobre o {@link Page}. Espelha
 * scripts/siafi_core/campos.py: espera curta, erro que diz o passo e o estado do elemento, preenchimento conferido.
 * Nunca clica em controle de envio do Reinf (ver {@link #ROTULOS_PROIBIDOS}): o envio é do usuário.
 */
final class CamposDePagina {
    /** Rótulos que a ferramenta nunca clica na Receita/Reinf, já normalizados. */
    static final List<String> ROTULOS_PROIBIDOS = List.of("CONCLUIR E ENVIAR", "SALVAR RASCUNHO");
    private static final String LER_ROTULOS = "e => [e.value, e.textContent, e.alt, e.title,"
            + " e.getAttribute && e.getAttribute('aria-label')].filter(x => typeof x === 'string')"
            + ".map(x => x.trim()).filter(x => x).join(' | ')";
    private static final String ESTADO = "s => { const e = document.querySelector(s); if (!e) return 'o campo não existe na tela';"
            + " const r = e.getBoundingClientRect();"
            + " return `visível: ${r.width > 0 && r.height > 0}; habilitado: ${!e.disabled}; somente leitura: ${!!e.readOnly}`; }";
    private static final String POR_CIMA = "s => { const e = document.querySelector(s); if (!e) return 'o elemento não existe';"
            + " const r = e.getBoundingClientRect(); const t = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);"
            + " return t ? t.tagName.toLowerCase() + '.' + String(t.className).slice(0, 50) : 'nada'; }";

    private CamposDePagina() {}

    static ParadaNoSiafiException parou(String tela, String passo, String detalhe) {
        return new ParadaNoSiafiException(tela + ", " + passo + ": " + detalhe, null);
    }

    /** Só o formato (letras viram X, dígitos viram 9), para diagnóstico sem expor CNPJ, valor nem nome. */
    static String forma(String valor) {
        String f = valor.replaceAll("[\\p{L}]", "X").replaceAll("\\d", "9");
        return f.length() > 40 ? f.substring(0, 40) : f;
    }

    static String estadoCampo(Page pagina, String seletor) {
        try {
            return String.valueOf(pagina.evaluate(ESTADO, seletor));
        } catch (PlaywrightException e) {
            return "sem diagnóstico";
        }
    }

    static String porCima(Page pagina, String seletor) {
        try {
            return String.valueOf(pagina.evaluate(POR_CIMA, seletor));
        } catch (PlaywrightException e) {
            return "sem diagnóstico";
        }
    }

    static boolean visivel(Page pagina, String seletor) {
        Locator campo = pagina.locator(seletor);
        return campo.count() > 0 && campo.first().isVisible();
    }

    /** Clica com espera curta. Se não completar, para dizendo o passo, o estado do elemento e o que está por cima. */
    static void clicar(Page pagina, String seletor, String passo, String tela, int timeoutMs) {
        clicar(pagina, pagina.locator(seletor).first(), seletor, passo, tela, timeoutMs);
    }

    /** Clica no localizador, depois de recusar rótulo proibido; {@code seletorDiagnostico} só serve para explicar o erro. */
    static void clicar(Page pagina, Locator alvo, String seletorDiagnostico, String passo, String tela, int timeoutMs) {
        try {
            clicarGuardado(alvo, passo, tela, timeoutMs);
        } catch (PlaywrightException e) {
            throw new ParadaNoSiafiException(tela + ", " + passo + ": Não consegui clicar (" + estadoCampo(pagina, seletorDiagnostico)
                    + "; por cima do centro: " + porCima(pagina, seletorDiagnostico) + ")", null);
        }
    }

    /** Como {@link #clicar(Page, Locator, String, String, String, int)}, para botões achados por papel/nome: o erro é {@code mensagem}. */
    static void clicarComMensagem(Locator alvo, String passo, String tela, String mensagem, int timeoutMs) {
        try {
            clicarGuardado(alvo, passo, tela, timeoutMs);
        } catch (PlaywrightException e) {
            throw parou(tela, passo, mensagem);
        }
    }

    private static void clicarGuardado(Locator alvo, String passo, String tela, int timeoutMs) {
        ElementHandle elemento = alvo.elementHandle(new Locator.ElementHandleOptions().setTimeout(timeoutMs));
        try {
            String rotulo = Texto.normalizar(String.valueOf(elemento.evaluate(LER_ROTULOS)));
            for (String proibido : ROTULOS_PROIBIDOS) {
                if (rotulo.contains(proibido)) {
                    throw parou(tela, passo, "Recusei clicar em um controle proibido (" + proibido.toLowerCase(Locale.ROOT) + ")");
                }
            }
            elemento.click(new ElementHandle.ClickOptions().setTimeout(timeoutMs));
        } finally {
            elemento.dispose();
        }
    }

    /**
     * Preenche e relê o campo. Se a máscara estragou o texto, limpa e digita tecla a tecla uma vez; se ainda assim não
     * ficar igual, para (nunca segue com valor errado). Com {@code soDigitos} compara só os dígitos.
     */
    static void preencher(Page pagina, String seletor, String valor, String passo, String tela, boolean soDigitos) {
        String esperado = soDigitos ? valor.replaceAll("\\D", "") : valor;
        String lido;
        try {
            Locator campo = pagina.locator(seletor).first();
            campo.fill(valor, new Locator.FillOptions().setTimeout(8000));
            lido = campo.inputValue();
            if (!comparavel(lido, soDigitos).equals(esperado)) {
                campo.fill("", new Locator.FillOptions().setTimeout(8000));
                campo.pressSequentially(esperado, new Locator.PressSequentiallyOptions().setTimeout(8000));
                lido = campo.inputValue();
            }
        } catch (PlaywrightException e) {
            throw parou(tela, passo, "Não consegui preencher o campo (" + estadoCampo(pagina, seletor) + ")");
        }
        if (!comparavel(lido, soDigitos).equals(esperado)) {
            throw parou(tela, passo, "Um campo não ficou com o valor esperado depois de preencher (formato esperado: "
                    + forma(valor) + "; ficou: " + forma(lido) + ")");
        }
    }

    private static String comparavel(String lido, boolean soDigitos) {
        return soDigitos ? lido.replaceAll("\\D", "") : lido;
    }

    /** Escolhe a opção {@code valor} do select. Espera até 5 s as opções carregarem; se não vier, lista as que existem. */
    @SuppressWarnings("unchecked")
    static void escolher(Page pagina, String seletor, String valor, String passo, String tela) {
        List<List<String>> opcoes = List.of();
        boolean achou = false;
        for (int i = 0; i < 10 && !achou; i++) {
            try {
                opcoes = (List<List<String>>) pagina.locator(seletor).first().locator("option")
                        .evaluateAll("els => els.map(e => [e.value, e.textContent.trim()])");
            } catch (PlaywrightException e) {
                opcoes = List.of();
            }
            achou = opcoes.stream().anyMatch(o -> o.get(0).equals(valor));
            if (!achou) {
                pagina.waitForTimeout(500);
            }
        }
        if (!achou) {
            String existentes = opcoes.isEmpty() ? "nenhuma opção" : String.join(", ", opcoes.stream()
                    .map(o -> (o.get(0).isEmpty() ? "(vazio)" : o.get(0)) + "=" + o.get(1)).toList());
            throw parou(tela, passo, "A opção '" + valor + "' não existe na lista (opções: " + existentes + "; "
                    + estadoCampo(pagina, seletor) + ")");
        }
        try {
            pagina.selectOption(seletor, valor, new Page.SelectOptionOptions().setTimeout(8000));
        } catch (PlaywrightException e) {
            throw parou(tela, passo, "Não consegui escolher a opção (" + estadoCampo(pagina, seletor) + ")");
        }
    }
}
