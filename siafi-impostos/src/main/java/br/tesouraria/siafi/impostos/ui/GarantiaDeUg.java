package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.telas.GarantirUg;

/**
 * A troca de UG do SIAFI como os cartões a usam (injetada, para os testes não precisarem de navegador). A real
 * confere a UG do cabeçalho e, só com a confirmação do usuário, troca ({@link GarantirUg}).
 */
@FunctionalInterface
public interface GarantiaDeUg {
    GarantirUg.Resultado garantir(Navegador navegador, String ug, GarantirUg.ConfirmacaoDeUg confirmacao);

    static GarantiaDeUg real() {
        return (navegador, ug, confirmacao) -> new GarantirUg(navegador).garantir(ug, confirmacao);
    }

    /** Para as ações construídas sem a troca (testes antigos): nunca deve ser chamada, pois a unidade não tem UG. */
    GarantiaDeUg NUNCA = (navegador, ug, confirmacao) -> {
        throw new IllegalStateException("a troca de UG não foi ligada nesta ação");
    };
}
