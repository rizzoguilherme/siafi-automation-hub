package br.tesouraria.siafi.dh.deducao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Composição fechada da dedução do Não Optante (material): percentual total e os tributos que o compõem.
 * Valor por tributo = base x alíquota, HALF_UP a 2 casas. A soma tem que bater com o Valor da Receita
 * que o SIAFI calcula; essa conferência é feita na tela, não aqui.
 */
public final class TributosDeducao {

    public record Tributo(String nome, BigDecimal aliquota, BigDecimal valor) {
    }

    private record Componente(String nome, BigDecimal aliquota) {
    }

    private static final BigDecimal CEM = new BigDecimal("100");

    /** Percentual canônico (com vírgula) -> tributos que o compõem, na ordem do SIAFI. */
    private static final Map<String, List<Componente>> COMPOSICAO = Map.of(
            "2,2", List.of(c("IR", "1.2"), c("CSLL", "1")),
            "1,24", List.of(c("IR", "0.24"), c("CSLL", "1")),
            "5,85", List.of(c("IR", "1.2"), c("CSLL", "1"), c("COFINS", "3"), c("PIS/PASEP", "0.65")),
            "7,05", List.of(c("IR", "2.4"), c("CSLL", "1"), c("COFINS", "3"), c("PIS/PASEP", "0.65")),
            "9,45", List.of(c("IR", "4.8"), c("CSLL", "1"), c("COFINS", "3"), c("PIS/PASEP", "0.65")));

    private static final List<String> PERCENTUAIS = List.of("2,2", "1,24", "5,85", "7,05", "9,45");

    private final List<Tributo> tributos;
    private final BigDecimal valorDaReceita;

    private TributosDeducao(List<Tributo> tributos, BigDecimal valorDaReceita) {
        this.tributos = List.copyOf(tributos);
        this.valorDaReceita = valorDaReceita;
    }

    /** Calcula os tributos do percentual canônico (ex.: "2,2") sobre a base informada. */
    public static TributosDeducao de(String percentualCanonico, BigDecimal base) {
        List<Componente> composicao = COMPOSICAO.get(percentualCanonico);
        if (composicao == null) {
            throw new IllegalArgumentException("Percentual de dedução não suportado: " + percentualCanonico + ".");
        }
        if (base == null) {
            throw new IllegalArgumentException("Falta a base de cálculo da dedução.");
        }
        List<Tributo> tributos = new ArrayList<>();
        for (Componente c : composicao) {
            BigDecimal valor = base.multiply(c.aliquota()).divide(CEM, 2, RoundingMode.HALF_UP);
            tributos.add(new Tributo(c.nome(), c.aliquota(), valor));
        }
        BigDecimal percentualTotal = new BigDecimal(percentualCanonico.replace(',', '.'));
        BigDecimal valorDaReceita = base.multiply(percentualTotal).divide(CEM, 2, RoundingMode.HALF_UP);
        return new TributosDeducao(tributos, valorDaReceita);
    }

    /** Os cinco percentuais aceitos, na forma canônica (com vírgula). */
    public static List<String> percentuaisAceitos() {
        return PERCENTUAIS;
    }

    /** O percentual canônico do que foi digitado (ex.: "2.2" vira "2,2"); vazio se não é um dos cinco aceitos. */
    public static java.util.Optional<String> canonico(String digitado) {
        try {
            return java.util.Optional.of(normalizarPercentual(digitado));
        } catch (IllegalArgumentException e) {
            return java.util.Optional.empty();
        }
    }

    /** O que o usuário lê ao escolher, por exemplo: {@code 2,2%  (IR 1,2 + CSLL 1)}. */
    public static String descricao(String percentualCanonico) {
        List<Componente> composicao = COMPOSICAO.get(percentualCanonico);
        if (composicao == null) {
            return percentualCanonico;
        }
        StringBuilder t = new StringBuilder(percentualCanonico).append("%  (");
        for (int i = 0; i < composicao.size(); i++) {
            Componente c = composicao.get(i);
            t.append(i > 0 ? " + " : "").append(c.nome()).append(' ')
                    .append(c.aliquota().stripTrailingZeros().toPlainString().replace('.', ','));
        }
        return t.append(')').toString();
    }

    /**
     * Converte o que o usuário digitou (ex.: "2.2", "2,20", "2,2%") para o percentual canônico da lista fechada.
     * Lança IllegalArgumentException se não for um dos cinco aceitos.
     */
    static String normalizarPercentual(String digitado) {
        if (digitado == null) {
            throw invalido();
        }
        String s = digitado.trim().replace("%", "").trim().replace(',', '.');
        if (!s.matches("\\d+(\\.\\d+)?")) {
            throw invalido();
        }
        BigDecimal informado = new BigDecimal(s);
        for (String canonico : PERCENTUAIS) {
            if (new BigDecimal(canonico.replace(',', '.')).compareTo(informado) == 0) {
                return canonico;
            }
        }
        throw invalido();
    }

    private static IllegalArgumentException invalido() {
        return new IllegalArgumentException(
                "Percentual inválido. Use um destes: " + String.join(" / ", PERCENTUAIS) + ".");
    }

    private static Componente c(String nome, String aliquota) {
        return new Componente(nome, new BigDecimal(aliquota));
    }

    public List<Tributo> tributos() {
        return tributos;
    }

    /** Soma dos tributos: o Valor da Receita esperado. */
    public BigDecimal valorDaReceita() {
        return valorDaReceita;
    }
}
