package br.tesouraria.siafi.dh;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NotaFiscal(String numero, LocalDate emissao, BigDecimal valor) {
    public NotaFiscal {
        if (numero == null || !numero.matches("\\d+")) {
            throw new IllegalArgumentException("O número da NF deve ter só dígitos.");
        }
        if (emissao == null) {
            throw new IllegalArgumentException("Falta a data de emissão da NF " + numero + ".");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("O valor da NF " + numero + " deve ser maior que zero.");
        }
    }
}
