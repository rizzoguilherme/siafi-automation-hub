package br.tesouraria.siafi.app.ui.lancadas;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao;
import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import br.tesouraria.siafi.dh.dados.CredorRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;

import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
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

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DhLancadaRepository dhs;
    private final CredorRepository credores;
    private final Executor armazenamento;
    private final Executor naTela;
    private final ObservableList<Linha> linhas = FXCollections.observableArrayList();
    private final TableView<Linha> tabela = new TableView<>(linhas);
    private final TextField campoNp = new TextField();
    private final Button botaoInformarNp = new Button("Informar nota de pagamento");
    private final Button botaoNaoRegistrada = new Button("Marcar não registrada");
    private final Button botaoApagar = new Button("Apagar");
    private final Label mensagem = new Label();
    private final AvisoPanel painel;
    private final VBox conteudo;
    private Transferencia transferencia;
    private Arquivos arquivos;
    private Button botaoExportar;
    private Button botaoImportar;

    /** Exportar e importar o banco local. As três chamadas rodam no executor de armazenamento. */
    public interface Transferencia {
        void exportar(Path destino);

        Comparacao comparar(Path origem);

        /** Devolve o caminho da cópia de segurança (nulo se não havia banco). */
        Path importar(Path origem);
    }

    /** Onde o usuário escolhe o arquivo (a janela do Windows; nos testes, um valor fixo). Nulo = cancelou. */
    public interface Arquivos {
        Path paraSalvar(String nomeSugerido);

        Path paraAbrir();
    }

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

        tabela.setPlaceholder(new Label("Nenhum documento hábil preenchido ainda"));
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

        conteudo = new VBox(14, titulo, nota, tabela, acoes, mensagem);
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

    /** Mostra os botões Exportar dados e Importar dados. Sem isto a tela não os tem. */
    public void habilitarTransferencia(Transferencia transferencia, Arquivos arquivos) {
        this.transferencia = transferencia;
        this.arquivos = arquivos;
        Button exportar = new Button("Exportar dados…");
        Button importar = new Button("Importar dados…");
        exportar.getStyleClass().add("botao-secundario");
        importar.getStyleClass().add("botao-secundario");
        exportar.setOnAction(e -> exportar());
        importar.setOnAction(e -> escolherParaImportar());
        botaoExportar = exportar;
        botaoImportar = importar;
        Label aviso = new Label("O arquivo exportado tem CNPJs e NFs: trate-o como dado do órgão. Importar substitui os "
                + "dados deste computador (a ferramenta guarda uma cópia de segurança antes).");
        aviso.setWrapText(true);
        aviso.getStyleClass().add("rotulo-campo");
        HBox linha = new HBox(12, exportar, importar);
        linha.setAlignment(Pos.CENTER_LEFT);
        conteudo.getChildren().add(conteudo.getChildren().indexOf(mensagem), new VBox(6, linha, aviso));
    }

    private void exportar() {
        Path destino = arquivos.paraSalvar("dados-" + java.time.LocalDate.now() + ".db");
        if (destino == null) {
            return;
        }
        transferir(() -> {
            transferencia.exportar(destino);
            return "Dados exportados para " + destino.getFileName() + ". Guarde o arquivo como dado do órgão.";
        });
    }

    private void escolherParaImportar() {
        Path origem = arquivos.paraAbrir();
        if (origem == null) {
            return;
        }
        armazenamento.execute(() -> {
            try {
                Comparacao c = transferencia.comparar(origem);
                naTela.execute(() -> painel.perguntar("Importar dados",
                        "Isto SUBSTITUI os dados deste computador pelos do arquivo. Não há mesclagem.\n\n"
                                + "Agora: " + c.atual().texto() + "\nArquivo: " + c.novo().texto()
                                + "\n\nAntes da troca a ferramenta guarda uma cópia de segurança ao lado do banco.",
                        List.of("Cancelar", "Importar e substituir"), 0, resposta -> {
                            if (resposta == 1) {
                                transferir(() -> {
                                    Path backup = transferencia.importar(origem);
                                    return "Dados importados."
                                            + (backup == null ? "" : " Cópia de segurança: " + backup.getFileName() + ".");
                                });
                            }
                        }));
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar(e.getMessage(), true));
            }
        });
    }

    /** Roda a operação fora da thread da janela; o texto devolvido ou o motivo da falha vai para a tela. */
    private void transferir(java.util.function.Supplier<String> operacao) {
        armazenamento.execute(() -> {
            try {
                String texto = operacao.get();
                naTela.execute(() -> {
                    mostrar(texto, false);
                    atualizar();
                });
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar(e.getMessage() == null ? "Não consegui concluir." : e.getMessage(), true));
            }
        });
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
                    Long selecionada = tabela.getSelectionModel().getSelectedItem() == null ? null
                            : tabela.getSelectionModel().getSelectedItem().dh().id();
                    linhas.setAll(novas);
                    if (selecionada != null) {
                        novas.stream().filter(l -> l.dh().id() == selecionada).findFirst()
                                .ifPresent(l -> tabela.getSelectionModel().select(l));
                    }
                    atualizarBotoes();
                });
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar("Não consegui ler os dados locais.", true));
            }
        });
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

    public Button botaoExportar() {
        return botaoExportar;
    }

    public Button botaoImportar() {
        return botaoImportar;
    }

    public String mensagem() {
        return mensagem.getText();
    }

    public AvisoPanel painel() {
        return painel;
    }
}
