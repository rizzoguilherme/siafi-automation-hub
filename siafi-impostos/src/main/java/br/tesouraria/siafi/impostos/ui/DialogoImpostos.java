package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.impostos.darf.DarfService;

/**
 * Tudo o que os fluxos pedem ao usuário no meio da execução (avisar, esperar o "Continuar", confirmar). Chamado na thread do
 * executor; a tela implementa e abre os diálogos na thread dela. Sem toolkit aqui.
 */
public interface DialogoImpostos extends DarfService.Dialogo {
}
