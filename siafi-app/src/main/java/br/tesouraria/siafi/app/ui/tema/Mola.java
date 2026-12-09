package br.tesouraria.siafi.app.ui.tema;

import javafx.animation.Interpolator;

/**
 * Curva de mola levemente subamortecida (resposta ao degrau, razão de amortecimento 0,8): chega rápido e passa do
 * ponto em no máximo uns 2%. Normalizada para valer 0 em t=0 e 1 em t=1. Matemática pura, sem tela.
 */
public final class Mola {
    private static final double ZETA = 0.8;
    private static final double OMEGA = 7.0;
    private static final double OMEGA_AMORTECIDO = OMEGA * Math.sqrt(1 - ZETA * ZETA);
    private static final double FASE = ZETA / Math.sqrt(1 - ZETA * ZETA);
    private static final double ERRO_FINAL = 1 - bruta(1);
    private static final Interpolator INTERPOLADOR = new Interpolator() {
        @Override
        protected double curve(double t) {
            return valor(t);
        }
    };

    private Mola() {}

    private static double bruta(double t) {
        return 1 - Math.exp(-ZETA * OMEGA * t) * (Math.cos(OMEGA_AMORTECIDO * t) + FASE * Math.sin(OMEGA_AMORTECIDO * t));
    }

    /** O valor da curva para t em [0, 1]. */
    public static double valor(double t) {
        return bruta(t) + ERRO_FINAL * t;
    }

    public static Interpolator interpolador() {
        return INTERPOLADOR;
    }
}
