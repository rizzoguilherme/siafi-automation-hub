package br.tesouraria.siafi.app.ui.tema;

import javafx.util.Duration;

/** Valores de projeto da interface. As cores vêm das telas salvas do SIAFI (docs/telas-siafi). */
public final class Tokens {
    private Tokens() {}

    public static final String MARINHO_PROFUNDO = "#002b4a";
    public static final String MARINHO = "#14344f";
    public static final String ACO = "#3d6689";
    public static final String PETROLEO = "#529cad";
    public static final String PETROLEO_CLARO = "#6badbd";
    public static final String DOURADO = "#e5c64f";
    public static final String DOURADO_CLARO = "#f0e68c";
    public static final String PAPEL = "#f3f6f9";
    public static final String OK = "#006400";
    public static final String PAROU = "#8b0000";

    /** Tema escuro, paleta Grafite e safira (tema.css, .root.escuro). */
    public static final String ESCURO_FUNDO = "#16171a";
    public static final String ESCURO_CARTAO = "#1f2125";
    public static final String ESCURO_CAMPO = "#2a2d33";
    public static final String ESCURO_TEXTO = "#ececee";
    public static final String ESCURO_TEXTO_SUAVE = "#a4a9b3";
    public static final String ESCURO_SAFIRA = "#2c5aa0";
    public static final String ESCURO_DESTAQUE = "#d9b84a";
    public static final String ESCURO_OK = "#72c48e";
    public static final String ESCURO_PAROU = "#f08c8c";

    public static final Duration CURTA = Duration.millis(120);
    public static final Duration MEDIA = Duration.millis(200);
    public static final Duration LONGA = Duration.millis(320);
}
