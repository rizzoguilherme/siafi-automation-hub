package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.DhService;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

import java.util.List;
import java.util.function.Consumer;

/** O que a janela pede ao SIAFI. Separado para o coordenador ser testado sem Chrome. */
public interface OperacoesDh {
    String titulo(Navegador navegador);

    Resumo conferir(Navegador navegador, EntradaDh entrada, ConfirmadorOrigem confirmador, Consumer<String> informar);

    List<ResultadoTela> preencher(Navegador navegador, Resumo resumo, Consumer<ResultadoTela> observador);

    /** Há um clique do Preencher sem resposta a tempo cuja tela pode ser esperada de novo (Tentar Novamente). */
    default boolean podeRetomar() {
        return false;
    }

    /** Tentar Novamente: só espera e lê a tela do clique sem resposta e segue o Preencher; nunca clica de novo. */
    default List<ResultadoTela> retomar() {
        throw new IllegalStateException("Não há clique sem resposta para retomar.");
    }

    /** O número da NP na mensagem do SIAFI depois do Registrar (só leitura); vazio se não há um só. */
    default java.util.Optional<String> npRegistrada(Navegador navegador, String origem) {
        return br.tesouraria.siafi.core.telas.NpRegistradaReader.ler(navegador, origem);
    }

    static OperacoesDh reais() {
        return reais(NpCatalogoRepository.semBanco());
    }

    /** {@code catalogo}: o catálogo de NPs do banco local que a busca da origem consulta (de outra thread). */
    static OperacoesDh reais(NpCatalogoRepository catalogo) {
        return new OperacoesDh() {
            /** O Preencher em andamento, para o Tentar Novamente continuar o mesmo (só na thread do executor). */
            private volatile DhService preenchendo;

            @Override
            public String titulo(Navegador navegador) {
                return navegador.titulo();
            }

            @Override
            public Resumo conferir(Navegador navegador, EntradaDh entrada, ConfirmadorOrigem confirmador,
                                   Consumer<String> informar) {
                return new DhService(navegador, catalogo).conferir(entrada, confirmador, informar);
            }

            @Override
            public List<ResultadoTela> preencher(Navegador navegador, Resumo resumo,
                                                 Consumer<ResultadoTela> observador) {
                DhService fluxo = new DhService(navegador);
                preenchendo = fluxo;
                return fluxo.preencher(resumo, observador);
            }

            @Override
            public boolean podeRetomar() {
                DhService fluxo = preenchendo;
                return fluxo != null && fluxo.podeRetomar();
            }

            @Override
            public List<ResultadoTela> retomar() {
                return preenchendo.retomar();
            }
        };
    }
}
