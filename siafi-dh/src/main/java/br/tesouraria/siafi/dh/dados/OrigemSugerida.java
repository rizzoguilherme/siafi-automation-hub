package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.regras.TipoDespesa;

/**
 * Uma NP já feita do mesmo CNPJ que o botão "Usar" oferece. {@code tipo} é nulo quando não se sabe (DH antiga).
 * {@code confirmadaNoSiafi}: a NP está no catálogo de NPs realizadas, isto é, o SIAFI já a mostrou como Realizada.
 * {@code codigoDarf} e {@code naturezaRendimento}: os da aba Dedução da NP Não Optante no catálogo (vazios se não se sabe);
 * o "Usar" os põe no Pedido como sugestão, sem mostrá-los na linha.
 */
public record OrigemSugerida(String np, TipoDespesa tipo, Fonte fonte, boolean mesmaNe, boolean confirmadaNoSiafi,
                             String codigoDarf, String naturezaRendimento) {
    public OrigemSugerida {
        codigoDarf = codigoDarf == null ? "" : codigoDarf;
        naturezaRendimento = naturezaRendimento == null ? "" : naturezaRendimento;
    }

    /** Sem o Código DARF e a Natureza (Optante, ou o catálogo ainda não os leu). */
    public OrigemSugerida(String np, TipoDespesa tipo, Fonte fonte, boolean mesmaNe, boolean confirmadaNoSiafi) {
        this(np, tipo, fonte, mesmaNe, confirmadaNoSiafi, "", "");
    }

    public enum Fonte {
        /** Preenchida por esta ferramenta e registrada pelo usuário (ele informou a NP). */
        FEITA_PELA_FERRAMENTA("feita pela ferramenta"),
        /** Lida do CONDH pela varredura e guardada no banco local. */
        VARRIDA_DO_SIAFI("varrida do SIAFI");

        private final String texto;

        Fonte(String texto) {
            this.texto = texto;
        }

        public String texto() {
            return texto;
        }
    }

    /** A linha que o usuário lê ao escolher, por exemplo: {@code 2026NP000555 | Consumo | feita pela ferramenta | ...}. */
    public String descricao() {
        StringBuilder t = new StringBuilder(np).append("  |  ").append(tipo == null ? "tipo não registrado" : tipo.rotulo())
                .append("  |  ").append(fonte.texto());
        if (mesmaNe) {
            t.append("  |  mesma nota de empenho");
        }
        t.append(confirmadaNoSiafi ? "  |  Realizada no SIAFI" : "  |  ainda não vista como Realizada");
        return t.toString();
    }
}
