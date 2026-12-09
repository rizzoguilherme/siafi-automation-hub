package br.tesouraria.siafi.core.telas;

import java.util.Optional;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;

/**
 * A UG em que o usuário está logado, lida do cabeçalho do SIAFI ("Código da UG:"), que aparece em todas as telas. Só
 * leitura: trocar de UG é coisa do usuário. A UG faz parte da chave da NE nos dados locais (o mesmo número de NE existe
 * em UGs diferentes).
 */
public final class UgReader {
    private static final Pattern UG = Pattern.compile("\\d{6}");

    private UgReader() {}

    /** Os 6 dígitos da UG logada; vazio se o cabeçalho não está na tela ou não tem uma UG reconhecível. */
    public static Optional<String> lerLogada(Navegador navegador) {
        if (!navegador.existe("menu.ug_logada")) {
            return Optional.empty();
        }
        return interpretar(navegador.texto("menu.ug_logada"));
    }

    static Optional<String> interpretar(String texto) {
        String digitos = texto == null ? "" : texto.replaceAll("\\D", "");
        return UG.matcher(digitos).matches() ? Optional.of(digitos) : Optional.empty();
    }
}
