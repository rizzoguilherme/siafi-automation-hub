package br.tesouraria.siafi.app.ui.tema;

/** Razão de contraste WCAG 2.x entre duas cores "#rrggbb". */
public final class Contraste {
    private Contraste() {}

    public static double razao(String corA, String corB) {
        double a = luminancia(corA);
        double b = luminancia(corB);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminancia(String hex) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return 0.2126 * canal((rgb >> 16) & 0xff) + 0.7152 * canal((rgb >> 8) & 0xff) + 0.0722 * canal(rgb & 0xff);
    }

    private static double canal(int valor) {
        double c = valor / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
