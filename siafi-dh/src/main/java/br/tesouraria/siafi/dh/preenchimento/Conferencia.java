package br.tesouraria.siafi.dh.preenchimento;

/** Uma conferência mostrada ao usuário: o que se esperava, o que a tela mostrou e se isso exige atenção. */
public record Conferencia(String campo, String esperado, String lido, Nivel nivel) {
    /** INFO = só exibido, sem comparação; AVISO = não bloqueia, mas o usuário precisa ver. */
    public enum Nivel { OK, AVISO, INFO }

    /** Só o campo e o nível: esperado e lido podem ser banco, agência, conta ou CNPJ e não devem vazar em log ou mensagem. */
    @Override
    public String toString() {
        return "Conferencia[" + campo + ", " + nivel + "]";
    }
}
