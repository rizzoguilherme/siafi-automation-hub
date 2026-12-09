package br.tesouraria.siafi.dh.fluxo;

import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.texto.NumeroNE;

import java.util.List;

/**
 * A NE lida no CONNE tem mais de um subelemento e o pedido não trouxe a divisão do valor. Nada foi aberto no incdh: o
 * usuário divide o valor entre os subelementos e confere de novo.
 */
public final class DivisaoNecessariaException extends RuntimeException {
    private final transient NumeroNE ne;
    private final transient List<ConneReader.SubelementoLido> subelementos;

    public DivisaoNecessariaException(NumeroNE ne, List<ConneReader.SubelementoLido> subelementos) {
        super("A " + ne.formatado() + " tem " + subelementos.size() + " subelementos. Divida o valor entre eles na tela e"
                + " confira de novo. Nada foi aberto no incdh.");
        this.ne = ne;
        this.subelementos = List.copyOf(subelementos);
    }

    public NumeroNE ne() {
        return ne;
    }

    /** Os subelementos lidos, com o Valor a Liquidar de cada um (o usuário parte daí para dividir). */
    public List<ConneReader.SubelementoLido> subelementos() {
        return subelementos;
    }
}
