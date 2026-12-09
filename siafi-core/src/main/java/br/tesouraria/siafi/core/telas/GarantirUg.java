package br.tesouraria.siafi.core.telas;

import java.time.Duration;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Garante que o SIAFI está na UG desejada: lê a UG atual e, só se for outra, abre a troca de UG, pergunta ao usuário
 * (nunca troca sozinha), troca uma única vez e confere o cabeçalho. Qualquer falha para, sem tentar de novo. UG em
 * branco = não faz nada. As mensagens de parada não trazem o número de nenhuma UG (vão para o log técnico).
 */
public final class GarantirUg {
    public enum Resultado { JA_ESTAVA, TROCADA }

    /** Quem pergunta ao usuário; {@code false} (ou qualquer falha da janela) cancela a troca. */
    @FunctionalInterface
    public interface ConfirmacaoDeUg {
        boolean confirmar(String ugAtual, String ugDesejada);
    }

    static final Duration ESPERA_DA_TROCA = Duration.ofSeconds(30);
    private static final Duration INTERVALO = Duration.ofMillis(500);
    private static final Pattern UG = Pattern.compile("\\d{6}");
    private static final String TELA = "Trocar UG";

    private final TrocarUgPage tela;
    private final Duration esperaDaTroca;

    public GarantirUg(Navegador navegador) {
        this(navegador, ESPERA_DA_TROCA);
    }

    GarantirUg(Navegador navegador, Duration esperaDaTroca) {
        this.tela = new TrocarUgPage(navegador);
        this.esperaDaTroca = esperaDaTroca;
    }

    public Resultado garantir(String ugDesejada, ConfirmacaoDeUg confirmacao) {
        if (ugDesejada == null || ugDesejada.isBlank()) return Resultado.JA_ESTAVA;
        String desejada = ugDesejada.strip();
        if (!UG.matcher(desejada).matches()) {
            throw parou("conferir a UG da unidade", "A UG da unidade deve ter 6 números; nada foi trocado");
        }
        String atual = tela.lerUgAtual();
        if (atual.isEmpty()) {
            throw parou("ler a UG atual", "Não consegui ler a UG atual do SIAFI; nada foi trocado");
        }
        if (atual.equals(desejada)) return Resultado.JA_ESTAVA;

        tela.abrir();
        if (!tela.ugsDisponiveis().contains(desejada)) {
            throw parou("escolher a UG", "A UG da unidade não está entre as que o seu acesso permite; nada foi trocado");
        }
        if (!confirmacao.confirmar(atual, desejada)) {
            throw parou("confirmar a troca", "Troca de UG cancelada por você; nada foi trocado");
        }
        tela.trocarPara(desejada);
        conferirTroca(desejada);
        return Resultado.TROCADA;
    }

    /** Espera o cabeçalho mostrar a UG desejada, sem clicar em nada; falha da página no meio (recarga) é tolerada. */
    private void conferirTroca(String desejada) {
        long fim = System.nanoTime() + esperaDaTroca.toNanos();
        String respostaDoSiafi = null;
        do {
            try {
                if (desejada.equals(tela.lerUgAtual())) return;
            } catch (ParadaNoSiafiException e) {
                respostaDoSiafi = e.respostaSiafi() != null ? e.respostaSiafi() : respostaDoSiafi;
            }
            try {
                Thread.sleep(INTERVALO.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        } while (System.nanoTime() < fim);
        if (respostaDoSiafi == null) {
            try {
                respostaDoSiafi = tela.lerRespostaDoSiafi(); // a mensagem ou o aviso do SIAFI, se houver
            } catch (ParadaNoSiafiException e) {
                respostaDoSiafi = e.respostaSiafi();
            }
        }
        throw new ParadaNoSiafiException(TELA + ", conferir a troca: O SIAFI não confirmou a troca de UG; confira a UG no "
                + "cabeçalho do SIAFI antes de continuar (nada foi repetido)", respostaDoSiafi);
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException(TELA + ", " + passo + ": " + mensagem, null);
    }
}
