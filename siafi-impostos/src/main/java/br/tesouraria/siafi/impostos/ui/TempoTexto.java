package br.tesouraria.siafi.impostos.ui;

/** Texto de durações para o usuário: "45 s" ou "4 min 12 s" (arredonda ao segundo mais próximo). */
public final class TempoTexto {
    private TempoTexto() {}

    public static String duracao(long ms) {
        long s = Math.max(0, (ms + 500) / 1000);
        return s < 60 ? s + " s" : (s / 60) + " min " + (s % 60) + " s";
    }

    /** Estimativa do que falta, arredondada a 5 s: "~30 s", "~3 min 10 s". */
    public static String estimativa(long ms) {
        long s = Math.max(0, Math.round(ms / 5000.0) * 5);
        return "~" + duracao(s * 1000);
    }
}
