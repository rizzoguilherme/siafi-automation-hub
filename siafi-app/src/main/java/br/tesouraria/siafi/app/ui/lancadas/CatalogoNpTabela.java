package br.tesouraria.siafi.app.ui.lancadas;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A tabela do catálogo de NPs: o que a varredura já guardou neste computador, com a coluna Optante, filtros por unidade
 * e por Optante e o total de cada unidade. Só mostra; nada aqui escreve no banco nem no SIAFI.
 */
final class CatalogoNpTabela extends VBox {
    static final String TODAS = "Todas";
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ObservableList<NpCatalogada> linhas = FXCollections.observableArrayList();
    private final TableView<NpCatalogada> tabela = new TableView<>(linhas);
    private final ComboBox<String> unidade = new ComboBox<>();
    private final ComboBox<String> optante = new ComboBox<>();
    private final Label totais = new Label();
    private List<NpCatalogada> todas = List.of();
    private Map<String, String> nomePorUg = Map.of();

    CatalogoNpTabela() {
        super(6);
        tabela.setPlaceholder(new Label("Nenhuma nota de pagamento no catálogo ainda"));
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabela.setPrefHeight(260);
        tabela.getColumns().add(coluna("Unidade", np -> nomeDaUnidade(np.ug())));
        tabela.getColumns().add(coluna("Nota de pagamento", NpCatalogada::np));
        tabela.getColumns().add(coluna("Credor", np -> cnpjFormatado(np.credor())));
        tabela.getColumns().add(coluna("Optante", np -> optante(np.classificacao())));
        tabela.getColumns().add(coluna("Situação", NpCatalogada::situacao));
        tabela.getColumns().add(coluna("Itens", np -> String.valueOf(np.itens())));
        tabela.getColumns().add(coluna("Nota de empenho", NpCatalogada::ne));
        tabela.getColumns().add(coluna("Lida em", np -> np.lidaEm() == null ? "" : DATA.format(np.lidaEm())));
        unidade.getItems().setAll(TODAS);
        unidade.setValue(TODAS);
        optante.getItems().setAll(TODAS, optante(ClassificacaoNp.OPTANTE), optante(ClassificacaoNp.NAO_OPTANTE),
                optante(ClassificacaoNp.SEM_MARCA));
        optante.setValue(TODAS);
        unidade.setOnAction(e -> filtrar());
        optante.setOnAction(e -> filtrar());
        totais.setWrapText(true);
        totais.getStyleClass().add("rotulo-campo");
        Label rotuloUnidade = new Label("Unidade");
        Label rotuloOptante = new Label("Optante");
        rotuloUnidade.getStyleClass().add("rotulo-campo");
        rotuloOptante.getStyleClass().add("rotulo-campo");
        HBox filtros = new HBox(10, rotuloUnidade, unidade, rotuloOptante, optante);
        filtros.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(filtros, tabela, totais);
    }

    /** Troca o conteúdo pelo catálogo lido do banco. {@code nomes}: UG → Matriz/Secundária. Na thread da tela. */
    void mostrar(List<NpCatalogada> catalogo, Map<String, String> nomes) {
        todas = List.copyOf(catalogo);
        nomePorUg = Map.copyOf(nomes);
        String escolhida = unidade.getValue();
        List<String> unidades = new ArrayList<>();
        unidades.add(TODAS);
        todas.stream().map(np -> nomeDaUnidade(np.ug())).distinct().forEach(unidades::add);
        unidade.getItems().setAll(unidades);
        unidade.setValue(unidades.contains(escolhida) ? escolhida : TODAS);
        filtrar();
        totais.setText(totais(todas));
    }

    /** Sem banco: a tabela fica vazia e diz por quê. */
    void semCatalogo(String motivo) {
        todas = List.of();
        linhas.clear();
        totais.setText(motivo);
    }

    TableView<NpCatalogada> tabela() {
        return tabela;
    }

    ComboBox<String> filtroUnidade() {
        return unidade;
    }

    ComboBox<String> filtroOptante() {
        return optante;
    }

    Label totais() {
        return totais;
    }

    private void filtrar() {
        String u = unidade.getValue() == null ? TODAS : unidade.getValue();
        String o = optante.getValue() == null ? TODAS : optante.getValue();
        linhas.setAll(todas.stream()
                .filter(np -> u.equals(TODAS) || u.equals(nomeDaUnidade(np.ug())))
                .filter(np -> o.equals(TODAS) || o.equals(optante(np.classificacao())))
                .toList());
    }

    private String totais(List<NpCatalogada> catalogo) {
        if (catalogo.isEmpty()) {
            return "O catálogo está vazio. Clique em Atualizar catálogo de NPs para lê-lo no SIAFI.";
        }
        Map<String, int[]> porUnidade = new LinkedHashMap<>();
        for (NpCatalogada np : catalogo) {
            int[] c = porUnidade.computeIfAbsent(nomeDaUnidade(np.ug()), k -> new int[3]);
            c[np.classificacao().ordinal()]++;
        }
        List<String> partes = new ArrayList<>();
        porUnidade.forEach((nome, c) -> partes.add(nome + ": " + (c[0] + c[1] + c[2]) + " nota(s) de pagamento ("
                + c[0] + " Optante, " + c[1] + " Não Optante, " + c[2] + " sem marca)"));
        return String.join(". ", partes) + ".";
    }

    private String nomeDaUnidade(String ug) {
        String nome = nomePorUg.get(ug);
        return nome == null ? "UG " + ug : nome + " (" + ug + ")";
    }

    /** O texto da coluna Optante: Sim, Não ou Sem marca. */
    static String optante(ClassificacaoNp c) {
        return switch (c) {
            case OPTANTE -> "Sim";
            case NAO_OPTANTE -> "Não";
            case SEM_MARCA -> "Sem marca";
        };
    }

    private static TableColumn<NpCatalogada, String> coluna(String titulo, Function<NpCatalogada, String> texto) {
        TableColumn<NpCatalogada, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(v -> new ReadOnlyStringWrapper(texto.apply(v.getValue())));
        return c;
    }

    private static String cnpjFormatado(String cnpj) {
        return cnpj == null ? "" : br.tesouraria.siafi.app.ui.CampoCnpj.formatar(cnpj);
    }
}
