package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * A ação de um cartão, injetada no controlador. Roda na thread do ExecutorSiafi, com o {@link Navegador} da sessão
 * (aberto com as permissões dos Impostos). Sai normalmente = cartão concluído, a menos que a ação tenha chamado
 * {@code estado.aguardarUsuario(...)}; qualquer parada é {@link ParadaNoSiafiException}.
 */
@FunctionalInterface
public interface AcaoFase {
    void executar(EstadoImpostos estado, Entrada entrada, Navegador navegador) throws ParadaNoSiafiException;
}
