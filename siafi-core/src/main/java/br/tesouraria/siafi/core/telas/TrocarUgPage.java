package br.tesouraria.siafi.core.telas;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.conexao.UltimaUg;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Troca de UG do SIAFI (menu Configurar Acesso > Trocar UG). Só abre o formulário, lê a lista e clica em Confirmar
 * Alteração: conferir que a troca valeu e decidir se troca é de {@link GarantirUg}, que só age com a confirmação do
 * usuário. Chaves de seletor em trocaug.properties. As mensagens de parada não trazem o número de nenhuma UG.
 */
public final class TrocarUgPage {
    private static final String TELA = "Trocar UG";
    private static final Pattern UG = Pattern.compile("\\d{6}");

    private final Navegador navegador;

    public TrocarUgPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** A UG do cabeçalho (6 números, aparece em todas as telas); vazio se o cabeçalho não está na página. */
    public String lerUgAtual() {
        if (!navegador.existe("trocaug.ug_atual")) return "";
        Matcher m = UG.matcher(navegador.texto("trocaug.ug_atual"));
        String ug = m.find() ? m.group() : "";
        UltimaUg.lida(ug);
        return ug;
    }

    /** Passa o mouse em Configurar Acesso, clica em Trocar UG e espera o formulário. Só navegação. */
    public void abrir() {
        if (!navegador.existe("trocaug.menu_configurar")) {
            throw parou("abrir pelo menu", "O menu Configurar Acesso não está na tela. Volte à tela inicial do SIAFI "
                    + "e tente de novo; nada foi trocado");
        }
        navegador.passarMouse("trocaug.menu_configurar");
        navegador.clicar("trocaug.menu_trocar");
        if (!navegador.aguardarVisivel("trocaug.select")) {
            throw parou("abrir pelo menu", "A tela de troca de UG não apareceu; nada foi trocado");
        }
    }

    /** As UGs da lista, na ordem, sem repetir (o SIAFI repete a UG atual, marcada). */
    public List<String> ugsDisponiveis() {
        List<String> ugs = new ArrayList<>();
        for (String opcao : navegador.opcoes("trocaug.select", 0)) {
            String valor = opcao.contains("=") ? opcao.substring(0, opcao.indexOf('=')) : opcao;
            if (UG.matcher(valor).matches() && !ugs.contains(valor)) ugs.add(valor);
        }
        return ugs;
    }

    /**
     * Escolhe a UG e clica em Confirmar Alteração, uma vez. Para antes de clicar se a UG não tem 6 números ou não está
     * na lista. Não confere o resultado.
     */
    public void trocarPara(String ug) {
        if (ug == null || !UG.matcher(ug).matches()) {
            throw parou("escolher a UG", "A UG deve ter 6 números; nada foi trocado");
        }
        if (!ugsDisponiveis().contains(ug)) {
            throw parou("escolher a UG", "A UG não está entre as que o seu acesso permite; nada foi trocado");
        }
        navegador.selecionar("trocaug.select", ug);
        navegador.clicar("trocaug.confirmar");
    }

    /**
     * O que o SIAFI respondeu na própria página (mensagem JSF e janela de aviso/erro), só leitura; nulo se não há. Serve
     * à parada depois do Confirmar Alteração: CLAUDE.md manda mostrar o que o SIAFI respondeu.
     */
    public String lerRespostaDoSiafi() {
        List<String> partes = new ArrayList<>();
        if (navegador.aparece("siafi.mensagem")) partes.add(navegador.texto("siafi.mensagem"));
        if (navegador.aparece("siafi.modal")) {
            partes.add(navegador.existe("siafi.modal_texto") ? navegador.texto("siafi.modal_texto") : "aviso do SIAFI");
        }
        partes.removeIf(String::isBlank);
        return partes.isEmpty() ? null : String.join(" | ", partes);
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException(TELA + ", " + passo + ": " + mensagem, null);
    }
}
