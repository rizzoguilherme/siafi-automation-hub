package br.tesouraria.siafi.app.terminal;

import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.DhService;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoSiafi;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

/**
 * Terminal do preenchimento (plano B e forma de testar no real). Casca fina sobre o {@link DhService}: lê os argumentos,
 * confere, pergunta a origem no console e preenche até o Confirmar do Pré-Doc, parando antes de Verificar Consistência,
 * Salvar Rascunho e Registrar. Nunca digita senha, PIN ou dados bancários.
 * ATENÇÃO: deixe EXATAMENTE UMA aba do SIAFI aberta e nenhuma DH em edição nela. O SIAFI só funciona das 8h30 às 22h30.
 * Uso: PreenchimentoManual NE DH_ORIGEM CNPJ APELIDO SUBELEMENTO VENCIMENTO ATESTE NF [NF...]
 *   DH_ORIGEM: "-" para achar a NP Optante pelo CNPJ.
 *   VENCIMENTO: dd/MM/yyyy, ou "-" para sugerir (emissão da primeira NF + 7 dias, próximo dia útil).
 *   ATESTE: dd/MM/yyyy.  NF: numero:dd/MM/yyyy:valor (valor com ponto decimal, ex.: 5070:01/10/2026:3075.40).
 * Teste real: -Dbr.tesouraria.siafi.forcarTroca=true força Limpar Tela e a digitação da situação de novo (só no modo por CNPJ).
 */
public final class PreenchimentoManual {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String PARADA =
            "PAROU AQUI. Confira a tela e clique você mesmo em Verificar Consistência e Registrar.";

    private PreenchimentoManual() {}

    public static void main(String[] args) {
        System.out.println(Navegador.AVISO_ABA_UNICA);
        if (args.length < 8) {
            System.out.println("Uso: PreenchimentoManual <NE> <DH origem ou -> <CNPJ> <APELIDO> <SUBELEMENTO> "
                    + "<VENCIMENTO|-> <ATESTE> <NF numero:dd/MM/yyyy:valor>...");
            System.out.println("Exemplo: PreenchimentoManual 333 2026NP000555 11222333000181 ACME 17 - 07/10/2026 "
                    + "5070:01/10/2026:3075.40");
            System.out.println("DH origem \"-\": a ferramenta acha a NP Optante do CNPJ no CONDH e pede sua confirmação.");
            System.out.println("Antes: deixe exatamente UMA aba do SIAFI aberta e nenhuma DH em edição nela.");
            return;
        }
        EntradaDh entrada;
        try {
            entrada = lerArgumentos(args).exigirValida();
        } catch (IllegalArgumentException e) {
            System.out.println("PAROU: " + e.getMessage() + " Nada foi aberto no SIAFI.");
            return;
        }
        Scanner teclado = new Scanner(System.in);
        try (SessaoSiafi sessao = SessaoSiafi.abrir(ChromeLauncher.PORTA_PADRAO, Duration.ofSeconds(15), DhPermissions.padrao())) {
            DhService fluxo = new DhService(sessao.navegador());
            if (entrada.porCnpj() && Boolean.getBoolean("br.tesouraria.siafi.forcarTroca")) {
                System.out.println("[teste] Troca de situação forçada: Limpar Tela e tudo digitado de novo.");
                fluxo.comTrocaForcada();
            }
            Resumo resumo = fluxo.conferir(entrada, origem -> perguntar(teclado, origem), System.out::println);
            fluxo.preencher(resumo, PreenchimentoManual::imprimir);
            System.out.println();
            System.out.println(PARADA);
        } catch (CanceladoPeloUsuarioException e) {
            System.out.println(e.getMessage());
        } catch (ParadaNoSiafiException e) {
            // Só o código e a classe vão para o log; o texto fica na tela. Nunca repete.
            LogErros.padrao().registrar("PREENCHIMENTO_PAROU", e);
            System.out.println("PAROU: " + e.onde());
            if (e.respostaSiafi() != null && !e.respostaSiafi().isBlank()) {
                System.out.println("  O SIAFI respondeu: " + e.respostaSiafi());
            }
            System.out.println("Nada foi repetido. Confira a tela do SIAFI antes de qualquer outra ação.");
        } catch (RuntimeException e) {
            LogErros.padrao().registrar("PREENCHIMENTO_ERRO_INESPERADO", e);
            System.out.println("PAROU: erro inesperado (" + e.getClass().getSimpleName() + "). Veja o log técnico.");
        }
    }

    private static ConfirmadorOrigem.Decisao perguntar(Scanner teclado, BuscaOrigemService.Origem origem) {
        origem.avisos().forEach(aviso -> System.out.println("  *** AVISO *** " + aviso));
        if (origem.outroCredor()) {
            System.out.println("  *** ATENÇÃO *** Esta NP é de OUTRO credor: o favorecido e os dados bancários"
                    + " virão dele. A ferramenta vai parar no Pré-Doc para você corrigi-los.");
        }
        System.out.print("Origem encontrada: " + origem.numeroDh()
                + ". Usar esta origem? (s = usar, n = tentar a próxima NP, c = cancelar): ");
        String resposta = teclado.hasNextLine() ? teclado.nextLine().strip() : "c";
        if (resposta.equalsIgnoreCase("s")) {
            return ConfirmadorOrigem.Decisao.USAR;
        }
        return resposta.equalsIgnoreCase("n") ? ConfirmadorOrigem.Decisao.PROXIMA : ConfirmadorOrigem.Decisao.CANCELAR;
    }

    /** Lê os argumentos do terminal. Lança IllegalArgumentException com a mensagem para o usuário. */
    static EntradaDh lerArgumentos(String[] args) {
        try {
            List<NotaFiscal> nfs = new ArrayList<>();
            for (int i = 7; i < args.length; i++) {
                nfs.add(lerNf(args[i]));
            }
            LocalDate ateste = LocalDate.parse(args[6], DATA);
            LocalDate vencimento = "-".equals(args[5]) ? null : LocalDate.parse(args[5], DATA);
            return new EntradaDh(args[0], args[1], args[2], args[3], args[4], vencimento, ateste, nfs);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new IllegalArgumentException("argumento inválido (datas dd/MM/yyyy; NF no formato "
                    + "numero:dd/MM/yyyy:valor, valor com ponto decimal).");
        }
    }

    private static NotaFiscal lerNf(String texto) {
        String[] partes = texto.split(":");
        if (partes.length != 3) {
            throw new IllegalArgumentException("NF fora do formato");
        }
        return new NotaFiscal(partes[0], LocalDate.parse(partes[1], DATA), new BigDecimal(partes[2]));
    }

    private static void imprimir(ResultadoTela resultado) {
        System.out.println(resultado.paraTexto());
    }
}
