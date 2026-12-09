package br.tesouraria.siafi.impostos.ui;

import java.util.Objects;

/**
 * Um passo do cartão, como a tela o mostra: título curto, estado e uma frase de detalhe. {@code seu} diz que o passo
 * é do usuário (captcha, Concluir e enviar, escolher a NP, conferir e registrar).
 */
public record Passo(String id, String titulo, EstadoPasso estado, String detalhe, boolean seu) {
    public Passo {
        Objects.requireNonNull(id);
        Objects.requireNonNull(titulo);
        Objects.requireNonNull(estado);
        Objects.requireNonNull(detalhe);
    }

    public Passo com(EstadoPasso novo, String novoDetalhe) {
        return new Passo(id, titulo, novo, novoDetalhe, seu);
    }
}
