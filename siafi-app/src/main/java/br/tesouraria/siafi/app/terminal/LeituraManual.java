package br.tesouraria.siafi.app.terminal;

import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.core.conexao.ChromeLauncher;
import br.tesouraria.siafi.core.conexao.LogErros;

import java.time.Duration;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoSiafi;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.ItemEmpenho;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;
import br.tesouraria.siafi.dh.regras.OrigemRule;
import br.tesouraria.siafi.dh.regras.SubelementoRule;

/**
 * Verificação supervisionada da etapa 2, pela linha de comando. Só lê.
 * Antes: abrir o Chrome pela janela da ferramenta e fazer login (qualquer tela do SIAFI serve: a ferramenta
 * navega sozinha pelo campo de comando). Depois, a ferramenta vai ao CONNE, pesquisa a NE, lê o detalhe,
 * vai ao CONDH, pesquisa as DHs da NE, abre uma, lê a aba Principal Com Orçamento e avalia se serve de origem
 * (estado, deduções, observação e subelemento).
 * ATENÇÃO: deixe EXATAMENTE UMA aba do SIAFI aberta e nenhuma DH em edição nela. A ferramenta navega pela primeira
 * aba que não é interna do Chrome; abrir outra aba do SIAFI reinicia um incdh em andamento.
 * Uso: LeituraManual NE [linha]. Com mais de uma DH na lista, informe a linha (começa em 0).
 */
public final class LeituraManual {
    private LeituraManual() {}

    public static void main(String[] args) {
        System.out.println(Navegador.AVISO_ABA_UNICA);
        if (args.length < 1) {
            System.out.println("Uso: LeituraManual <NE> [linha]    (exemplo: LeituraManual 333)");
            System.out.println("Antes: deixe exatamente UMA aba do SIAFI aberta e nenhuma DH em edição nela.");
            return;
        }
        Optional<NumeroNE> ne = NumeroNE.interpretar(args[0], Year.now().getValue());
        if (ne.isEmpty()) {
            System.out.println("PAROU: \"" + args[0] + "\" não parece um número de NE (use 333, NE333 ou 2026NE000333).");
            return;
        }
        Integer linhaEscolhida = null;
        if (args.length > 1) {
            try {
                linhaEscolhida = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.out.println("PAROU: a linha precisa ser um número (começa em 0).");
                return;
            }
        }

        try (SessaoSiafi sessao = SessaoSiafi.abrir(ChromeLauncher.PORTA_PADRAO, Duration.ofSeconds(15), DhPermissions.padrao())) {
            Navegador navegador = sessao.navegador();

            ConneReader.pesquisarEAbrir(navegador, ne.get());
            ConneReader.DadosNE dados = ConneReader.ler(navegador, ne.get());
            System.out.println("CONNE " + dados.ne());
            System.out.println("  Descrição: " + dados.descricao());
            System.out.println("  " + dados.subelemento());
            System.out.println("  Total do subelemento: " + dados.totalSubelemento());
            System.out.println("  Valor a liquidar:     " + dados.valorALiquidar());

            navegador.irPara("condh");
            CondhReader.pesquisarPorNE(navegador, ne.get());
            List<LinhaDh> lista = CondhReader.lerLista(navegador);
            System.out.println("CONDH: " + lista.size() + " DH(s) encontrada(s)");
            for (int i = 0; i < lista.size(); i++) {
                LinhaDh l = lista.get(i);
                System.out.println("  [" + i + "] " + l.documentoHabil() + " | credor " + l.credor() + " | origem "
                        + l.documentoOrigem() + " | " + l.estado() + " | líquido " + l.valorLiquido()
                        + " | deduções " + l.deducoes());
            }
            if (lista.isEmpty()) {
                System.out.println("PAROU: nenhuma DH encontrada para a " + ne.get().formatado() + ".");
                return;
            }
            if (linhaEscolhida == null && lista.size() != 1) {
                System.out.println("PAROU: há " + lista.size() + " DHs. Rode de novo informando a linha: "
                        + "LeituraManual " + args[0] + " <linha>");
                return;
            }
            int linha = linhaEscolhida == null ? 0 : linhaEscolhida;
            if (linha < 0 || linha >= lista.size()) {
                System.out.println("PAROU: a linha " + linha + " não existe na lista.");
                return;
            }

            CondhReader.abrirDetalhe(navegador, linha);
            DetalheDh detalhe = CondhReader.lerDetalhe(navegador);
            System.out.println("Detalhe da DH " + detalhe.numero() + ": aba Dedução = "
                    + (detalhe.temAbaDeducao() ? "SIM" : "não"));
            System.out.println("  Observação: " + detalhe.observacao());

            PrincipalOrcamento principal = CondhReader.lerPrincipalComOrcamento(navegador);
            System.out.println("Principal Com Orçamento: situação " + principal.situacao()
                    + " | tem contrato: " + principal.temContrato());
            for (ItemEmpenho item : principal.itens()) {
                System.out.println("  empenho " + item.empenho() + " | subelemento " + item.subelemento()
                        + " | liquidado " + item.liquidado());
            }

            String subelementoDaNe = SubelementoRule.codigoDoTitulo(dados.subelemento()).orElse("");
            List<String> motivos = new ArrayList<>(OrigemRule.avaliar(lista.get(linha), detalhe).motivos());
            motivos.addAll(SubelementoRule.conferir(ne.get(), subelementoDaNe, principal).motivos());
            if (motivos.isEmpty()) {
                System.out.println("ORIGEM ACEITA: a DH " + detalhe.numero() + " serve de origem.");
            } else {
                System.out.println("ORIGEM RECUSADA:");
                motivos.forEach(m -> System.out.println("  - " + m));
            }
        } catch (ParadaNoSiafiException e) {
            System.out.println("PAROU: " + e.getMessage());
        } catch (RuntimeException e) {
            LogErros.padrao().registrar("LEITURA_ERRO_INESPERADO", e);
            System.out.println("PAROU: erro inesperado (" + e.getClass().getSimpleName() + "). Veja o log técnico.");
        }
    }
}
