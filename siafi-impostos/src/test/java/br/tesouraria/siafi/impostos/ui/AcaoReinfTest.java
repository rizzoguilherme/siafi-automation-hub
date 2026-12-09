package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.impostos.DadosUnidade;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;
import br.tesouraria.siafi.impostos.reinf.ReinfService;

class AcaoReinfTest {
    private static final Path PLANILHA = Path.of("/tmp/x - conferido.xlsx");
    private final EstadoImpostos estado = new EstadoImpostos();
    private final List<Object[]> chamadas = new ArrayList<>();
    private final ReinfService.Dialogo dialogo = new ReinfService.Dialogo() {
        @Override public void avisar(String texto) { }
        @Override public void esperarUsuario(String texto) { }
    };

    @BeforeEach
    void cartao1Concluido() {
        estado.iniciar(Fase.PLANILHA);
        estado.planilhaConferida(PLANILHA);
        estado.concluir(Fase.PLANILHA);
        estado.iniciar(Fase.REINF);
    }

    private AcaoReinf acao() {
        return new AcaoReinf((planilha, periodo, cnpj, comecarNo, reutilizarAba, est, dlg) ->
                chamadas.add(new Object[] {planilha, periodo, cnpj, comecarNo, reutilizarAba}), dialogo);
    }

    @Test
    void usaOCnpjEOPeriodoDaUnidade() {
        estado.dados(new DadosUnidade("12345678000195", "160001", "09/2026"));
        acao().executar(estado, Entrada.vazia(), null);
        assertEquals(List.of(PLANILHA, "09/2026", "12345678000195", 1, false), List.of(chamadas.get(0)));
    }

    @Test
    void continuarDeOndeParouPassaAoFluxoQueReaproveitaAAbaDoEfd() {
        estado.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        estado.iniciarBeneficiario(3); // o 3 parou no preenchimento
        acao().executar(estado, Entrada.vazia().reaproveitandoAbaDoReinf(), null);
        assertEquals(List.of(PLANILHA, "09/2026", "12345678000195", 3, true), List.of(chamadas.get(0)));
    }

    @Test
    void semCnpjParaEmMensagemClaraSemAbrirNada() {
        estado.dados(new DadosUnidade("", "", "09/2026"));
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> acao().executar(estado, Entrada.vazia(), null));
        assertEquals("Reinf: defina o CNPJ e o período da unidade no topo da tela e clique em Aplicar. "
                + "Nada foi aberto na Receita.", p.getMessage());
        assertTrue(chamadas.isEmpty());
    }

    @Test
    void semPeriodoParaEmMensagemClara() {
        estado.dados(new DadosUnidade("12345678000195", "", ""));
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> acao().executar(estado, Entrada.vazia(), null));
        assertTrue(p.getMessage().contains("CNPJ e o período da unidade"), p.getMessage());
        assertTrue(chamadas.isEmpty());
    }

    @Test
    void naSegundaVezNaoPerguntaDeNovoEContinuaDoProximoBeneficiario() {
        estado.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        estado.iniciarBeneficiario(1);
        estado.concluirBeneficiario(1);
        acao().executar(estado, Entrada.vazia(), null);
        assertEquals(2, chamadas.get(0)[3]);
    }

    @Test
    void comecarNoInformadoVenceOProgressoGuardado() {
        estado.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        estado.iniciarBeneficiario(4);
        acao().executar(estado, new Entrada(null, OptionalInt.of(2), 0, false), null);
        assertEquals(2, chamadas.get(0)[3]);
    }

    @Test
    void semPlanilhaConferidaParaSemAbrirNada() {
        EstadoImpostos vazio = new EstadoImpostos();
        vazio.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> acao().executar(vazio, Entrada.vazia(), null));
        assertTrue(p.getMessage().contains("cartão 1"), p.getMessage());
        assertTrue(chamadas.isEmpty());
    }

    @Test
    void erroDaPlanilhaNoFluxoViraParada() {
        estado.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        AcaoReinf acao = new AcaoReinf((p, per, c, n, r, e, d) -> {
            throw new PlanilhaException("A planilha não tem a aba Reinf");
        }, dialogo);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> acao.executar(estado, Entrada.vazia(), null));
        assertTrue(p.getMessage().contains("aba Reinf"), p.getMessage());
    }

    @Test
    void controladorLigaOCartao2AAcaoReinf() {
        // a ação é plugada no mapa por fase, como a AcaoPlanilha
        estado.dados(new DadosUnidade("12345678000195", "", "09/2026"));
        AcaoFase acao = acao();
        acao.executar(estado, Entrada.vazia(), null);
        assertEquals(1, chamadas.size());
    }
}
