package br.tesouraria.siafi.dh;

import br.tesouraria.siafi.core.texto.NumeroNE;

import java.math.BigDecimal;

/**
 * Uma linha do Principal Com Orçamento: a NE, o subelemento e o valor que o usuário atribuiu a ela. Uma DH de uma NE e
 * um subelemento só tem uma linha (o valor é a soma das NFs); com vários subelementos ou NEs, cada combinação é uma
 * linha e a soma delas é a soma das NFs.
 */
public record LinhaPco(NumeroNE ne, String subelemento, BigDecimal valor) {
    public LinhaPco {
        if (ne == null) {
            throw new IllegalArgumentException("Informe a NE de cada linha da divisão.");
        }
        subelemento = subelemento == null ? "" : subelemento.strip();
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("O valor de cada linha da divisão deve ser maior que zero.");
        }
        if (valor.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("O valor de uma linha da divisão tem mais de duas casas decimais.");
        }
    }

    /** O subelemento sem zeros à esquerda ("07" e "7" são o mesmo). */
    public String subelementoSemZeros() {
        return subelemento.replaceFirst("^0+(?=\\d)", "");
    }
}
