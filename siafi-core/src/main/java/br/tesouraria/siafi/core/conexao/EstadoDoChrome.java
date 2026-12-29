package br.tesouraria.siafi.core.conexao;

import java.util.List;

/** O que dá para saber do Chrome da ferramenta só pela lista de abas dele, sem se ligar a nenhuma. */
public record EstadoDoChrome(Chrome chrome, Siafi siafi) {

    public enum Chrome { FECHADO, SEM_JANELA, ABERTO, PORTA_DE_OUTRO_PROGRAMA }

    /** ABERTO diz só que há uma página do SIAFI fora da tela de login; a sessão pode ter caído nela. */
    public enum Siafi { FECHADO, NO_LOGIN, ABERTO }

    private static final String CAMINHO_DO_LOGIN = "/pages/security/login";

    public static final EstadoDoChrome FECHADO = new EstadoDoChrome(Chrome.FECHADO, Siafi.FECHADO);

    static EstadoDoChrome dasAbas(List<String> enderecos) {
        if (enderecos.isEmpty()) {
            return new EstadoDoChrome(Chrome.SEM_JANELA, Siafi.FECHADO);
        }
        List<String> doSiafi = enderecos.stream().filter(SelecaoAba::ehSiafi).toList();
        Siafi siafi = doSiafi.isEmpty() ? Siafi.FECHADO
                : doSiafi.stream().allMatch(e -> e.contains(CAMINHO_DO_LOGIN)) ? Siafi.NO_LOGIN : Siafi.ABERTO;
        return new EstadoDoChrome(Chrome.ABERTO, siafi);
    }
}
