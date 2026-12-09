package br.tesouraria.siafi.impostos;

import java.util.regex.Pattern;

/**
 * CNPJ, UG e período (MM/AAAA) de uma unidade, sempre normalizados (só números no CNPJ e na UG). Campo vazio é
 * permitido: a unidade pode estar parcialmente preenchida.
 */
public record DadosUnidade(String cnpj, String ug, String periodo) {

    public static final DadosUnidade VAZIO = new DadosUnidade("", "", "");

    private static final Pattern PERIODO = Pattern.compile("(0[1-9]|1[0-2])/\\d{4}");

    /** Aceita máscara, normaliza para só números; campo preenchido e inválido lança {@link IllegalArgumentException}. */
    public static DadosUnidade validar(String cnpj, String ug, String periodo) {
        String c = soNumeros(cnpj);
        String u = soNumeros(ug);
        String p = periodo == null ? "" : periodo.strip();
        if (!c.isEmpty() && c.length() != 14) throw new IllegalArgumentException("O CNPJ deve ter 14 números.");
        if (!u.isEmpty() && u.length() != 6) throw new IllegalArgumentException("A UG deve ter 6 números.");
        if (!p.isEmpty() && !PERIODO.matcher(p).matches())
            throw new IllegalArgumentException("O período deve estar no formato MM/AAAA, como 09/2026.");
        return new DadosUnidade(c, u, p);
    }

    /** CNPJ e período preenchidos: o suficiente para a consulta do EFD-Reinf. */
    public boolean prontoParaReinf() {
        return !cnpj.isEmpty() && !periodo.isEmpty();
    }

    /** Mesmo CNPJ e mesmo período (a UG não entra). */
    public boolean mesmoProcessoQue(DadosUnidade outro) {
        return outro != null && cnpj.equals(outro.cnpj) && periodo.equals(outro.periodo);
    }

    private static String soNumeros(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }
}
