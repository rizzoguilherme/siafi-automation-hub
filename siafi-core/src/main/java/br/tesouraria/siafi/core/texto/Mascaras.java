package br.tesouraria.siafi.core.texto;

/**
 * Completa o que o usuário digitou só com números: 15122026 vira 15/12/2026 e 307540 vira 3.075,40. O que não for só
 * números (já pontuado, vazio, texto qualquer) volta como veio, para quem lê validar como sempre.
 */
public final class Mascaras {
    private Mascaras() {}

    /**
     * Enquanto digita: só os números entram e as barras aparecem sozinhas (15, 15/12, 15/12/2026). A barra depois de
     * dd e de MM só vem quando o texto está crescendo, para o Backspace conseguir apagá-la.
     */
    public static String dataAoDigitar(String antes, String agora) {
        String d = agora == null ? "" : agora.replaceAll("\\D", "");
        if (d.length() > 8) {
            d = d.substring(0, 8);
        }
        boolean cresceu = agora != null && (antes == null || agora.length() > antes.length());
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i == 2 || i == 4) {
                r.append('/');
            }
            r.append(d.charAt(i));
        }
        if (cresceu && (d.length() == 2 || d.length() == 4)) {
            r.append('/');
        }
        return r.toString();
    }

    /** Enquanto digita um valor: só os números entram e vírgula e pontos aparecem sozinhos (os dois últimos são centavos). */
    public static String valorAoDigitar(String agora) {
        String d = agora == null ? "" : agora.replaceAll("\\D", "");
        return d.isEmpty() ? "" : valor(d);
    }

    /** 8 números (ddMMaaaa) ou 6 (ddMMaa, século 20xx) viram dd/MM/aaaa; dd/MM/aa também vira dd/MM/20aa. */
    public static String data(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.strip();
        if (t.matches("\\d{2}/\\d{2}/\\d{2}")) {
            return t.substring(0, 6) + "20" + t.substring(6);
        }
        if (!t.matches("\\d{6}|\\d{8}")) {
            return texto;
        }
        String ano = t.length() == 8 ? t.substring(4) : "20" + t.substring(4);
        return t.substring(0, 2) + "/" + t.substring(2, 4) + "/" + ano;
    }

    /** Só números (pontos de milhar opcionais): os dois últimos são os centavos. 5 vira 0,05; 307540 vira 3.075,40. */
    public static String valor(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.strip();
        if (!t.matches("\\d+|\\d{1,3}(\\.\\d{3})+")) {
            return texto;
        }
        String d = t.replace(".", "");
        if (d.isEmpty()) {
            return texto;
        }
        d = d.replaceFirst("^0+(?=\\d{3})", "");
        while (d.length() < 3) {
            d = "0" + d;
        }
        String inteiro = d.substring(0, d.length() - 2);
        StringBuilder agrupado = new StringBuilder();
        for (int i = 0; i < inteiro.length(); i++) {
            if (i > 0 && (inteiro.length() - i) % 3 == 0) {
                agrupado.append('.');
            }
            agrupado.append(inteiro.charAt(i));
        }
        return agrupado + "," + d.substring(d.length() - 2);
    }
}
