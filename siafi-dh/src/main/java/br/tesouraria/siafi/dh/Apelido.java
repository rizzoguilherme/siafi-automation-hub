package br.tesouraria.siafi.dh;

import br.tesouraria.siafi.core.texto.Texto;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class Apelido {
    private static final Set<String> SUFIXOS = Set.of("LTDA", "ME", "EPP", "S/A", "S.A.", "SA", "-");

    private Apelido() {}

    /** Quanto sobra para o apelido em NF.número.APELIDO, pela NF de número mais longo; nunca abaixo de 0. */
    public static int tamanhoMaximo(int limite, Collection<NotaFiscal> nfs) {
        int maiorNumero = nfs.stream().mapToInt(nf -> nf.numero().length()).max().orElse(0);
        return Math.max(0, limite - ("NF." + "0".repeat(maiorNumero) + ".").length());
    }

    /** Como sugerir(nome), mas cabendo em tamanhoMaximo: tira palavras inteiras do fim; se a primeira não cabe, corta. */
    public static String sugerir(String nomeFavorecido, int tamanhoMaximo) {
        if (tamanhoMaximo <= 0) {
            return "";
        }
        List<String> palavras = new ArrayList<>(List.of(sugerir(nomeFavorecido).split("-")));
        String junto = String.join("-", palavras);
        while (junto.length() > tamanhoMaximo && palavras.size() > 1) {
            palavras.remove(palavras.size() - 1);
            junto = String.join("-", palavras);
        }
        if (junto.length() > tamanhoMaximo) {
            junto = junto.substring(0, tamanhoMaximo).replaceAll("-+$", "");
        }
        return junto;
    }

    /** Maiúsculas, sem acento, sem sufixo societário nas pontas e com as palavras unidas por traço. */
    public static String sugerir(String nomeFavorecido) {
        String normalizado = Texto.normalizar(nomeFavorecido);
        List<String> palavras = new ArrayList<>(normalizado.isEmpty() ? List.of() : List.of(normalizado.split(" ")));
        while (palavras.size() > 1 && SUFIXOS.contains(palavras.get(palavras.size() - 1))) {
            palavras.remove(palavras.size() - 1);
        }
        return String.join("-", palavras).replaceAll("[^A-Z0-9-]+", "-").replaceAll("-{2,}", "-")
                .replaceAll("^-|-$", "");
    }
}
