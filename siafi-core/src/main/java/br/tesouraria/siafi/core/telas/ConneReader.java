package br.tesouraria.siafi.core.telas;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.texto.Texto;

/**
 * CONNE: {@link #pesquisarEAbrir} navega até o detalhe da NE (campo de comando, filtros, lista) e {@link #ler} lê o
 * detalhe que estiver aberto, sem navegar nem digitar.
 */
public final class ConneReader {
    private static final Pattern CODIGO_DO_TITULO = Pattern.compile("^Subelemento\\s+(\\d+)\\b");
    private static final Pattern VALOR_DEPOIS_DOS_DOIS_PONTOS = Pattern.compile(":\\s*(.+)$");

    private ConneReader() {}

    /**
     * Um subelemento da NE como o CONNE mostra: o código, o título, o Total do Subelemento e o Valor a Liquidar dele.
     */
    public record SubelementoLido(String codigo, String titulo, BigDecimal total, BigDecimal aLiquidar) {}

    /**
     * {@code subelemento}, {@code totalSubelemento} e {@code valorALiquidar} são os do primeiro subelemento quando a NE
     * tem um só; com vários, o título do primeiro e as somas. {@code subelementos} traz um item por subelemento só
     * quando a NE tem mais de um (vazio na NE de um subelemento só).
     */
    public record DadosNE(String ne, String descricao, String subelemento,
                          BigDecimal totalSubelemento, BigDecimal valorALiquidar, List<SubelementoLido> subelementos) {
        public DadosNE {
            subelementos = subelementos == null ? List.of() : List.copyOf(subelementos);
        }

        public DadosNE(String ne, String descricao, String subelemento, BigDecimal totalSubelemento,
                       BigDecimal valorALiquidar) {
            this(ne, descricao, subelemento, totalSubelemento, valorALiquidar, List.of());
        }

        /** A NE tem mais de um subelemento: o valor precisa ser dividido pelo usuário. */
        public boolean temVariosSubelementos() {
            return subelementos.size() > 1;
        }
    }

    /** Vai ao CONNE, pesquisa a NE (ano e número), abre a NE na lista e deixa o detalhe dela na tela. */
    public static void pesquisarEAbrir(Navegador navegador, NumeroNE ne) {
        navegador.irPara("conne");
        navegador.digitar("conne.filtro.ano", String.valueOf(ne.ano()));
        navegador.digitar("conne.filtro.numero", String.valueOf(ne.numero()));
        navegador.clicar("conne.filtro.botao_pesquisar");
        long inicio = System.nanoTime();
        // Com um único resultado o CONNE pode abrir o detalhe da NE direto, sem mostrar a lista.
        Optional<String> apareceu = navegador.aguardarUmDe("conne.lista.linhas", "conne.descricao");
        if (apareceu.filter("conne.descricao"::equals).isPresent()) {
            return;
        }

        int linhas = navegador.contar("conne.lista.linhas");
        if (linhas == 0) {
            long segundos = (System.nanoTime() - inicio) / 1_000_000_000L;
            // Diagnóstico (só ano e número da NE, sem dado sensível): distingue espera curta de campo não registrado.
            String diagnostico = " [esperou " + segundos + " s; lista ou detalhe apareceu: " + apareceu.isPresent()
                    + "; Ano no campo: " + lerCampo(navegador, "conne.filtro.ano")
                    + "; Número no campo: " + lerCampo(navegador, "conne.filtro.numero")
                    + "; linhas agora: " + navegador.contar("conne.lista.linhas") + "]";
            // Quando o CONNE não acha nada ele mostra a advertência AT0053, e aguardarResultado() já parou nela.
            // Chegar aqui significa lista vazia sem mensagem (por exemplo, o SIAFI demorou): parar e deixar conferir.
            throw new ParadaNoSiafiException("O SIAFI não listou a " + ne.formatado()
                    + " no CONNE e não mostrou mensagem. Confira a tela do SIAFI." + diagnostico, null);
        }
        int escolhida = -1;
        int iguais = 0;
        for (int i = 0; i < linhas; i++) {
            if (ne.formatado().equals(navegador.texto("conne.lista.numero", i))) {
                iguais++;
                if (escolhida < 0) {
                    escolhida = i;
                }
            }
        }
        if (iguais > 1) {
            throw new ParadaNoSiafiException("A pesquisa no CONNE trouxe mais de uma linha da " + ne.formatado() + ".", null);
        }
        if (escolhida < 0) {
            throw new ParadaNoSiafiException("A pesquisa no CONNE não trouxe a " + ne.formatado() + " entre as " + linhas
                    + " linhas da lista.", null);
        }
        navegador.clicar("conne.lista.numero", escolhida);
        navegador.aguardarResultado("conne.descricao");
    }

    private static String lerCampo(Navegador navegador, String chave) {
        try {
            return "\"" + navegador.valor(chave) + "\"";
        } catch (RuntimeException e) {
            return "(não consegui ler)";
        }
    }

    /** O favorecido da NE no detalhe aberto: só dígitos do documento e o nome. Vazio se a tela não o mostra. */
    public record Favorecido(String documento, String nome) {}

    public static Optional<Favorecido> lerFavorecido(Navegador navegador) {
        if (!navegador.existe("conne.favorecido")) {
            return Optional.empty();
        }
        String documento = navegador.texto("conne.favorecido").replaceAll("\\D", "");
        String nome = navegador.existe("conne.nome_favorecido") ? navegador.texto("conne.nome_favorecido").strip() : "";
        return documento.isEmpty() ? Optional.empty() : Optional.of(new Favorecido(documento, nome));
    }

    /** O Tipo da NE (empenho) no detalhe aberto. Ordinário exige que as NFs somem o Valor a Liquidar. */
    public enum TipoNe { ORDINARIO, GLOBAL, ESTIMATIVO }

    /** Lê o Tipo da NE no detalhe aberto; vazio se a tela não mostra um dos três valores. */
    public static Optional<TipoNe> lerTipoDaNe(Navegador navegador) {
        if (!navegador.existe("conne.tipo_empenho")) {
            return Optional.empty();
        }
        return switch (Texto.normalizar(navegador.texto("conne.tipo_empenho"))) {
            case "ORDINARIO" -> Optional.of(TipoNe.ORDINARIO);
            case "GLOBAL" -> Optional.of(TipoNe.GLOBAL);
            case "ESTIMATIVO", "ESTIMATIVA" -> Optional.of(TipoNe.ESTIMATIVO);
            default -> Optional.empty();
        };
    }

    /** Lê a Natureza da Despesa do detalhe da NE aberta. O elemento (final) é extraído por TipoDespesaRule. */
    public static String lerNatureza(Navegador navegador) {
        if (!navegador.existe("conne.natureza")) {
            throw new ParadaNoSiafiException("Não encontrei a Natureza da Despesa no detalhe da NE no CONNE.", null);
        }
        return navegador.texto("conne.natureza").strip();
    }

    public static DadosNE ler(Navegador navegador, NumeroNE esperada) {
        if (!navegador.existe("conne.descricao")) {
            throw new ParadaNoSiafiException("A tela aberta não é o detalhe de uma NE no CONNE. Abra a NE e tente de novo.", null);
        }

        String ano = navegador.texto("conne.ano");
        String tipo = Texto.normalizar(navegador.texto("conne.tipo"));
        String numero = navegador.texto("conne.numero");
        Optional<NumeroNE> aberta = tipo.equals("NE")
                ? NumeroNE.interpretar(ano + "NE" + numero, 0)
                : Optional.empty();
        if (aberta.isEmpty() || !aberta.get().equals(esperada)) {
            throw new ParadaNoSiafiException("A NE aberta no CONNE (" + ano + " " + tipo + " " + numero
                    + ") não é a NE esperada (" + esperada.formatado() + ").", null);
        }

        int subelementos = navegador.contar("conne.subelementos");
        if (subelementos == 0) {
            throw new ParadaNoSiafiException("Não encontrei o subelemento da NE no CONNE.", null);
        }
        String descricao = navegador.texto("conne.descricao");
        if (subelementos > 1) {
            return lerVariosSubelementos(navegador, esperada, descricao, subelementos);
        }
        String subelemento = navegador.texto("conne.subelemento_titulo");

        String botao = navegador.texto("conne.botao_total_subelemento");
        Optional<BigDecimal> total = totalDoBotao(botao);
        if (total.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o Total do Subelemento no CONNE.", botao);
        }

        // O painel com os totais abre ao clicar no botão. Se já estiver aberto, clicar de novo o fecharia.
        if (!navegador.aparece("conne.valor_a_liquidar")) {
            navegador.clicar("conne.botao_total_subelemento");
        }
        String textoALiquidar = navegador.texto("conne.valor_a_liquidar");
        Optional<BigDecimal> aLiquidar = Dinheiro.tentar(textoALiquidar);
        if (aLiquidar.isEmpty()) {
            throw new ParadaNoSiafiException("Não consegui ler o Valor a Liquidar no CONNE.", textoALiquidar);
        }

        // A Descrição é copiada como está na tela: só tiramos as pontas, sem normalizar.
        return new DadosNE(esperada.formatado(), descricao, subelemento, total.get(), aLiquidar.get());
    }

    private static Optional<BigDecimal> totalDoBotao(String botao) {
        Matcher depoisDosDoisPontos = VALOR_DEPOIS_DOS_DOIS_PONTOS.matcher(botao);
        return depoisDosDoisPontos.find() ? Dinheiro.tentar(depoisDosDoisPontos.group(1)) : Optional.empty();
    }

    /**
     * NE com mais de um subelemento: cada aba tem o seu botão "Total do Subelemento" e o seu painel com o Valor a
     * Liquidar. Clica o botão de cada aba (só se o painel dela ainda não está aberto) e lê os dois valores.
     */
    private static DadosNE lerVariosSubelementos(Navegador navegador, NumeroNE esperada, String descricao, int quantos) {
        List<SubelementoLido> lidos = new ArrayList<>();
        BigDecimal somaTotais = BigDecimal.ZERO;
        BigDecimal somaALiquidar = BigDecimal.ZERO;
        for (int i = 0; i < quantos; i++) {
            String titulo = navegador.texto("conne.subelemento_titulo_n", i).strip();
            Matcher codigo = CODIGO_DO_TITULO.matcher(titulo);
            if (!codigo.find()) {
                throw new ParadaNoSiafiException("Não consegui ler o código do subelemento " + (i + 1) + " da NE no CONNE.", titulo);
            }
            String botao = navegador.texto("conne.subelemento_botao_n", i);
            Optional<BigDecimal> total = totalDoBotao(botao);
            if (total.isEmpty()) {
                throw new ParadaNoSiafiException("Não consegui ler o Total do Subelemento " + codigo.group(1) + " no CONNE.", botao);
            }
            if (!navegador.aparece("conne.subelemento_a_liquidar_n", i)) {
                navegador.clicar("conne.subelemento_botao_n", i);
            }
            String textoALiquidar = navegador.texto("conne.subelemento_a_liquidar_n", i);
            Optional<BigDecimal> aLiquidar = Dinheiro.tentar(textoALiquidar);
            if (aLiquidar.isEmpty()) {
                throw new ParadaNoSiafiException("Não consegui ler o Valor a Liquidar do subelemento " + codigo.group(1)
                        + " no CONNE.", textoALiquidar);
            }
            // O painel flutua por cima do botão da aba seguinte: sem fechá-lo, o clique nela fica bloqueado.
            // A seta (>) da aba conta como clique fora e fecha o painel (mas expande a aba); o segundo clique recolhe
            // a aba e a tela volta ao estado de antes da leitura.
            if (i < quantos - 1 && navegador.aparece("conne.subelemento_a_liquidar_n", i)) {
                navegador.clicar("conne.subelemento_seta_n", i);
                navegador.clicar("conne.subelemento_seta_n", i);
            }
            lidos.add(new SubelementoLido(codigo.group(1), titulo, total.get(), aLiquidar.get()));
            somaTotais = somaTotais.add(total.get());
            somaALiquidar = somaALiquidar.add(aLiquidar.get());
        }
        return new DadosNE(esperada.formatado(), descricao, lidos.get(0).titulo(), somaTotais, somaALiquidar, lidos);
    }
}
