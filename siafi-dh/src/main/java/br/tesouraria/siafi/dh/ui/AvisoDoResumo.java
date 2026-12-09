package br.tesouraria.siafi.dh.ui;

/**
 * Um aviso do resumo do Conferir separado em título curto e texto, para a janela mostrar cada aviso num cartão que dá
 * para bater o olho. O título é só uma etiqueta: o texto continua sendo o que o fluxo escreveu.
 */
public record AvisoDoResumo(String titulo, String texto) {
    public static AvisoDoResumo de(String bruto) {
        String texto = bruto == null ? "" : bruto.strip();
        if (texto.regionMatches(true, 0, "AVISO:", 0, 6)) {
            texto = texto.substring(6).strip();
        }
        String minusculo = texto.toLowerCase(java.util.Locale.ROOT);
        String titulo;
        if (minusculo.contains("já foi lançada")) {
            titulo = "NF já lançada";
        } else if (minusculo.contains("favorecido") && minusculo.contains("diferente")) {
            titulo = "Favorecido diferente do CNPJ";
        } else if (minusculo.contains("valor a liquidar") && minusculo.contains("zerado")) {
            titulo = "Valor a Liquidar zerado";
        } else {
            titulo = "Atenção";
        }
        return new AvisoDoResumo(titulo, texto);
    }
}
