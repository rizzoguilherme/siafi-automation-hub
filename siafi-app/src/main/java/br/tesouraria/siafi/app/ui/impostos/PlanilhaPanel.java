package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.TempoTexto;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos.AndamentoPlanilha;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Situacao;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * O andamento ao vivo da conferência da planilha: barra, frase da etapa, relógio de espera e a tabela das NPs
 * já lidas (divergências em destaque). Só lê o {@link EstadoImpostos}; não decide nada.
 */
public final class PlanilhaPanel extends VBox {
    static final int ESPERA_MINIMA_S = 10;

    private final EstadoImpostos estado;
    private final LongSupplier agoraMs;
    private final ProgressBar barra = new ProgressBar(0);
    private final Label rotuloEtapa = new Label();
    private final Label rotuloAvisos = new Label();
    private final Label contagem = new Label();
    private final TableView<NpLida> tabela = new TableView<>();
    private int linhasMostradas;

    public PlanilhaPanel(EstadoImpostos estado, LongSupplier agoraMs) {
        super(8);
        this.estado = estado;
        this.agoraMs = agoraMs;
        rotuloEtapa.setWrapText(true);
        rotuloAvisos.setWrapText(true);
        rotuloAvisos.setMaxWidth(Double.MAX_VALUE);
        rotuloAvisos.getStyleClass().add("estado-aviso");
        barra.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(barra, Priority.ALWAYS);
        HBox linhaBarra = new HBox(12, barra, contagem);
        linhaBarra.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        tabela.setPlaceholder(new Label("Nenhuma nota de pagamento lida ainda."));
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabela.setPrefHeight(230);
        tabela.setMinHeight(150);
        tabela.getColumns().add(coluna("Nota de pagamento", 165, l -> Integer.toString(l.np())));
        tabela.getColumns().add(coluna("Ano", 60, l -> Integer.toString(l.ano())));
        tabela.getColumns().add(coluna("Favorecido", 220, NpLida::favorecido));
        TableColumn<NpLida, String> valor = coluna("Valor", 110, l -> moeda(l.valorCentavos()));
        valor.setStyle("-fx-alignment: CENTER-RIGHT;");
        tabela.getColumns().add(valor);
        tabela.getColumns().add(coluna("Situação", 90, l -> textoDaSituacao(l.situacao())));
        tabela.getColumns().add(coluna("Motivo", 260, NpLida::motivo));
        tabela.setRowFactory(t -> new TableRow<>() {
            @Override protected void updateItem(NpLida item, boolean vazio) {
                super.updateItem(item, vazio);
                getStyleClass().remove("celula-diferente");
                if (!vazio && item != null && destacada(item)) getStyleClass().add("celula-diferente");
            }
        });
        getChildren().addAll(rotuloAvisos, rotuloEtapa, linhaBarra, tabela);
        atualizar();
    }

    public ProgressBar barra() { return barra; }

    public Label rotuloEtapa() { return rotuloEtapa; }

    /** Avisos pontuais da execução (progresso descartado, falha ao gravar): ficam até o cartão ser refeito. */
    public Label rotuloContagem() { return contagem; }

    public Label rotuloAvisos() { return rotuloAvisos; }

    public TableView<NpLida> tabela() { return tabela; }

    /** Quantas NPs o andamento desta execução já mostra. */
    int lidasNaMemoria() { return estado.andamentoPlanilha().lidas().size(); }

    /** Valor em centavos como moeda brasileira, sem o símbolo (1.234,56). */
    static String moeda(long centavos) {
        DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("pt", "BR")));
        return f.format(BigDecimal.valueOf(centavos, 2));
    }

    private static boolean destacada(NpLida l) {
        return l.situacao() != NpLida.Situacao.CONFERE;
    }

    private static String textoDaSituacao(NpLida.Situacao s) {
        return switch (s) {
            case CONFERE -> "Confere";
            case DIVERGE -> "Diverge";
            case OUTRO_ANO -> "Outro ano";
        };
    }

    private static TableColumn<NpLida, String> coluna(String titulo, double largura, Function<NpLida, String> texto) {
        TableColumn<NpLida, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(largura);
        c.setSortable(false);
        c.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyStringWrapper(texto.apply(d.getValue())));
        c.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean vazio) {
                super.updateItem(item, vazio);
                setText(vazio ? null : item);
                TableRow<?> linha = getTableRow();
                getStyleClass().remove("celula-diferente");
                if (!vazio && linha != null && linha.getItem() instanceof NpLida l && destacada(l)) {
                    getStyleClass().add("celula-diferente");
                }
            }
        });
        return c;
    }

    /** Lê o andamento e redesenha. Só na thread da interface. */
    public void atualizar() {
        AndamentoPlanilha a = estado.andamentoPlanilha();
        List<NpLida> lidas = a.lidas();
        boolean temAlgo = !a.etapa().isBlank() || a.total() > 0 || !lidas.isEmpty() || !a.avisos().isEmpty();
        setVisible(temAlgo);
        setManaged(temAlgo);

        boolean haAvisos = !a.avisos().isEmpty();
        rotuloAvisos.setText(String.join("\n", a.avisos()));
        rotuloAvisos.setVisible(haAvisos);
        rotuloAvisos.setManaged(haAvisos);

        barra.setProgress(a.total() > 0 ? Math.min(1.0, (double) lidas.size() / a.total()) : 0);
        String ritmo = "";
        if (a.total() > 0 && a.lidasNaExecucao() > 0) {
            long media = a.somaMs() / a.lidasNaExecucao();
            long faltam = Math.max(0, a.total() - lidas.size()) * media;
            ritmo = " · média " + TempoTexto.duracao(media) + " por nota"
                    + (faltam > 0 ? " · faltam " + TempoTexto.estimativa(faltam) : "");
        }
        contagem.setText(a.total() > 0 ? lidas.size() + " de " + a.total() + " notas de pagamento" + ritmo : "");

        String etapa = a.etapa();
        if (estado.situacao(Fase.PLANILHA) == Situacao.EM_ANDAMENTO && a.ultimoEventoMs() > 0) {
            long espera = (agoraMs.getAsLong() - a.ultimoEventoMs()) / 1000;
            if (espera >= ESPERA_MINIMA_S) etapa += " (aguardando o SIAFI há " + espera + " s)";
        }
        rotuloEtapa.setText(etapa);

        if (lidas.size() != linhasMostradas || tabela.getItems().size() != lidas.size()) {
            tabela.getItems().setAll(lidas);
            linhasMostradas = lidas.size();
            if (!lidas.isEmpty()) tabela.scrollTo(lidas.size() - 1);
        }
    }
}
