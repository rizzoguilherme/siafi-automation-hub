package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.regras.SelecaoOrigem.Candidata;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.telas.LinhaDh;

class SelecaoOrigemTest {
    private static LinhaDh np(String documento) {
        return new LinhaDh("999001", documento, "11222333000181", "NF-1.X", "Realizado", "10,00", "0,00", "0,00");
    }

    @Test
    void ordenaPorAnoESequenciaDecrescentesEIgnoraQuemNaoENp() {
        List<LinhaDh> lista = List.of(np("2026NP000263"), np("2025NP000900"), np("2026NP000465"),
                np("2026NS000999"), np("2026NP000010"));
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(lista);
        assertEquals(List.of("2026NP000465", "2026NP000263", "2026NP000010", "2025NP000900"),
                ordem.stream().map(c -> c.dh().documentoHabil()).toList());
        assertEquals(2, ordem.get(0).linha());
    }

    @Test
    void candidatasDaPaginaGuardamONumeroDaPaginaEALinhaNaPagina() {
        List<Candidata> ordem = SelecaoOrigem.candidatasDaPagina(3,
                List.of(np("2026NP000374"), np("2026NS000001"), np("2026NP000595")));
        assertEquals(List.of("2026NP000595", "2026NP000374"),
                ordem.stream().map(c -> c.dh().documentoHabil()).toList());
        assertEquals(3, ordem.get(0).pagina());
        assertEquals(2, ordem.get(0).linha());
        assertEquals(0, ordem.get(1).linha());
    }

    @Test
    void anoMaisNovoVenceMesmoComSequenciaMenor() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(List.of(np("2025NP000900"), np("2026NP000010")));
        assertEquals("2026NP000010", ordem.get(0).dh().documentoHabil());
    }

    @Test
    void escolheAPrimeiraAceitaEAvisaAsRecusadasComOMotivo() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(
                List.of(np("2026NP000300"), np("2026NP000200"), np("2026NP000100")));
        var escolha = SelecaoOrigem.escolher(ordem, c -> c.sequencia() == 100
                ? new Avaliacao(true, List.of())
                : new Avaliacao(false, List.of("Nao e Optante.")));
        assertTrue(escolha.isPresent());
        assertEquals("2026NP000100", escolha.get().candidata().dh().documentoHabil());
        assertEquals(2, escolha.get().avisos().size());
        assertTrue(escolha.get().avisos().get(0).contains("2026NP000300"));
        assertTrue(escolha.get().avisos().get(0).contains("Nao e Optante."));
    }

    @Test
    void todasRecusadasOuListaSemNpDevolveVazio() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(List.of(np("2026NP000300")));
        assertEquals(Optional.empty(), SelecaoOrigem.escolher(ordem, c -> new Avaliacao(false, List.of("x"))));
        assertEquals(List.of(), SelecaoOrigem.candidatasEmOrdem(List.of(np("2026NS000001"))));
        assertEquals(Optional.empty(), SelecaoOrigem.escolher(List.of(), c -> new Avaliacao(true, List.of())));
    }

    @Test
    void usuarioQueRecusaAAceitaPassaParaAProximaEAvisa() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(
                List.of(np("2026NP000300"), np("2026NP000200"), np("2026NP000100")));
        var escolha = SelecaoOrigem.escolher(ordem, c -> new Avaliacao(true, List.of()),
                e -> e.candidata().sequencia() != 300);
        assertEquals("2026NP000200", escolha.orElseThrow().candidata().dh().documentoHabil());
        assertEquals(1, escolha.get().avisos().size());
        assertTrue(escolha.get().avisos().get(0).contains("2026NP000300"));
        assertEquals(Optional.empty(), SelecaoOrigem.escolher(ordem, c -> new Avaliacao(true, List.of()), e -> false));
    }

    @Test
    void juntaAsPaginasEGuardaPaginaELinhaDeCadaCandidata() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdemPaginadas(List.of(
                List.of(np("2026NP000100"), np("2026NS000001")),
                List.of(np("2026NP000400"), np("2026NP000200"))));
        assertEquals(List.of("2026NP000400", "2026NP000200", "2026NP000100"),
                ordem.stream().map(c -> c.dh().documentoHabil()).toList());
        assertEquals(2, ordem.get(0).pagina());
        assertEquals(0, ordem.get(0).linha());
        assertEquals(1, ordem.get(2).pagina());
    }
}
