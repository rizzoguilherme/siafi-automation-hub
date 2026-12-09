package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.impostos.DadosUnidade;
import java.nio.file.Path;
import java.util.Objects;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.conexao.SessaoReceita;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;
import br.tesouraria.siafi.impostos.reinf.ReinfService;
import br.tesouraria.siafi.impostos.reinf.ReinfService.Dialogo;

/**
 * Ação do cartão 2 (EFD-Reinf): preenche o R-4020 de cada beneficiário da planilha conferida; o envio de cada um é do
 * usuário. Usa a sessão da Receita (própria, no mesmo Chrome), não o {@link Navegador} do SIAFI. Período e CNPJ do batalhão
 * vêm da unidade escolhida no topo da tela (nada é perguntado). Sem "começar no", continua do primeiro beneficiário ainda não enviado.
 * "Continuar de onde parou" ({@link Entrada#reutilizarAbaDoReinf}) segue na aba do EFD-Reinf já aberta.
 */
public final class AcaoReinf implements AcaoFase {
    /** O fluxo em si (o real é {@link ReinfService#executar}); separado para os testes. */
    @FunctionalInterface
    public interface Fluxo {
        void executar(Path planilhaConferida, String periodo, String cnpjBatalhao, int comecarNo,
                      boolean reutilizarAbaDoReinf, EstadoImpostos estado, Dialogo dialogo);
    }

    private final Fluxo fluxo;
    private final Dialogo dialogo;

    public AcaoReinf(Fluxo fluxo, Dialogo dialogo) {
        this.fluxo = Objects.requireNonNull(fluxo);
        this.dialogo = Objects.requireNonNull(dialogo);
    }

    public static AcaoReinf real(int porta, DialogoImpostos dialogos) {
        Fluxo real = (planilha, periodo, cnpj, comecarNo, reutilizarAba, estado, dialogo) -> {
            // Continuar de onde parou: só se liga à aba do EFD-Reinf já aberta (não leva aba nenhuma à Receita)
            try (SessaoReceita sessao = reutilizarAba ? SessaoReceita.abrirNaAbaDoReinf(porta) : SessaoReceita.abrir(porta)) {
                ReinfService.executar(ReinfService.real(sessao, Seletores.padrao()), planilha, periodo, cnpj, comecarNo,
                        reutilizarAba, estado, dialogo);
            }
        };
        return new AcaoReinf(real, dialogos);
    }

    @Override
    public void executar(EstadoImpostos estado, Entrada entrada, Navegador navegador) {
        DadosUnidade dados = estado.dados();
        if (!dados.prontoParaReinf()) {
            throw new ParadaNoSiafiException("Reinf: defina o CNPJ e o período da unidade no topo da tela e clique em Aplicar. "
                    + "Nada foi aberto na Receita.", null);
        }
        Path planilha = estado.planilhaConferida().orElseThrow(() -> new ParadaNoSiafiException(
                "Cartão 2: conclua o cartão 1 (Planilha) antes de começar. Nada foi aberto na Receita.", null));
        try {
            int comecarNo = entrada.comecarNoBeneficiario().orElseGet(() -> estado.proximoBeneficiario().orElse(1));
            fluxo.executar(planilha, ReinfService.validarPeriodo(dados.periodo()), dados.cnpj(), comecarNo,
                    entrada.reutilizarAbaDoReinf(), estado, dialogo);
        } catch (PlanilhaException | IllegalArgumentException e) {
            throw new ParadaNoSiafiException("Reinf: " + e.getMessage(), null);
        }
    }
}
