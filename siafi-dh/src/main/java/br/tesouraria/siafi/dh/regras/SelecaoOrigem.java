package br.tesouraria.siafi.dh.regras;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.core.telas.LinhaDh;

/** Escolha da DH de origem entre as NPs de um credor: da mais nova para a mais antiga, a primeira que a regra aceitar. */
public final class SelecaoOrigem {
    private static final Pattern NP = Pattern.compile("^(\\d{4})NP(\\d+)$");

    private SelecaoOrigem() {}

    /** {@code pagina} (a partir de 1) e {@code linha} (a partir de 0, na página) localizam a DH na lista do CONDH. */
    public record Candidata(int pagina, int linha, LinhaDh dh, int ano, long sequencia) {}

    public record Escolha(Candidata candidata, List<String> avisos) {}

    public static List<Candidata> candidatasEmOrdem(List<LinhaDh> lista) {
        return candidatasEmOrdemPaginadas(List.of(lista));
    }

    /** Candidatas de uma página só ({@code pagina} a partir de 1), da mais nova para a mais antiga. */
    public static List<Candidata> candidatasDaPagina(int pagina, List<LinhaDh> linhas) {
        List<Candidata> resultado = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            Matcher m = NP.matcher(Texto.normalizar(linhas.get(i).documentoHabil()));
            if (m.matches()) {
                resultado.add(new Candidata(pagina, i, linhas.get(i), Integer.parseInt(m.group(1)),
                        Long.parseLong(m.group(2))));
            }
        }
        resultado.sort(Comparator.comparingInt(Candidata::ano).thenComparingLong(Candidata::sequencia).reversed());
        return List.copyOf(resultado);
    }

    /** Candidatas de todas as páginas da lista (índice 0 = página 1), da mais nova para a mais antiga. */
    public static List<Candidata> candidatasEmOrdemPaginadas(List<List<LinhaDh>> paginas) {
        List<Candidata> resultado = new ArrayList<>();
        for (int p = 0; p < paginas.size(); p++) {
            List<LinhaDh> lista = paginas.get(p);
            for (int i = 0; i < lista.size(); i++) {
                Matcher m = NP.matcher(Texto.normalizar(lista.get(i).documentoHabil()));
                if (m.matches()) {
                    resultado.add(new Candidata(p + 1, i, lista.get(i), Integer.parseInt(m.group(1)),
                            Long.parseLong(m.group(2))));
                }
            }
        }
        resultado.sort(Comparator.comparingInt(Candidata::ano).thenComparingLong(Candidata::sequencia).reversed());
        return List.copyOf(resultado);
    }

    /** Cada recusada vira um aviso com o motivo; a primeira aceita encerra a busca. Vazio se nenhuma serve. */
    public static Optional<Escolha> escolher(List<Candidata> ordem, Function<Candidata, Avaliacao> avaliar) {
        return escolher(ordem, avaliar, escolha -> true);
    }

    /**
     * Como {@link #escolher(List, Function)}, mas a candidata aceita pela regra ainda passa por {@code confirmar}
     * (o usuário): se ele recusar, vira aviso e a busca segue para a próxima.
     */
    public static Optional<Escolha> escolher(List<Candidata> ordem, Function<Candidata, Avaliacao> avaliar,
                                             Predicate<Escolha> confirmar) {
        List<String> avisos = new ArrayList<>();
        for (Candidata candidata : ordem) {
            Avaliacao avaliacao = avaliar.apply(candidata);
            if (avaliacao.aceita()) {
                Escolha escolha = new Escolha(candidata, List.copyOf(avisos));
                if (confirmar.test(escolha)) {
                    return Optional.of(escolha);
                }
                avisos.add("A " + candidata.dh().documentoHabil() + " foi recusada por você como origem.");
                continue;
            }
            avisos.add("A " + candidata.dh().documentoHabil() + " foi recusada como origem: "
                    + String.join(" ", avaliacao.motivos()));
        }
        return Optional.empty();
    }
}
