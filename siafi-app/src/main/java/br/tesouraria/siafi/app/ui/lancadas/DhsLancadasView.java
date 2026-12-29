package br.tesouraria.siafi.app.ui.lancadas;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import br.tesouraria.siafi.dh.dados.CredorRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * "DHs lançadas": o que a ferramenta já preencheu, da mais nova para a mais antiga. A ferramenta não sabe se a DH foi
 * registrada no SIAFI, então só o usuário muda a situação: informa a NP depois de registrar, marca como não registrada
 * (o que tira a NP, mas mantém a DH na lista) ou apaga a DH do banco. Esta tela só lê e altera os dados locais: nunca
 * toca o SIAFI. O acesso aos dados roda no executor de
 * armazenamento (nunca na thread da janela) e uma falha vira mensagem na tela.
 */
public final class DhsLancadasView extends StackPane {
    /** Uma linha da tabela: a DH e o nome pelo qual o usuário conhece o credor (apelido, ou o CNPJ se não há). */
    public record Linha(DhLancada dh, String credor) {}

    /** Quais documentos a lista mostra. */
    public enum Filtro {
        TODOS("Todos", null),
        SEM_NP("Sem nota de pagamento", Situacao.PREENCHIDA),
        REGISTRADOS("Registrados", Situacao.REGISTRADA),
        NAO_REGISTRADOS("Não registrados", Situacao.NAO_REGISTRADA);

        private final String texto;
        private final Situacao situacao;

        Filtro(String texto, Situacao situacao) {
            this.texto = texto;
            this.situacao = situacao;
        }

        private boolean aceita(DhLancada dh) {
            return situacao == null || dh.situacao() == situacao;
        }

        /** O texto da lista de opções. */
        @Override
        public String toString() {
            return texto;
        }
    }

    private static final String SEM_DOCUMENTOS = "Nenhum documento hábil preenchido ainda";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DhLancadaRepository dhs;
    private final CredorRepository credores;
    private final Executor armazenamento;
    private final Executor naTela;
    private final ObservableList<Linha> linhas = FXCollections.observableArrayList();
    private final FilteredList<Linha> visiveis = new FilteredList<>(linhas);
    private final TableView<Linha> tabela = new TableView<>(visiveis);
    private final TextField campoBusca = new TextField();
    private final ComboBox<Filtro> filtro = new ComboBox<>(FXCollections.observableArrayList(Filtro.values()));
    private final Label contagem = new Label();
    private final Label vazia = new Label(SEM_DOCUMENTOS);
    private final TextField campoNp = new TextField();
    private final Button botaoInformarNp = new Button("Informar nota de pagamento");
    private final Button botaoNaoRegistrada = new Button("Marcar não registrada");
    private final Button botaoApagar = new Button("Apagar");
    private final Label mensagem = new Label();
    private final AvisoPanel painel;
    private final VBox conteudo;

    public DhsLancadasView(DhLancadaRepository dhs, CredorRepository credores, Executor armazenamento, Executor naTela) {
        this.dhs = dhs;
        this.credores = credores;
        this.armazenamento = armazenamento;
        this.naTela = naTela;

        Label titulo = new Label("Documentos hábeis lançados");
        titulo.getStyleClass().add("pergunta-inicio");
        Label nota = new Label("A ferramenta não sabe se o documento hábil foi registrado no SIAFI: só você muda a situação. "
                + "Depois de registrar, informe a nota de pagamento. Se ela foi informada errada ou o rascunho foi "
                + "descartado, marque como não registrado (o documento fica na lista, sem nota de pagamento). "
                + "Apagar tira o documento do banco.");
        nota.setWrapText(true);
        nota.getStyleClass().add("rotulo-campo");

        campoBusca.setPromptText("buscar por empenho, credor, CNPJ, nota de pagamento ou valor");
        campoBusca.textProperty().addListener((o, antes, agora) -> aplicarFiltro());
        filtro.setValue(Filtro.TODOS);
        filtro.valueProperty().addListener((o, antes, agora) -> aplicarFiltro());
        contagem.getStyleClass().add("rotulo-campo");
        contagem.setMinWidth(Region.USE_PREF_SIZE);
        filtro.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(campoBusca, Priority.ALWAYS);
        HBox busca = new HBox(12, campoBusca, filtro, contagem);
        busca.setAlignment(Pos.CENTER_LEFT);

        tabela.setPlaceholder(vazia);
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabela.getColumns().add(coluna("Data", l -> DATA.format(l.dh().criadaEm())));
        tabela.getColumns().add(coluna("Unidade gestora", l -> l.dh().ug()));
        tabela.getColumns().add(coluna("Nota de empenho", l -> l.dh().ne()));
        tabela.getColumns().add(coluna("Credor", Linha::credor));
        tabela.getColumns().add(coluna("Valor (R$)", l -> dinheiro(l.dh())));
        tabela.getColumns().add(coluna("Credor da nota de empenho", DhsLancadasView::credorDaNe));
        tabela.getColumns().add(coluna("Situação", l -> l.dh().situacao().texto()));
        tabela.getColumns().add(coluna("Nota de pagamento", l -> l.dh().np() == null ? "" : l.dh().np()));
        VBox.setVgrow(tabela, Priority.ALWAYS);

        campoNp.setPromptText("nota de pagamento registrada (ex.: 2026NP000555)");
        campoNp.setPrefColumnCount(22);
        botaoInformarNp.getStyleClass().add("botao-principal");
        botaoNaoRegistrada.getStyleClass().add("botao-secundario");
        botaoApagar.getStyleClass().add("botao-secundario");
        botaoInformarNp.setOnAction(e -> informarNp());
        botaoNaoRegistrada.setOnAction(e -> pedirConfirmacaoDeNaoRegistrada());
        botaoApagar.setOnAction(e -> pedirConfirmacaoDeApagar());
        tabela.getSelectionModel().selectedItemProperty().addListener((o, antes, agora) -> atualizarBotoes());
        mensagem.setWrapText(true);
        HBox acoes = new HBox(12, campoNp, botaoInformarNp, botaoNaoRegistrada, botaoApagar);
        acoes.setAlignment(Pos.CENTER_LEFT);

        conteudo = new VBox(14, titulo, nota, busca, tabela, acoes, mensagem);
        conteudo.setPadding(new Insets(32, 48, 24, 48));
        getChildren().add(conteudo);
        painel = AvisoPanel.sobre(this);
        getStyleClass().add("inicio");
        atualizarBotoes();
    }

    /** Mostra o quadro do catálogo de notas de pagamento (acima da mensagem). Sem isto a tela não o tem. */
    public void habilitarCatalogo(CatalogoNpPanel catalogo) {
        catalogo.usarPainel(painel);
        conteudo.getChildren().add(conteudo.getChildren().indexOf(mensagem), catalogo);
    }

    /** Lê os dados locais (fora da thread da janela) e refaz a tabela. */
    public void atualizar() {
        armazenamento.execute(() -> {
            try {
                List<DhLancada> lidas = dhs.listar();
                Map<String, String> credorPorCnpj = new HashMap<>();
                List<Linha> novas = new ArrayList<>();
                for (DhLancada dh : lidas) {
                    String nome = credorPorCnpj.computeIfAbsent(dh.cnpj(),
                            cnpj -> credores.apelido(cnpj).orElse(cnpjFormatado(cnpj)));
                    novas.add(new Linha(dh, nome));
                }
                naTela.execute(() -> {
                    Long selecionada = idSelecionado();
                    linhas.setAll(novas);
                    mostrarSelecionando(selecionada);
                });
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar("Não consegui ler os dados locais.", true));
            }
        });
    }

    /** Mostra só os documentos do filtro, sem busca (usado pelas pendências da tela inicial). */
    public void filtrar(Filtro novo) {
        campoBusca.clear();
        filtro.setValue(novo);
    }

    private void aplicarFiltro() {
        Long selecionada = idSelecionado();
        String[] palavras = simples(campoBusca.getText()).split(" ");
        Filtro escolhido = filtro.getValue();
        visiveis.setPredicate(l -> {
            if (!escolhido.aceita(l.dh())) return false;
            String texto = textoDeBusca(l);
            for (String palavra : palavras) {
                if (!texto.contains(palavra)) return false;
            }
            return true;
        });
        mostrarSelecionando(selecionada);
    }

    private Long idSelecionado() {
        Linha l = tabela.getSelectionModel().getSelectedItem();
        return l == null ? null : l.dh().id();
    }

    /**
     * Depois de a lista mudar, mantém escolhido o mesmo documento, ou nenhum se ele saiu da vista: a tabela sozinha
     * passaria a escolha para a linha vizinha, e os botões agiriam no documento errado.
     */
    private void mostrarSelecionando(Long id) {
        tabela.getSelectionModel().clearSelection();
        if (id != null) {
            visiveis.stream().filter(l -> l.dh().id() == id).findFirst()
                    .ifPresent(l -> tabela.getSelectionModel().select(l));
        }
        contagem.setText(linhas.isEmpty() ? "" : visiveis.size() + " de " + linhas.size());
        vazia.setText(linhas.isEmpty() ? SEM_DOCUMENTOS : "Nenhum documento com essa busca");
        atualizarBotoes();
    }

    /** Tudo o que a busca olha, com e sem pontuação: "8400,00", "8.400,00", "NE333" e "2026NE000333" acham igual. */
    private static String textoDeBusca(Linha l) {
        DhLancada dh = l.dh();
        String valor = dinheiro(dh);
        return simples(String.join(" ", dh.ne(), curto(dh.ne()), l.credor(), dh.cnpj(), cnpjFormatado(dh.cnpj()),
                dh.np() == null ? "" : dh.np() + " " + curto(dh.np()), valor, valor.replace(".", ""), dh.ug()));
    }

    /** "2026NE000333" vira "NE333"; outro formato fica como está. */
    private static String curto(String documento) {
        return documento.replaceFirst("^\\d{4}([A-Z]{2})0*", "$1");
    }

    private static String simples(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /** Um aviso vindo de fora (por exemplo, o banco local não abriu). */
    public void avisar(String texto) {
        mostrar(texto, false);
    }

    private void informarNp() {
        Linha escolhida = tabela.getSelectionModel().getSelectedItem();
        if (escolhida == null) {
            mostrar("Escolha uma DH na tabela.", true);
            return;
        }
        long id = escolhida.dh().id();
        String np = campoNp.getText();
        executar(() -> dhs.informarNp(id, np), () -> {
            campoNp.clear();
            mostrar("NP informada: a DH da " + escolhida.dh().ne() + " agora está registrada.", false);
        });
    }

    private void pedirConfirmacaoDeNaoRegistrada() {
        Linha escolhida = tabela.getSelectionModel().getSelectedItem();
        if (escolhida == null) {
            mostrar("Escolha uma DH na tabela.", true);
            return;
        }
        DhLancada dh = escolhida.dh();
        String sobreNp = dh.np() == null ? "" : "O número da NP (" + dh.np() + ") será retirado desta DH.\n";
        painel.perguntar("Marcar como não registrada",
                "Use quando a DH não foi registrada no SIAFI (por exemplo, o rascunho foi descartado) ou quando a NP foi "
                        + "informada errada.\n\n" + resumo(escolhida) + "\n\n" + sobreNp
                        + "A DH continua na lista e as NFs dela deixam de gerar aviso de NF já lançada.",
                List.of("Marcar como não registrada", "Cancelar"), 1, resposta -> {
                    if (resposta == 0) {
                        executar(() -> dhs.marcarNaoRegistrada(dh.id()),
                                () -> mostrar("DH da " + dh.ne() + " marcada como não registrada.", false));
                    }
                });
    }

    private void pedirConfirmacaoDeApagar() {
        Linha escolhida = tabela.getSelectionModel().getSelectedItem();
        if (escolhida == null) {
            mostrar("Escolha uma DH na tabela.", true);
            return;
        }
        DhLancada dh = escolhida.dh();
        painel.perguntar("Apagar DH do banco",
                "A DH e as NFs dela serão apagadas do banco local. Isso não desfaz nada no SIAFI e não dá para "
                        + "desfazer aqui.\n\n" + resumo(escolhida),
                List.of("Apagar", "Cancelar"), 1, resposta -> {
                    if (resposta == 0) {
                        executar(() -> dhs.apagar(dh.id()),
                                () -> mostrar("DH da " + dh.ne() + " apagada do banco.", false));
                    }
                });
    }

    private static String resumo(Linha l) {
        DhLancada dh = l.dh();
        return dh.ne() + "  |  " + l.credor() + "  |  R$ " + dinheiro(dh) + "  |  " + dh.situacao().texto();
    }

    /** Roda a alteração fora da thread da janela; mostra o motivo da recusa ou, se deu certo, o resultado e a tabela nova. */
    private void executar(Runnable alteracao, Runnable aoDarCerto) {
        armazenamento.execute(() -> {
            try {
                alteracao.run();
                naTela.execute(() -> {
                    aoDarCerto.run();
                    atualizar();
                });
            } catch (IllegalArgumentException | IllegalStateException e) {
                naTela.execute(() -> mostrar(e.getMessage(), true));
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar("Não consegui gravar os dados locais.", true));
            }
        });
    }

    private void atualizarBotoes() {
        Linha escolhida = tabela.getSelectionModel().getSelectedItem();
        Situacao situacao = escolhida == null ? null : escolhida.dh().situacao();
        botaoInformarNp.setDisable(situacao == null);
        botaoNaoRegistrada.setDisable(situacao == null || situacao == Situacao.NAO_REGISTRADA);
        botaoApagar.setDisable(situacao == null);
    }

    private void mostrar(String texto, boolean erro) {
        mensagem.setText(texto);
        mensagem.getStyleClass().removeAll("estado-parou", "estado-ok");
        if (erro) {
            mensagem.getStyleClass().add("estado-parou");
        }
    }

    private static TableColumn<Linha, String> coluna(String titulo, Function<Linha, String> texto) {
        TableColumn<Linha, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(v -> new javafx.beans.property.ReadOnlyStringWrapper(texto.apply(v.getValue())));
        c.setSortable(false);
        c.setStyle("-fx-alignment: CENTER;");
        c.setCellFactory(coluna -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vazio) {
                super.updateItem(item, vazio);
                setText(vazio ? null : item);
                setAlignment(javafx.geometry.Pos.CENTER);
                getStyleClass().remove("celula-diferente");
                if (!vazio && item != null && item.startsWith("DIFERENTE")) {
                    getStyleClass().add("celula-diferente");
                }
            }
        });
        return c;
    }

    private static String dinheiro(DhLancada dh) {
        if (dh.valorTotal() == null) {
            return "";
        }
        return new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(new Locale("pt", "BR")))
                .format(dh.valorTotal());
    }

    /** O favorecido da NE lido no CONNE contra o CNPJ do pedido: confere, é diferente (e qual é) ou não foi verificado. */
    static String credorDaNe(Linha l) {
        String favorecido = l.dh().favorecidoNe();
        if (favorecido == null) {
            return "não verificado";
        }
        return favorecido.equals(l.dh().cnpj()) ? "confere" : "DIFERENTE: " + cnpjFormatado(favorecido);
    }

    private static String cnpjFormatado(String cnpj) {
        return cnpj == null ? "" : br.tesouraria.siafi.app.ui.CampoCnpj.formatar(cnpj);
    }

    // ---- para os testes ----------------------------------------------------------------------------------------

    public TableView<Linha> tabela() {
        return tabela;
    }

    public TextField campoBusca() {
        return campoBusca;
    }

    public ComboBox<Filtro> filtro() {
        return filtro;
    }

    public String contagem() {
        return contagem.getText();
    }

    public TextField campoNp() {
        return campoNp;
    }

    public Button botaoInformarNp() {
        return botaoInformarNp;
    }

    public Button botaoNaoRegistrada() {
        return botaoNaoRegistrada;
    }

    public Button botaoApagar() {
        return botaoApagar;
    }

    public String mensagem() {
        return mensagem.getText();
    }

    public AvisoPanel painel() {
        return painel;
    }
}
