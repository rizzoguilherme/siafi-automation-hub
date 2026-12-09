package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResultadoTelaTest {
    @Test
    void paraTextoMostraCadaConferenciaNoFormatoDoTerminal() {
        ResultadoTela tela = new ResultadoTela("Pré-Doc", List.of(
                new Conferencia("Valor do Pré-Doc", "1,00", "1,00", Conferencia.Nivel.OK),
                new Conferencia("Banco (favorecido)", "", "033", Conferencia.Nivel.INFO),
                new Conferencia("Data de Pagamento", "18/09/2026", "08/10/2026", Conferencia.Nivel.AVISO)));

        assertEquals("== Pré-Doc ==\n"
                + "  [ok]    Valor do Pré-Doc: 1,00\n"
                + "  [info]  Banco (favorecido): 033\n"
                + "  *** AVISO *** Data de Pagamento: esperado 18/09/2026, 08/10/2026\n"
                + "  >>> 1 aviso(s) nesta tela: confira antes de registrar.", tela.paraTexto());
    }

    @Test
    void semAvisosNaoTemALinhaDeResumo() {
        ResultadoTela tela = new ResultadoTela("Copiar de",
                List.of(new Conferencia("Tipo de Documento", "NP", "NP", Conferencia.Nivel.OK)));
        assertEquals("== Copiar de ==\n  [ok]    Tipo de Documento: NP", tela.paraTexto());
    }
}
