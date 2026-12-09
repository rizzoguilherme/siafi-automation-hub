package br.tesouraria.siafi.impostos.ui;

import java.nio.file.Path;
import java.util.OptionalInt;

/**
 * O que o usuário informou para uma ação de cartão: arquivo escolhido, no Reinf onde recomeçar e, na planilha,
 * o dia de vencimento (20 a 25; 0 = não informado) e se a conferência retoma de onde parou. No Reinf,
 * {@code reutilizarAbaDoReinf}: "Continuar de onde parou" segue na aba do EFD-Reinf que já está aberta (sem passar pela
 * Receita de novo).
 */
public record Entrada(Path arquivo, OptionalInt comecarNoBeneficiario, int diaVencimento,
                      boolean retomar, boolean reutilizarAbaDoReinf) {
    public Entrada(Path arquivo, OptionalInt comecarNoBeneficiario, int diaVencimento, boolean retomar) {
        this(arquivo, comecarNoBeneficiario, diaVencimento, retomar, false);
    }

    /** A mesma entrada, retomando na aba do EFD-Reinf já aberta. */
    public Entrada reaproveitandoAbaDoReinf() {
        return new Entrada(arquivo, comecarNoBeneficiario, diaVencimento, true, true);
    }

    public static Entrada vazia() { return new Entrada(null, OptionalInt.empty(), 0, false); }

    public static Entrada comArquivo(Path arquivo) { return new Entrada(arquivo, OptionalInt.empty(), 0, false); }

    public static Entrada comPlanilha(Path arquivo, int diaVencimento) {
        return new Entrada(arquivo, OptionalInt.empty(), diaVencimento, false);
    }

    /** Continua a conferência da planilha a partir do arquivo de progresso (as NPs já lidas são reaproveitadas). */
    public static Entrada retomando(Path arquivo, int diaVencimento) {
        return new Entrada(arquivo, OptionalInt.empty(), diaVencimento, true);
    }
}
