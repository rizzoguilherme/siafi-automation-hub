package br.tesouraria.siafi.dh.catalogo;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.DeducaoDarf;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.ItemEmpenho;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;
import br.tesouraria.siafi.core.texto.Texto;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Varredura do catálogo de NPs: lista no CONDH as NPs realizadas do ano corrente (de qualquer credor), abre cada uma
 * que o catálogo ainda não tem (detalhe e aba Principal Com Orçamento, só leitura) e a guarda, Optante ou não. Volta a
 * cada NP pelo Retornar e confere a linha antes de abrir a próxima. Não repete nada sozinha: se o SIAFI responder com
 * erro, para; o que já foi lido fica no catálogo e a próxima varredura segue de onde parou.
 */
public final class CatalogoNpService {
    private static final Pattern NP = Pattern.compile("^(\\d{4})NP(\\d+)$");

    /** O que a varredura fez. {@code interrompida}: o usuário pediu para parar entre uma NP e outra. */
    public record Resultado(int paginas, int nps, int lidas, int jaConhecidas, boolean interrompida) {}

    /** A NP aberta, como a regra de origem e o catálogo a usam. */
    public record Lida(DetalheDh detalhe, NpCatalogada np) {}

    /**
     * Onde a varredura está, atualizado a cada passo. Se o SIAFI ou a rede cair, a varredura para com a exceção, e quem
     * chamou lê aqui a página em que parou e quantas NPs já ficaram guardadas, para mostrar e continuar dali.
     */
    public static final class Progresso {
        private volatile int pagina;
        private volatile int paginas;
        private volatile int guardadas;
        private volatile String ultimaGuardada = "";

        /** A página da lista em que a varredura está (ou parou); 0 antes de pesquisar. */
        public int pagina() {
            return pagina;
        }

        /** Quantas páginas a lista do CONDH tem; 0 antes de pesquisar. */
        public int paginas() {
            return paginas;
        }

        /** NPs gravadas no catálogo nesta varredura. */
        public int guardadas() {
            return guardadas;
        }

        /** A última NP gravada nesta varredura, ou vazio. */
        public String ultimaGuardada() {
            return ultimaGuardada;
        }

        /** Põe o progresso num ponto (para quem troca a varredura nos testes da tela). */
        public void marcar(int pagina, int paginas, int guardadas, String ultimaGuardada) {
            this.pagina = pagina;
            this.paginas = paginas;
            this.guardadas = guardadas;
            this.ultimaGuardada = ultimaGuardada == null ? "" : ultimaGuardada;
        }
    }

    private CatalogoNpService() {}

    /**
     * @param relerTodas abre de novo também as NPs que o catálogo já tem (para atualizar uma DH alterada no SIAFI)
     * @param andamento cada passo, em texto, para a tela mostrar
     * @param interromper consultado antes de abrir cada NP
     */
    public static Resultado varrer(Navegador navegador, String ug, NpCatalogoRepository catalogo, boolean relerTodas,
                                   Consumer<String> andamento, BooleanSupplier interromper, Clock relogio) {
        return varrer(navegador, ug, catalogo, relerTodas, 1, new Progresso(), andamento, interromper, relogio);
    }

    /**
     * Como {@link #varrer(Navegador, String, NpCatalogoRepository, boolean, Consumer, BooleanSupplier, Clock)}, mas
     * começando na {@code paginaInicial} da lista (para continuar de onde uma varredura parou) e contando no
     * {@code progresso}. Cada NP é gravada logo depois de lida, então uma queda no meio não perde as anteriores.
     */
    public static Resultado varrer(Navegador navegador, String ug, NpCatalogoRepository catalogo, boolean relerTodas,
                                   int paginaInicial, Progresso progresso, Consumer<String> andamento,
                                   BooleanSupplier interromper, Clock relogio) {
        navegador.conferirAbaUnica();
        andamento.accept("Pesquisando no CONDH as NPs realizadas do ano...");
        navegador.irPara("condh");
        if (!CondhReader.pesquisarNps(navegador)) {
            andamento.accept("O CONDH não listou nenhuma NP realizada neste ano.");
            return new Resultado(0, 0, 0, 0, false);
        }
        int total = CondhReader.paginacao(navegador).total();
        progresso.paginas = total;
        int inicio = Math.max(1, Math.min(paginaInicial, total));
        if (inicio > 1) {
            andamento.accept("Continuando da página " + inicio + " de " + total + ".");
        }
        int nps = 0;
        int lidas = 0;
        int conhecidas = 0;
        for (int pagina = inicio; pagina <= total; pagina++) {
            progresso.pagina = pagina;
            CondhReader.voltarParaALista(navegador);
            CondhReader.irParaPagina(navegador, pagina);
            List<LinhaDh> linhas = CondhReader.lerLista(navegador);
            andamento.accept("Página " + pagina + " de " + total + ": " + linhas.size() + " linha(s).");
            for (int i = 0; i < linhas.size(); i++) {
                LinhaDh linha = linhas.get(i);
                String numero = Texto.normalizar(linha.documentoHabil());
                if (!NP.matcher(numero).matches()) {
                    continue;
                }
                nps++;
                Optional<NpCatalogada> conhecida = relerTodas ? Optional.empty() : catalogo.np(ug, numero);
                if (conhecida.isPresent() && !conhecida.get().faltaLerDeducao()) {
                    conhecidas++;
                    continue;
                }
                if (interromper.getAsBoolean()) {
                    andamento.accept("Interrompida por você. " + lidas + " NP(s) lida(s) nesta vez; o resto fica para a"
                            + " próxima varredura.");
                    return new Resultado(total, nps, lidas, conhecidas, true);
                }
                CondhReader.abrirDetalheConferindo(navegador, pagina, i, linha.documentoHabil());
                if (conhecida.isPresent()) {
                    // Já no catálogo, só falta o Código DARF e a Natureza: lê só a aba Dedução (nada do resto é relido).
                    NpCatalogada completa = completarDeducao(navegador, linha, conhecida.get());
                    catalogo.salvar(completa);
                    lidas++;
                    progresso.guardadas++;
                    progresso.ultimaGuardada = numero;
                    andamento.accept("Página " + pagina + " de " + total + ". " + numero
                            + ": li só a aba Dedução (Código DARF e Natureza de Rendimento).");
                    continue;
                }
                Lida lida = lerAberta(navegador, ug, linha, relogio);
                catalogo.salvar(lida.np());
                lidas++;
                progresso.guardadas++;
                progresso.ultimaGuardada = numero;
                andamento.accept("Página " + pagina + " de " + total + ". " + progresso.guardadas
                        + " NP(s) guardada(s) até agora; a última, " + numero + ", "
                        + lida.np().classificacao().rotulo() + ", " + lida.np().itens()
                        + (lida.np().itens() == 1 ? " item" : " itens") + ".");
            }
        }
        CondhReader.voltarParaALista(navegador);
        andamento.accept("Catálogo atualizado: " + lidas + " NP(s) lida(s), " + conhecidas + " já conhecida(s), de "
                + nps + " NP(s) do ano.");
        return new Resultado(total, nps, lidas, conhecidas, false);
    }

    /**
     * Lê o detalhe aberto da NP da {@code linha} e a aba Principal Com Orçamento (só leitura). Para se o detalhe aberto
     * não é a NP da linha.
     */
    public static Lida lerAberta(Navegador navegador, String ug, LinhaDh linha, Clock relogio) {
        String numero = Texto.normalizar(linha.documentoHabil());
        DetalheDh detalhe = conferirDetalhe(navegador, linha);
        NpCatalogada np;
        if (!CondhReader.temPrincipalComOrcamento(navegador)) {
            // NP sem a aba: guardada com 0 itens, para a regra de origem recusá-la com o motivo (e o catálogo lembrar).
            np = new NpCatalogada(ug, numero, linha.credor().replaceAll("\\D", ""),
                    linha.estado().strip(), linha.valorLiquido().strip(), linha.deducoes().strip(),
                    linha.encargos().strip(), ClassificacaoNp.daObservacao(detalhe.observacao()),
                    detalhe.temAbaDeducao(), detalhe.observacao() == null ? "" : detalhe.observacao(), "", 0, "", "",
                    LocalDateTime.now(relogio));
        } else {
            PrincipalOrcamento principal = CondhReader.lerPrincipalComOrcamento(navegador);
            ItemEmpenho primeiro = principal.itens().get(0);
            np = new NpCatalogada(ug, numero, linha.credor().replaceAll("\\D", ""), linha.estado().strip(),
                    linha.valorLiquido().strip(), linha.deducoes().strip(), linha.encargos().strip(),
                    ClassificacaoNp.daObservacao(detalhe.observacao()), detalhe.temAbaDeducao(),
                    detalhe.observacao() == null ? "" : detalhe.observacao(), principal.situacao().strip(),
                    principal.itens().size(), primeiro.empenho().strip(), primeiro.subelemento().strip(),
                    LocalDateTime.now(relogio));
        }
        // Só a Não Optante: o Código DARF e a Natureza da aba Dedução (só leitura), para o botão "Usar" sugerir no Pedido.
        return new Lida(detalhe, np.faltaLerDeducao() ? lerDeducaoDaAberta(navegador, np) : np);
    }

    /** O detalhe aberto tem que ser o da NP da linha; senão para sem guardar nada. */
    private static DetalheDh conferirDetalhe(Navegador navegador, LinhaDh linha) {
        String numero = Texto.normalizar(linha.documentoHabil());
        DetalheDh detalhe = CondhReader.lerDetalhe(navegador);
        Matcher m = NP.matcher(numero);
        if (!m.matches() || !mesmoNumero(m.group(2), detalhe.numero())) {
            throw new ParadaNoSiafiException("O detalhe aberto no CONDH (DH " + detalhe.numero() + ") não é a "
                    + linha.documentoHabil() + " da lista. Nada foi guardado.", null);
        }
        return detalhe;
    }

    /** NP já no catálogo: confere o detalhe aberto e lê só a aba Dedução. */
    static NpCatalogada completarDeducao(Navegador navegador, LinhaDh linha, NpCatalogada np) {
        conferirDetalhe(navegador, linha);
        return lerDeducaoDaAberta(navegador, np);
    }

    /**
     * Lê o Código DARF e a Natureza da aba Dedução aberta. Só guarda o que a tela mostra como número (4 e 5 dígitos);
     * qualquer outra coisa fica vazia, porque estes dois campos são só uma sugestão: o que vai ao SIAFI é o que o usuário
     * confere no Pedido.
     */
    private static NpCatalogada lerDeducaoDaAberta(Navegador navegador, NpCatalogada np) {
        DeducaoDarf darf = CondhReader.lerDeducao(navegador);
        return np.comDeducao(darf.codigo().matches("\\d{4}") ? darf.codigo() : "",
                darf.natureza().matches("\\d{5}") ? darf.natureza() : "");
    }

    private static boolean mesmoNumero(String daLista, String doDetalhe) {
        try {
            return Long.parseLong(daLista) == Long.parseLong(doDetalhe == null ? "" : doDetalhe.strip());
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
