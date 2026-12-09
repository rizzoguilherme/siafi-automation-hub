package br.tesouraria.siafi.app.terminal;

import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.LogErros;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoSiafi;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.LinhaDh;

/**
 * Verificação supervisionada da paginação do CONDH. Só lê: pesquisa as DHs de um credor, percorre todas as páginas
 * da lista, confere que cada uma trouxe linhas diferentes e que a leitura termina de volta na página 1. Não abre
 * detalhe de DH nem escreve nada.
 * ATENÇÃO: deixe EXATAMENTE UMA aba do SIAFI aberta e nenhuma DH em edição nela.
 * Uso: PaginacaoManual CNPJ    (escolha um CNPJ com lista longa de DHs)
 */
public final class PaginacaoManual {
    private PaginacaoManual() {}

    public static void main(String[] args) {
        System.out.println(Navegador.AVISO_ABA_UNICA);
        if (args.length != 1 || !args[0].matches("\\d{14}")) {
            System.out.println("Uso: PaginacaoManual <CNPJ com 14 dígitos, sem pontuação>");
            return;
        }
        try (SessaoSiafi sessao = SessaoSiafi.abrir(ChromeLauncher.PORTA_PADRAO, Duration.ofSeconds(15), DhPermissions.padrao())) {
            Navegador navegador = sessao.navegador();
            navegador.irPara("condh");
            if (!CondhReader.pesquisarPorCredor(navegador, args[0])) {
                System.out.println("PAROU: o CONDH não listou nenhuma DH para esse credor.");
                return;
            }
            CondhReader.Paginacao inicio = CondhReader.paginacao(navegador);
            System.out.println("Paginador antes da leitura: página " + inicio.atual() + " de " + inicio.total());
            if (inicio.total() < 2) {
                System.out.println("AVISO: a lista tem uma página só; este teste não exercita a paginação.");
            }

            List<List<LinhaDh>> paginas = CondhReader.lerTodasAsPaginas(navegador);

            Set<String> vistas = new HashSet<>();
            int repetidas = 0;
            int total = 0;
            for (int p = 0; p < paginas.size(); p++) {
                List<LinhaDh> linhas = paginas.get(p);
                System.out.println("Página " + (p + 1) + ": " + linhas.size() + " linha(s)");
                for (LinhaDh l : linhas) {
                    total++;
                    if (!vistas.add(Texto.normalizar(l.documentoHabil()))) {
                        repetidas++;
                        System.out.println("  REPETIDA: " + l.documentoHabil());
                    }
                }
                if (!linhas.isEmpty()) {
                    System.out.println("  primeira: " + linhas.get(0).documentoHabil() + " | última: "
                            + linhas.get(linhas.size() - 1).documentoHabil());
                }
            }
            CondhReader.Paginacao fim = CondhReader.paginacao(navegador);
            System.out.println("Total: " + total + " linha(s) em " + paginas.size() + " página(s); repetidas: "
                    + repetidas);
            System.out.println("Paginador no fim: página " + fim.atual() + " de " + fim.total()
                    + (fim.atual() == 1 ? " (voltou à página 1)" : " (ERRO: deveria estar na página 1)"));

            // A ordem das linhas é a mesma ao voltar a uma página? A busca de origem depende disso.
            if (paginas.size() > 1) {
                int ultima = paginas.size();
                CondhReader.irParaPagina(navegador, ultima);
                String primeiraDaUltima = navegador.texto("condh.lista.documento_habil", 0);
                String esperada = paginas.get(ultima - 1).get(0).documentoHabil();
                System.out.println("Reabrindo a página " + ultima + ": primeira linha " + primeiraDaUltima
                        + (Texto.normalizar(primeiraDaUltima).equals(Texto.normalizar(esperada))
                        ? " (igual à da leitura)" : " (DIFERENTE da leitura: " + esperada + ")"));
                CondhReader.irParaPagina(navegador, 1);
            }
            System.out.println(repetidas == 0 && fim.atual() == 1
                    ? "PAGINAÇÃO OK." : "PAGINAÇÃO COM PROBLEMA: confira os avisos acima.");
        } catch (ParadaNoSiafiException e) {
            System.out.println("PAROU: " + e.getMessage());
        } catch (RuntimeException e) {
            LogErros.padrao().registrar("PAGINACAO_ERRO_INESPERADO", e);
            System.out.println("PAROU: erro inesperado (" + e.getClass().getSimpleName() + "). Veja o log técnico.");
        }
    }
}
