package br.tesouraria.siafi.impostos;

/** As duas unidades da Tesouraria que têm CNPJ, UG e período próprios nas automações de impostos. */
public enum Unidade {
    MATRIZ("Matriz"),
    SECUNDARIA("Secundária");

    private final String rotulo;

    Unidade(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
