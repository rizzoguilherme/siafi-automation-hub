package br.tesouraria.siafi.dh.preenchimento;

import java.util.List;

/** O que a ferramenta fez e conferiu numa tela do incdh. */
public record ResultadoTela(String tela, List<Conferencia> itens) {
    public ResultadoTela {
        itens = List.copyOf(itens);
    }

    public List<Conferencia> avisos() {
        return itens.stream().filter(c -> c.nivel() == Conferencia.Nivel.AVISO).toList();
    }

    /**
     * O que o usuário vê para conferir (terminal e janela): uma linha por conferência, com os valores lidos. Só para
     * mostrar na tela; nunca vai para log nem para mensagem de erro (pode ter CNPJ e dados bancários).
     */
    public String paraTexto() {
        StringBuilder s = new StringBuilder("== " + tela + " ==");
        for (Conferencia c : itens) {
            s.append('\n').append(switch (c.nivel()) {
                case OK -> "  [ok]    " + c.campo() + ": " + c.lido();
                case INFO -> "  [info]  " + c.campo() + ": " + c.lido();
                case AVISO -> "  *** AVISO *** " + c.campo() + ": esperado " + c.esperado() + ", " + c.lido();
            });
        }
        if (!avisos().isEmpty()) {
            s.append("\n  >>> ").append(avisos().size()).append(" aviso(s) nesta tela: confira antes de registrar.");
        }
        return s.toString();
    }

    /** Forma segura: nomes dos campos e níveis, nunca os valores lidos (podem ser dados bancários ou CNPJ). */
    @Override
    public String toString() {
        return "ResultadoTela[" + tela + ", " + itens + "]";
    }
}
