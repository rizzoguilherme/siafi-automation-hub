package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.application.Platform;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * Pergunta ao usuário o que fazer com a origem encontrada, no painel de aviso da janela. É chamado na thread do
 * SIAFI: pede o painel à thread da interface e espera a resposta aqui, sem fechar a sessão. Se a janela fechar (ou o
 * JavaFX não estiver de pé), a resposta é a que não faz nada: cancelar, não autorizar, não continuar.
 */
public final class ConfirmadorOrigemFx implements ConfirmadorOrigem {
    private final AvisoPanel painel;
    private final Consumer<Runnable> naTela;

    public ConfirmadorOrigemFx(AvisoPanel painel) {
        this(painel, Platform::runLater);
    }

    ConfirmadorOrigemFx(AvisoPanel painel, Consumer<Runnable> naTela) {
        this.painel = painel;
        this.naTela = naTela;
    }

    @Override
    public Decisao decidir(BuscaOrigemService.Origem origem) {
        StringBuilder s = new StringBuilder("Origem encontrada: " + origem.numeroDh());
        if (!origem.detalhe().isEmpty()) {
            s.append("\n").append(origem.detalhe());
        }
        origem.avisos().forEach(a -> s.append("\n").append(a));
        if (origem.outroCredor()) {
            s.append("\n\nATENÇÃO: esta NP é de OUTRO credor. O favorecido e os dados bancários virão dele; "
                    + "a ferramenta vai parar no Pré-Doc para você corrigi-los.");
        }
        int escolha = perguntar("Origem do Copiar de", s.toString(),
                List.of("Usar", "Tentar a próxima nota de pagamento", "Cancelar"), 2);
        return switch (escolha) {
            case 0 -> Decisao.USAR;
            case 1 -> Decisao.PROXIMA;
            default -> Decisao.CANCELAR;
        };
    }

    @Override
    public boolean autorizarOutroCredor(String motivo) {
        return perguntar("Origem de outro credor",
                motivo + "\n\nPosso procurar uma NP Optante de outro credor para usar como origem? O favorecido e os "
                        + "dados bancários virão dele e a ferramenta vai parar no Pré-Doc para você corrigi-los.\n"
                        + "Se não autorizar, nada será preenchido.",
                List.of("Sim", "Não"), 1) == 0;
    }

    @Override
    public boolean confirmarAviso(String aviso) {
        return perguntar("Atenção", aviso + "\n\nDeseja continuar mesmo assim?", List.of("Continuar", "Cancelar"), 1) == 0;
    }

    /** O histórico do CNPJ contradiz a caixa Não Optante: seguir só com a confirmação; fechar a janela ou Esc = corrigir. */
    @Override
    public boolean confirmarClassificacao(String alerta) {
        return perguntar("Conferir Optante e Não Optante", alerta,
                List.of("Corrigir a caixa", "Confirmo, seguir assim"), 0) == 1;
    }

    /** A UG do SIAFI é outra que a "UG da nota": troca só se o usuário disser; fechar a janela ou Esc = não trocar. */
    @Override
    public boolean confirmarTrocaDeUg(String ugAtual, String ugDesejada) {
        return perguntar("Trocar a UG do SIAFI",
                "O SIAFI está na UG " + ugAtual + " e a UG da nota é " + ugDesejada + ".\n\nTrocar a UG do SIAFI de "
                        + ugAtual + " para " + ugDesejada + " agora? Sem trocar, a Conferir para e nada é lido.",
                List.of("Trocar a UG", "Não trocar"), 1) == 0;
    }

    private int perguntar(String titulo, String corpo, List<String> botoes, int padrao) {
        CompletableFuture<Integer> resposta = new CompletableFuture<>();
        try {
            naTela.accept(() -> painel.perguntar(titulo, corpo, botoes, padrao, resposta::complete));
        } catch (IllegalStateException semToolkit) {
            return padrao;
        }
        try {
            return resposta.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return padrao;
        } catch (ExecutionException e) {
            return padrao;
        }
    }
}
