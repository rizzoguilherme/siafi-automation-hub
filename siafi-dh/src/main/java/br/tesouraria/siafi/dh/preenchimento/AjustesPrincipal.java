package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.core.texto.Texto;

import java.util.ArrayList;
import java.util.List;

/** Decide, sem tocar no navegador, o que o Principal Com Orçamento lido tem de diferente do esperado. */
final class AjustesPrincipal {
    enum Ajuste { SITUACAO, EMPENHO, SUBELEMENTO, LIQUIDADO, CONTA_A, CONTA_B }

    record Esperado(TipoDespesa tipo, String empenho, String subelemento) {}

    record Lido(String situacao, String empenho, String subelemento, String liquidado, String contaA,
                String contaB) {}

    static final String SEM_NADA_ESCRITO = "a origem não tinha nada escrito neste campo";

    private AjustesPrincipal() {}

    static List<Ajuste> divergencias(Lido lido, Esperado esperado) {
        List<Ajuste> divergentes = new ArrayList<>();
        if (!Texto.normalizar(lido.situacao()).equals(esperado.tipo().situacao())) {
            divergentes.add(Ajuste.SITUACAO);
        }
        if (!Texto.normalizar(lido.empenho()).equals(Texto.normalizar(esperado.empenho()))) {
            divergentes.add(Ajuste.EMPENHO);
        }
        if (!semZeros(lido.subelemento()).equals(semZeros(esperado.subelemento()))) {
            divergentes.add(Ajuste.SUBELEMENTO);
        }
        if (!"SIM".equals(Texto.normalizar(lido.liquidado()))) {
            divergentes.add(Ajuste.LIQUIDADO);
        }
        if (!lido.contaA().strip().equals(esperado.tipo().contaA())) {
            divergentes.add(Ajuste.CONTA_A);
        }
        if (!lido.contaB().strip().equals(TipoDespesa.CONTA_A_PAGAR)) {
            divergentes.add(Ajuste.CONTA_B);
        }
        return List.copyOf(divergentes);
    }

    static String nome(Ajuste ajuste, TipoDespesa tipo) {
        return switch (ajuste) {
            case SITUACAO -> "Situação";
            case EMPENHO -> "NE (empenho)";
            case SUBELEMENTO -> "Subelemento";
            case LIQUIDADO -> "Liquidado?";
            case CONTA_A -> tipo.rotuloContaA();
            case CONTA_B -> "Contas a Pagar";
        };
    }

    static String esperadoDe(Ajuste ajuste, Esperado esperado) {
        return switch (ajuste) {
            case SITUACAO -> esperado.tipo().situacao();
            case EMPENHO -> esperado.empenho();
            case SUBELEMENTO -> esperado.subelemento();
            case LIQUIDADO -> "SIM";
            case CONTA_A -> esperado.tipo().contaA();
            case CONTA_B -> TipoDespesa.CONTA_A_PAGAR;
        };
    }

    static String lidoDe(Ajuste ajuste, Lido lido) {
        return switch (ajuste) {
            case SITUACAO -> lido.situacao();
            case EMPENHO -> lido.empenho();
            case SUBELEMENTO -> lido.subelemento();
            case LIQUIDADO -> lido.liquidado();
            case CONTA_A -> lido.contaA();
            case CONTA_B -> lido.contaB();
        };
    }

    /**
     * O que a origem tinha num campo, para o aviso de correção. {@code origem} é a leitura feita antes de qualquer
     * escrita; {@code atual} é a leitura de agora. Os dois só diferem depois da troca da situação: o Limpar Tela apaga
     * o item, e o que se lê depois (campo vazio, conta só com a máscara) não é o que a origem tinha.
     */
    static String origemTinha(Ajuste ajuste, Lido origem, Lido atual) {
        String antes = lidoDe(ajuste, origem).strip();
        String agora = lidoDe(ajuste, atual).strip();
        if (antes.isEmpty()) {
            return SEM_NADA_ESCRITO;
        }
        if (antes.equals(agora)) {
            return "a origem tinha " + antes;
        }
        return "a origem tinha " + antes + "; a troca de situação deixou o campo "
                + (agora.isEmpty() ? "vazio" : "como " + agora);
    }

    /** "a origem tinha X" ou, se o campo não tinha nada escrito, o aviso de que estava vazio. */
    static String tinha(String valor) {
        String limpo = valor == null ? "" : valor.strip();
        return limpo.isEmpty() ? SEM_NADA_ESCRITO : "a origem tinha " + limpo;
    }

    private static String semZeros(String texto) {
        return texto == null ? "" : texto.strip().replaceFirst("^0+(?=\\d)", "");
    }
}
