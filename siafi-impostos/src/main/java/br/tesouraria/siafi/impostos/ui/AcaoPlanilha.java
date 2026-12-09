package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.core.calendario.FeriadosAusentesException;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.impostos.conferencia.Andamento;
import br.tesouraria.siafi.impostos.darf.DarfService;
import br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida;
import br.tesouraria.siafi.impostos.conferencia.ConferenciaImpostosService;
import br.tesouraria.siafi.impostos.conferencia.ConferenciaImpostosService.Resumo;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Ação do cartão 1 (Planilha): confere a planilha contra o GERCOMP (só leitura), guarda o "- conferido.xlsx" no
 * estado e mostra o resumo no cartão. Com NP divergente a planilha é gravada, mas o cartão fica aguardando a revisão.
 */
public final class AcaoPlanilha implements AcaoFase {
    /** A conferência em si (a real é {@link ConferenciaImpostosService#executar}); separada para os testes. */
    @FunctionalInterface
    public interface Conferidor {
        Resumo conferir(Navegador navegador, Path planilha, int diaVencimento, Andamento andamento, boolean retomar);
    }

    private final Conferidor conferidor;
    private final GarantiaDeUg garantiaDeUg;
    private final DarfService.Dialogo dialogo;

    /** Sem a troca de UG (as unidades dos testes antigos não têm UG): ver o outro construtor. */
    public AcaoPlanilha(Conferidor conferidor) {
        this(conferidor, GarantiaDeUg.NUNCA, null);
    }

    /** {@code garantiaDeUg} e {@code dialogo}: o passo "Conferir a UG do SIAFI" (Fase C), que pergunta ao usuário. */
    public AcaoPlanilha(Conferidor conferidor, GarantiaDeUg garantiaDeUg, DarfService.Dialogo dialogo) {
        this.conferidor = Objects.requireNonNull(conferidor);
        this.garantiaDeUg = Objects.requireNonNull(garantiaDeUg);
        this.dialogo = dialogo;
    }

    public static AcaoPlanilha real(DialogoImpostos dialogos) {
        return new AcaoPlanilha(ConferenciaImpostosService::executar, GarantiaDeUg.real(), dialogos);
    }

    @Override
    public void executar(EstadoImpostos estado, Entrada entrada, Navegador navegador) {
        if (entrada.arquivo() == null) {
            throw new ParadaNoSiafiException("Cartão 1: escolha a planilha antes de começar. Nada foi aberto no SIAFI.", null);
        }
        UgDaUnidade.garantir(estado, Fase.PLANILHA, navegador, garantiaDeUg, dialogo);
        Resumo resumo;
        try {
            Andamento doEstado = estado.andamentoDaPlanilha(System::currentTimeMillis);
            Andamento andamento = new Andamento() {
                @Override public boolean interrompido() { return doEstado.interrompido(); }
                @Override public void etapa(String texto) { doEstado.etapa(texto); } // só o painel mostra a etapa
                @Override public void aviso(String texto) { doEstado.aviso(texto); } // fica fixo no painel
                @Override public void tempoNp(int np, long duracaoMs, java.util.Map<String, Long> msPorEtapa) {
                    doEstado.tempoNp(np, duracaoMs, msPorEtapa);
                }
                @Override public void passo(String id, String detalhe) { doEstado.passo(id, detalhe); }
                @Override public void total(int nps) { doEstado.total(nps); }
                @Override public void npLida(NpLida lida) { doEstado.npLida(lida); }
            };
            resumo = conferidor.conferir(navegador, entrada.arquivo(), entrada.diaVencimento(), andamento,
                    entrada.retomar());
        } catch (PlanilhaException | FeriadosAusentesException | IllegalArgumentException e) {
            throw new ParadaNoSiafiException("Planilha: " + e.getMessage(), null);
        }
        estado.planilhaConferida(resumo.saida());
        estado.reiniciarBeneficiarios(); // a planilha mudou: os beneficiários do Reinf são outros
        String tempos = estado.resumoDeTempos();
        estado.resumo(Fase.PLANILHA, ConferenciaImpostosService.formatarResumo(resumo) + (tempos.isEmpty() ? "" : "\n" + tempos));
        if (!resumo.vermelhos().isEmpty()) {
            estado.aguardarUsuario(Fase.PLANILHA, "há NP que diverge da planilha (vermelho). Corrija a planilha ou o "
                    + "SIAFI e refaça a conferência; as NPs que divergem não entraram na aba Reinf.");
        }
    }
}
