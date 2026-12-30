package br.tesouraria.siafi.app.mcp;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.dh.DhPermissions;
import br.tesouraria.siafi.dh.fluxo.DhService;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * O que o servidor MCP sabe fazer no SIAFI, sempre pelos mesmos leitores e pelo mesmo {@link DhService} da janela. Quem
 * loga é o usuário, no Chrome da ferramenta. Verificar Consistência, Salvar Rascunho e Registrar não existem aqui.
 *
 * <p>Sem {@code comPreenchimento}, as ferramentas de escrita não são oferecidas e a sessão abre com permissões só de
 * leitura: mesmo um erro de programação não consegue digitar no incdh.
 */
public final class FerramentasSiafi {
    /** Abre a sessão com as permissões dadas, usa o navegador e fecha. */
    @FunctionalInterface
    public interface Siafi {
        String usar(Permissions permissoes, Function<Navegador, String> acao);
    }

    /** Os dados locais do Hub (NPs do catálogo e DHs lançadas). Qualquer falha vira {@link RuntimeException}. */
    public interface Historico {
        /** A pergunta da trava de Optante e Não Optante, se o histórico do CNPJ não combina com Optante. */
        Optional<String> alertaDeOptante(Resumo resumo);

        /** Um aviso para cada nota que já foi lançada em outra DH. */
        List<String> notasJaLancadas(Resumo resumo);

        /** Guarda a DH como preenchida, como a janela faz ao chegar ao Pré-Doc. */
        void registrarPreenchida(Resumo resumo);
    }

    static final String INSTRUCOES = "Consulta e preenche o SIAFI Web pelo Chrome do Siafi Automation Hub. O usuário já"
            + " precisa estar logado, com uma única aba aberta. Nunca verifica, salva rascunho nem registra: esses cliques são"
            + " do usuário. Se uma ferramenta responder PAROU, mostre o motivo ao usuário e não repita sozinho.";
    private static final String PARADA = "PAROU AQUI, como deve ser. Confira a tela do SIAFI e clique você mesmo em Verificar"
            + " Consistência e Registrar.";

    private final Siafi siafi;
    private final Historico historico;
    private final boolean comPreenchimento;
    private final Supplier<LocalDate> hoje;
    private Resumo conferido;
    private int conferencias;

    public FerramentasSiafi(Siafi siafi, Historico historico, boolean comPreenchimento, Supplier<LocalDate> hoje) {
        this.siafi = siafi;
        this.historico = historico;
        this.comPreenchimento = comPreenchimento;
        this.hoje = hoje;
    }

    public List<Ferramenta> todas() {
        List<Ferramenta> f = new ArrayList<>();
        f.add(new Ferramenta("situacao_siafi", "Diz se o Chrome da ferramenta está aberto e que tela do SIAFI aparece."
                + " Não navega.", formato(List.of()), true, a -> ler(this::situacao)));
        f.add(new Ferramenta("consultar_ne", "Lê uma nota de empenho no CONNE: descrição, subelemento, total e valor a"
                + " liquidar.", formato(List.of("ne"), NE), true, a -> consultarNe(ne(a))));
        f.add(new Ferramenta("listar_dhs_da_ne", "Lista no CONDH os documentos hábeis ligados a uma nota de empenho.",
                formato(List.of("ne"), NE), true, a -> listarDhs(ne(a))));
        f.add(new Ferramenta("detalhar_dh", "Abre no CONDH um documento hábil da lista de uma nota de empenho e lê"
                + " observação, situação e empenhos.", formato(List.of("ne", "documento"), NE,
                Map.entry("documento", "Número como aparece na lista, ex.: 2026NP000555")), true,
                a -> detalharDh(ne(a), obrigatorio(a, "documento"))));
        f.add(new Ferramenta("conferir_liquidacao", "Lê o SIAFI e monta o resumo de uma liquidação NP Optante, sem escrever"
                + " nada. Devolve um código para a preencher_liquidacao.", formatoDaLiquidacao(), true, this::conferir));
        if (comPreenchimento) {
            f.add(new Ferramenta("preencher_liquidacao", "Preenche no incdh a liquidação conferida e para no Pré-Doc. Só use"
                    + " depois de mostrar o resumo ao usuário e ele autorizar esta liquidação.", formato(List.of("codigo"),
                    Map.entry("codigo", "O código devolvido pela conferir_liquidacao")), false, this::preencher));
        }
        return f;
    }

    /** As permissões da DH sem nenhuma escrita e sem a transação incdh. */
    static Permissions soLeitura() {
        Permissions p = DhPermissions.padrao();
        Set<String> transacoes = new java.util.HashSet<>(p.transacoes());
        transacoes.remove("incdh");
        return new Permissions(p.cliques(), p.campos(), p.listas(), Set.copyOf(transacoes), Map.of(), Set.of(), Set.of());
    }

    private String ler(Function<Navegador, String> acao) {
        return siafi.usar(soLeitura(), acao);
    }

    /** Como {@link #ler}, para o que navega: com uma DH em edição a navegação perderia o que está na tela. */
    private String navegar(Function<Navegador, String> acao) {
        return ler(n -> {
            exigirSemDhEmEdicao(n);
            return acao.apply(n);
        });
    }

    /**
     * O detalhe do CONDH usa o mesmo formulário do incdh. Ele só conta como consulta com o botão Alterar na tela e sem
     * o Registrar; na dúvida, vale como edição.
     */
    static boolean dhEmEdicao(Navegador n) {
        if (!n.existe("incdh.basicos.credor") && !n.existe("incdh.principal.aba")) {
            return false;
        }
        return n.existe("incdh.edicao.botao_registrar") || !n.existe("condh.detalhe.botao_alterar");
    }

    private static void exigirSemDhEmEdicao(Navegador n) {
        n.conferirAbaUnica();
        if (dhEmEdicao(n)) {
            throw new ParadaNoSiafiException("Há um documento hábil em edição no SIAFI. Sair dessa tela perderia o que está"
                    + " nela, então nada foi feito. Termine ou feche o documento primeiro.", null);
        }
    }

    private String situacao(Navegador n) {
        return "Chrome da ferramenta aberto. Título da página: " + n.titulo().strip() + "\nMenu do SIAFI visível: "
                + (n.existe("menu.comando") ? "sim (logado)" : "não (falta o login ou a página ainda não abriu)")
                + "\nDocumento hábil em edição: " + (dhEmEdicao(n) ? "sim" : "não");
    }

    private String consultarNe(NumeroNE ne) {
        return navegar(n -> {
            ConneReader.pesquisarEAbrir(n, ne);
            ConneReader.DadosNE d = ConneReader.ler(n, ne);
            return "NE " + d.ne() + "\nDescrição: " + d.descricao() + "\nSubelemento: " + d.subelemento()
                    + "\nTotal do subelemento: " + d.totalSubelemento() + "\nValor a liquidar: " + d.valorALiquidar();
        });
    }

    private static List<LinhaDh> pesquisarDhs(Navegador n, NumeroNE ne) {
        n.irPara("condh");
        CondhReader.pesquisarPorNE(n, ne);
        return CondhReader.lerLista(n);
    }

    private String listarDhs(NumeroNE ne) {
        return navegar(n -> {
            List<LinhaDh> lista = pesquisarDhs(n, ne);
            if (lista.isEmpty()) {
                return "Nenhum documento hábil encontrado para a " + ne.formatado() + ".";
            }
            StringBuilder s = new StringBuilder("Documentos hábeis da " + ne.formatado() + ":");
            for (LinhaDh l : lista) {
                s.append("\n- ").append(l.documentoHabil()).append(" | credor ").append(l.credor()).append(" | origem ")
                        .append(l.documentoOrigem()).append(" | ").append(l.estado()).append(" | líquido ")
                        .append(l.valorLiquido()).append(" | deduções ").append(l.deducoes());
            }
            int paginas = CondhReader.paginacao(n).total();
            return paginas > 1 ? s + "\nEsta é a página 1 de " + paginas + ": há mais documentos no SIAFI." : s.toString();
        });
    }

    private String detalharDh(NumeroNE ne, String documento) {
        String procurado = documento.replaceAll("\\s+", "");
        return navegar(n -> {
            List<LinhaDh> lista = pesquisarDhs(n, ne);
            List<Integer> iguais = new ArrayList<>();
            for (int i = 0; i < lista.size(); i++) {
                if (lista.get(i).documentoHabil().replaceAll("\\s+", "").equalsIgnoreCase(procurado)) {
                    iguais.add(i);
                }
            }
            if (iguais.size() != 1) {
                throw new ParadaNoSiafiException("Achei " + iguais.size() + " linha(s) com o documento " + procurado
                        + " na primeira página da " + ne.formatado() + ". Nada foi aberto.", null);
            }
            CondhReader.abrirDetalhe(n, iguais.get(0));
            DetalheDh d = CondhReader.lerDetalhe(n);
            PrincipalOrcamento p = CondhReader.lerPrincipalComOrcamento(n);
            StringBuilder s = new StringBuilder("DH " + d.numero() + "\nObservação: " + d.observacao() + "\nAba Dedução: "
                    + (d.temAbaDeducao() ? "sim" : "não") + "\nSituação: " + p.situacao() + "\nTem contrato: " + p.temContrato());
            p.itens().forEach(i -> s.append("\n- empenho ").append(i.empenho()).append(" | subelemento ")
                    .append(i.subelemento()).append(" | liquidado ").append(i.liquidado()));
            return s.toString();
        });
    }

    private String conferir(JsonObject a) {
        conferido = null;
        EntradaDh entrada = EntradaDh.deTextos(obrigatorio(a, "ne"), texto(a, "dh_origem"), obrigatorio(a, "cnpj"),
                obrigatorio(a, "apelido"), texto(a, "subelemento"), texto(a, "vencimento"), obrigatorio(a, "ateste"),
                notas(a)).exigirValida();
        ne(a); // recusa a NE ambígua do começo do ano antes de abrir o SIAFI
        List<String> andamento = new ArrayList<>();
        try {
            return navegar(n -> {
                Resumo r = new DhService(n).conferir(entrada, new SemDecisaoDoUsuario(), andamento::add);
                String avisos = avisosDoHistorico(r);
                conferido = r;
                conferencias++;
                return "Código: " + codigo() + "\n" + String.join("\n", andamento) + "\n" + descrever(r) + avisos;
            });
        } catch (CanceladoPeloUsuarioException e) {
            throw new ParadaNoSiafiException("Esta liquidação precisa de uma decisão do usuário (origem de outro credor, aviso"
                    + " ou outra unidade gestora). Faça pela janela do Hub. Nada foi preenchido.", null);
        }
    }

    /** Para se o histórico do CNPJ pede uma resposta do usuário. Sem os dados locais, avisa que nada foi comparado. */
    private String avisosDoHistorico(Resumo r) {
        Optional<String> alerta;
        List<String> notas;
        try {
            alerta = historico.alertaDeOptante(r);
            notas = historico.notasJaLancadas(r);
        } catch (RuntimeException e) {
            return "\nAVISO: não consegui ler os dados locais do Hub. Não comparei com o histórico do credor nem procurei nota"
                    + " já lançada.";
        }
        if (alerta.isPresent()) {
            throw new ParadaNoSiafiException(alerta.get() + "\nSó o usuário responde isso, na janela do Hub. Nada foi"
                    + " preenchido.", null);
        }
        StringBuilder s = new StringBuilder();
        notas.forEach(n -> s.append("\nAVISO: ").append(n));
        return s.toString();
    }

    private String guardar(Resumo r) {
        try {
            historico.registrarPreenchida(r);
            return "";
        } catch (RuntimeException e) {
            return "\nAVISO: não consegui guardar esta DH na lista de DHs lançadas do Hub.";
        }
    }

    private String preencher(JsonObject a) {
        if (conferido == null || !codigo().equals(obrigatorio(a, "codigo"))) {
            throw new IllegalArgumentException("Este código não é o da última conferência. Rode a conferir_liquidacao de novo."
                    + " Nada foi preenchido.");
        }
        Resumo r = conferido;
        conferido = null; // cada conferência vale para um preenchimento só
        List<ResultadoTela> feitas = new ArrayList<>();
        try {
            return siafi.usar(DhPermissions.padrao(), n -> {
                exigirSemDhEmEdicao(n);
                new DhService(n).preencher(r, feitas::add);
                return telas(feitas) + guardar(r) + "\n" + PARADA;
            });
        } catch (ParadaNoSiafiException e) {
            throw new ParadaNoSiafiException(e.getMessage() + (feitas.isEmpty() ? "" : "\nO que já foi preenchido:\n"
                    + telas(feitas)), null);
        }
    }

    private String codigo() {
        return "L" + conferencias;
    }

    static String descrever(Resumo r) {
        StringBuilder s = new StringBuilder("NE: " + r.pedido().nes().stream().map(NumeroNE::formatado).toList()
                + "\nDH de origem: " + r.pedido().numeroDhOrigem() + (r.outroCredor() ? " (de OUTRO credor)" : "")
                + "\nCredor: " + r.leitura().nomeFavorecido() + "\nTipo de despesa: " + r.tipo()
                + "\nTotal das notas: " + r.pedido().total() + "\nValor a liquidar na NE: " + r.leitura().valorALiquidar()
                + "\nVencimento: " + r.pedido().vencimento() + "\nObservação: " + r.pedido().observacao());
        r.avisos().forEach(x -> s.append("\nAVISO: ").append(x));
        return s.toString();
    }

    /** O texto das telas, sem os dados bancários: eles ficam só na tela do SIAFI, para o usuário conferir. */
    static String telas(List<ResultadoTela> telas) {
        StringBuilder s = new StringBuilder();
        for (ResultadoTela t : telas) {
            var visiveis = t.itens().stream().filter(c -> !bancario(c.campo())).toList();
            s.append(s.isEmpty() ? "" : "\n").append(new ResultadoTela(t.tela(), visiveis).paraTexto());
            if (visiveis.size() < t.itens().size()) {
                s.append("\n  [info]  Dados bancários: confira na tela do SIAFI.");
            }
        }
        return s.toString();
    }

    private static boolean bancario(String campo) {
        String c = Texto.normalizar(campo);
        return c.startsWith("BANCO") || c.startsWith("AGENCIA") || c.startsWith("CONTA (");
    }

    private NumeroNE ne(JsonObject a) {
        String texto = obrigatorio(a, "ne");
        NumeroNE.avisoDeInicioDeAno(texto, hoje.get()).ifPresent(aviso -> {
            throw new IllegalArgumentException("Começo do ano: informe a NE com o ano na frente. " + aviso);
        });
        return NumeroNE.interpretar(texto, hoje.get().getYear()).orElseThrow(() -> new IllegalArgumentException(
                "\"" + texto + "\" não parece um número de NE (use 333 ou " + hoje.get().getYear() + "NE000333)."));
    }

    private static List<String[]> notas(JsonObject a) {
        JsonElement lista = a.get("notas");
        if (!(lista instanceof JsonArray todas) || todas.isEmpty()) {
            throw new IllegalArgumentException("Falta informar as notas fiscais.");
        }
        List<String[]> notas = new ArrayList<>();
        for (JsonElement e : todas) {
            if (!e.isJsonObject()) {
                throw new IllegalArgumentException("Cada nota fiscal precisa de numero, emissao e valor.");
            }
            JsonObject n = e.getAsJsonObject();
            notas.add(new String[] {obrigatorio(n, "numero"), obrigatorio(n, "emissao"), obrigatorio(n, "valor")});
        }
        return notas;
    }

    private static String texto(JsonObject a, String nome) {
        JsonElement e = a.get(nome);
        if (e == null || e.isJsonNull()) {
            return "";
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("O campo " + nome + " precisa ser texto.");
        }
        return e.getAsString().strip();
    }

    private static String obrigatorio(JsonObject a, String nome) {
        String t = texto(a, nome);
        if (t.isEmpty()) {
            throw new IllegalArgumentException("Falta informar " + nome + ".");
        }
        return t;
    }

    private static final Map.Entry<String, String> NE = Map.entry("ne", "Nota de empenho, de preferência com o ano: 2026NE000333");

    private static JsonObject formatoDaLiquidacao() {
        JsonObject f = formato(List.of("ne", "cnpj", "apelido", "ateste", "notas"), NE,
                Map.entry("dh_origem", "DH a copiar, ex.: 2026NP000555. Vazio: busca pelo CNPJ"),
                Map.entry("cnpj", "CPF ou CNPJ do credor"), Map.entry("apelido", "Apelido do credor, ex.: DINO-TRANSP"),
                Map.entry("subelemento", "Vazio: vale o da NE"), Map.entry("vencimento", "dd/mm/aaaa. Vazio: sugerido"),
                Map.entry("ateste", "dd/mm/aaaa"));
        JsonObject notas = new JsonObject();
        notas.addProperty("type", "array");
        notas.add("items", formato(List.of("numero", "emissao", "valor"), Map.entry("numero", "Só dígitos"),
                Map.entry("emissao", "dd/mm/aaaa"), Map.entry("valor", "Com vírgula nos centavos: 3.075,40")));
        f.getAsJsonObject("properties").add("notas", notas);
        return f;
    }

    @SafeVarargs
    private static JsonObject formato(List<String> obrigatorios, Map.Entry<String, String>... campos) {
        JsonObject propriedades = new JsonObject();
        for (Map.Entry<String, String> c : campos) {
            JsonObject p = new JsonObject();
            p.addProperty("type", "string");
            p.addProperty("description", c.getValue());
            propriedades.add(c.getKey(), p);
        }
        JsonArray exigidos = new JsonArray();
        obrigatorios.forEach(exigidos::add);
        JsonObject f = new JsonObject();
        f.addProperty("type", "object");
        f.add("properties", propriedades);
        f.add("required", exigidos);
        return f;
    }

    /** Aceita a origem do mesmo credor (ela aparece no resumo) e recusa tudo o que na janela seria uma pergunta. */
    static final class SemDecisaoDoUsuario implements ConfirmadorOrigem {
        @Override public Decisao decidir(BuscaOrigemService.Origem origem) {
            return origem.outroCredor() ? Decisao.CANCELAR : Decisao.USAR;
        }

        @Override public boolean autorizarOutroCredor(String motivo) {
            return false;
        }

        @Override public boolean confirmarAviso(String aviso) {
            return false;
        }

        @Override public boolean confirmarClassificacao(String alerta) {
            return false;
        }

        @Override public boolean confirmarTrocaDeUg(String ugAtual, String ugDesejada) {
            return false;
        }
    }
}
