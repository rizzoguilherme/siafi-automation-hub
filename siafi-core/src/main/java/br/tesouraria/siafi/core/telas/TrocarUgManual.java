package br.tesouraria.siafi.core.telas;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;

/**
 * Teste real supervisionado da troca de UG (Fase C): com o Chrome da ferramenta aberto e logado, roda só
 * {@link GarantirUg} uma vez, perguntando no console. Uso: o código de 6 números da UG desejada como argumento.
 * Não faz mais nada no SIAFI; não repete a troca. Roteiro: docs/TESTES-PENDENTES.md, seção "Fase C".
 */
public final class TrocarUgManual {
    private TrocarUgManual() {}

    /** Só a troca de UG (menu, lista e Confirmar Alteração); nenhuma outra escrita. */
    static Permissions permissoes() {
        return new Permissions(Set.of(), Set.of(), Set.of(), Set.of(), Map.of(), Set.of(), Set.of()).comTrocaDeUg();
    }

    /** Roda a garantia e devolve o texto para o console; a pergunta é lida de {@code entrada} (s = sim, resto = não). */
    static String rodar(Navegador navegador, String ug, BufferedReader entrada, java.io.PrintStream saida) {
        try {
            GarantirUg.Resultado r = new GarantirUg(navegador).garantir(ug, (atual, desejada) -> {
                saida.print("Trocar a UG do SIAFI de " + atual + " para " + desejada + "? (s/N) ");
                saida.flush();
                try {
                    String resposta = entrada.readLine();
                    return resposta != null && resposta.strip().equalsIgnoreCase("s");
                } catch (IOException e) {
                    return false;
                }
            });
            return r == GarantirUg.Resultado.JA_ESTAVA ? "O SIAFI já estava na UG pedida; nada foi feito."
                    : "UG trocada e conferida no cabeçalho do SIAFI.";
        } catch (ParadaNoSiafiException e) {
            return "Parou: " + e.getMessage() + (e.respostaSiafi() == null ? "" : " | O SIAFI respondeu: " + e.respostaSiafi());
        }
    }

    public static void main(String[] args) {
        if (args.length != 1 || !args[0].strip().matches("\\d{6}")) {
            System.out.println("Uso: informe a UG desejada (6 números).");
            return;
        }
        try (ExecutorSiafi.Sessao sessao = ExecutorSiafi.sessaoReal(ChromeLauncher.PORTA_PADRAO,
                Duration.ofSeconds(30), permissoes())) {
            BufferedReader entrada = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            System.out.println(rodar(sessao.navegador(), args[0].strip(), entrada, System.out));
        } catch (RuntimeException e) {
            System.out.println("Não consegui conectar ao Chrome da ferramenta (" + e.getClass().getSimpleName() + ").");
        }
    }
}
