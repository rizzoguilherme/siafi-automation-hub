package br.tesouraria.siafi.core.conexao;

import java.time.LocalTime;
import java.util.Optional;

/**
 * A última UG que a ferramenta leu numa tela do SIAFI, com a hora. Serve só para mostrar ao usuário: nenhum fluxo
 * decide nada por ela (cada um relê a UG na tela).
 */
public final class UltimaUg {
    public record Leitura(String ug, LocalTime hora) {}

    private static volatile Leitura ultima;

    private UltimaUg() {}

    public static void lida(String ug) {
        if (ug != null && !ug.isBlank()) {
            ultima = new Leitura(ug.strip(), LocalTime.now());
        }
    }

    /** O Chrome fechou ou o SIAFI voltou ao login: a UG lida antes não diz mais nada. */
    public static void esquecer() {
        ultima = null;
    }

    public static Optional<Leitura> ler() {
        return Optional.ofNullable(ultima);
    }
}
