package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.telas.GarantirUg;
import br.tesouraria.siafi.impostos.darf.DarfService;

/**
 * O passo "Conferir a UG do SIAFI" dos cartões 1 e 4: garante a UG da unidade (se ela tem UG) perguntando ao usuário
 * na caixa "Agora é com você" do cartão antes de trocar. Sem UG definida, só marca o passo e segue (o usuário confere à
 * mão, como o aviso do topo da tela diz). Uma parada da troca sobe como {@code ParadaNoSiafiException} e vira o erro do passo.
 */
final class UgDaUnidade {
    static final String ID_DO_PASSO = "ug";

    private UgDaUnidade() { }

    static void garantir(EstadoImpostos estado, Fase fase, Navegador navegador, GarantiaDeUg g,
                         DarfService.Dialogo dialogo) {
        String ug = estado.dados().ug();
        if (ug.isBlank()) {
            estado.passo(fase, ID_DO_PASSO, EstadoPasso.OK, "sem UG definida; confira a UG do SIAFI à mão");
            return;
        }
        estado.avancarPara(fase, ID_DO_PASSO, "");
        String unidade = estado.unidade().rotulo();
        GarantirUg.Resultado r = g.garantir(navegador, ug, (atual, desejada) -> {
            String pergunta = "Trocar a UG do SIAFI de " + atual + " para " + desejada + " (unidade " + unidade + ")?";
            estado.passo(fase, ID_DO_PASSO, EstadoPasso.ESPERANDO_VOCE, pergunta);
            boolean sim = dialogo.confirmar(pergunta);
            if (sim) estado.passo(fase, ID_DO_PASSO, EstadoPasso.EM_CURSO, "trocando a UG…");
            return sim;
        });
        estado.passo(fase, ID_DO_PASSO, EstadoPasso.OK,
                r == GarantirUg.Resultado.TROCADA ? "UG trocada e conferida" : "o SIAFI já estava na UG da unidade");
    }
}
