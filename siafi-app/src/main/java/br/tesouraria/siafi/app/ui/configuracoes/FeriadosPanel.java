package br.tesouraria.siafi.app.ui.configuracoes;

import br.tesouraria.siafi.app.ui.CampoMascara;
import br.tesouraria.siafi.core.calendario.ArquivosDeFeriados;
import br.tesouraria.siafi.core.calendario.ArquivosDeFeriados.Feriado;
import br.tesouraria.siafi.core.texto.Mascaras;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Os feriados de cada ano, que adiam vencimentos para o próximo dia útil. O que muda aqui vale já no próximo cálculo,
 * porque os arquivos são relidos a cada documento.
 */
public final class FeriadosPanel extends VBox {
    private static final DateTimeFormatter DATA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final double ALTURA_DA_LINHA = 30;
    private static final int LINHAS_VISIVEIS = 6;

    private final ArquivosDeFeriados arquivos;
    private final ComboBox<Integer> ano = new ComboBox<>();
    private final ListView<Feriado> lista = new ListView<>();
    private final TextField data = new TextField();
    private final TextField nome = new TextField();
    private final Button incluir = new Button("Incluir feriado");
    private final Button tirar = new Button("Tirar o escolhido");
    private final Label mensagem = new Label();

    public FeriadosPanel(ArquivosDeFeriados arquivos, int anoAtual) {
        super(10);
        this.arquivos = arquivos;
        getStyleClass().add("cartao");
        Label titulo = new Label("Feriados");
        titulo.getStyleClass().add("secao-titulo");
        Label nota = new Label("Vencimento que cai em feriado ou fim de semana passa para o próximo dia útil. Entram os "
                + "feriados que valem para órgãos federais; ponto facultativo não conta.");
        nota.setWrapText(true);
        nota.getStyleClass().add("rotulo-campo");
        lista.setFixedCellSize(ALTURA_DA_LINHA);
        lista.setPrefHeight(ALTURA_DA_LINHA * LINHAS_VISIVEIS + 2);
        lista.setMinHeight(Region.USE_PREF_SIZE);
        lista.setPlaceholder(new Label("Nenhum feriado neste ano"));
        lista.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(Feriado f, boolean vazio) {
                super.updateItem(f, vazio);
                setText(vazio || f == null ? null : texto(f));
            }
        });
        data.setPromptText("dd/mm/aaaa");
        data.setAccessibleText("Data do feriado");
        data.setPrefColumnCount(9);
        data.setMinWidth(Region.USE_PREF_SIZE);
        nome.setPromptText("nome do feriado");
        nome.setAccessibleText("Nome do feriado");
        CampoMascara.data(data);
        ano.setAccessibleText("Ano dos feriados");
        incluir.getStyleClass().add("botao-secundario");
        tirar.getStyleClass().add("botao-secundario");
        incluir.setMinWidth(Region.USE_PREF_SIZE);
        tirar.setMinWidth(Region.USE_PREF_SIZE);
        incluir.setOnAction(e -> incluir());
        tirar.setOnAction(e -> tirar());
        tirar.disableProperty().bind(lista.getSelectionModel().selectedItemProperty().isNull());
        mensagem.setWrapText(true);
        mensagem.managedProperty().bind(mensagem.textProperty().isNotEmpty());
        mensagem.visibleProperty().bind(mensagem.managedProperty());
        Label rotuloAno = new Label("Ano:");
        HBox topo = new HBox(12, rotuloAno, ano, tirar);
        topo.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(nome, Priority.ALWAYS);
        HBox novo = new HBox(12, data, nome, incluir);
        novo.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(titulo, nota, topo, lista, novo, mensagem);
        ano.valueProperty().addListener((o, antes, agora) -> listar());
        tentar(() -> {
            List<Integer> anos = arquivos.anos();
            ano.setItems(FXCollections.observableArrayList(anos));
            if (!anos.isEmpty()) {
                ano.setValue(anos.contains(anoAtual) ? anoAtual : anos.get(anos.size() - 1));
            }
        });
    }

    private void listar() {
        if (ano.getValue() != null) {
            tentar(() -> lista.getItems().setAll(arquivos.doAno(ano.getValue())));
        }
    }

    private void incluir() {
        LocalDate dia;
        try {
            dia = LocalDate.parse(Mascaras.data(data.getText()), DATA);
        } catch (DateTimeParseException e) {
            mostrar("Informe a data do feriado como dd/mm/aaaa.", true);
            return;
        }
        tentar(() -> {
            arquivos.incluir(dia, nome.getText());
            data.clear();
            nome.clear();
            if (ano.getValue() != null && ano.getValue() == dia.getYear()) {
                listar();
            } else {
                ano.setValue(dia.getYear());
            }
            mostrar(DATA.format(dia) + " incluído nos feriados.", false);
        });
    }

    private void tirar() {
        Feriado escolhido = lista.getSelectionModel().getSelectedItem();
        if (escolhido == null) {
            return;
        }
        tentar(() -> {
            arquivos.tirar(escolhido.data());
            listar();
            mostrar(texto(escolhido) + " saiu dos feriados.", false);
        });
    }

    /** Ano sem lista, data repetida e falha de disco viram mensagem no cartão. */
    private void tentar(Runnable acao) {
        try {
            acao.run();
        } catch (IllegalArgumentException e) {
            mostrar(e.getMessage(), true);
        } catch (RuntimeException e) {
            mostrar("Não consegui ler ou gravar o arquivo de feriados.", true);
        }
    }

    private static String texto(Feriado f) {
        return DATA.format(f.data()) + (f.nome().isEmpty() ? "" : "  " + f.nome());
    }

    private void mostrar(String texto, boolean erro) {
        mensagem.setText(texto);
        mensagem.getStyleClass().removeAll("estado-parou", "estado-ok");
        mensagem.getStyleClass().add(erro ? "estado-parou" : "estado-ok");
    }

    public ComboBox<Integer> ano() {
        return ano;
    }

    public ListView<Feriado> lista() {
        return lista;
    }

    public TextField campoData() {
        return data;
    }

    public TextField campoNome() {
        return nome;
    }

    public Button botaoIncluir() {
        return incluir;
    }

    public Button botaoTirar() {
        return tirar;
    }

    public String mensagem() {
        return mensagem.getText();
    }
}
