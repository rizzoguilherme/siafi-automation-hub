package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfirmadorOrigemTest {
    private static final BuscaOrigemService.Origem ORIGEM = new BuscaOrigemService.Origem("2026NP000555", List.of(), false);

    @Test
    void usarAceitaAOrigem() {
        assertTrue(BuscaOrigemService.aceitar(o -> ConfirmadorOrigem.Decisao.USAR, ORIGEM));
    }

    @Test
    void proximaRecusaAOrigemMasContinuaABusca() {
        assertFalse(BuscaOrigemService.aceitar(o -> ConfirmadorOrigem.Decisao.PROXIMA, ORIGEM));
    }

    @Test
    void cancelarInterrompeABuscaComCanceladoPeloUsuario() {
        assertThrows(CanceladoPeloUsuarioException.class,
                () -> BuscaOrigemService.aceitar(o -> ConfirmadorOrigem.Decisao.CANCELAR, ORIGEM));
    }

    @Test
    void sempreUsarAceita() {
        assertTrue(BuscaOrigemService.aceitar(ConfirmadorOrigem.SEMPRE_USAR, ORIGEM));
    }
}
