package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.ui.AvisoDoResumo;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Etapa 3: o resumo do Conferir (só leitura). Enquanto a ferramenta lê o SIAFI, mostra a leitura linha a linha; quando
 * o resumo fica pronto, mostra primeiro uma faixa com a situação (tudo certo ou N avisos), depois cada aviso num
 * cartão, depois o pedido em grade. A leitura bruta fica recolhida no fim, para quem quiser conferir.
 */
public final class ConferirStep extends VBox {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Label faixa = new Label();
    private final TextArea texto = new TextArea();
    private final TitledPane detalhes = new TitledPane("Como a ferramenta leu o SIAFI", texto);
    private final VBox conteudo = new VBox(14);
    private final ScrollPane rolagem = new ScrollPane(conteudo);
    private final Label avisoOutroCredor = new Label(
            "Esta origem é de outro credor: a ferramenta vai parar no Pré-Doc para você corrigir o favorecido.");

    public ConferirStep() {
        super(14);
        getStyleClass().add("cartao");
        faixa.setWrapText(true);
        faixa.setMaxWidth(Double.MAX_VALUE);
        esconder(faixa);
        texto.setEditable(false);
        texto.setWrapText(true);
        texto.setPrefRowCount(10);
        texto.getStyleClass().add("detalhes");
        detalhes.setExpanded(true);
        detalhes.setAnimated(false);
        avisoOutroCredor.setWrapText(true);
        avisoOutroCredor.getStyleClass().add("aviso-aba");
        esconder(avisoOutroCredor);
        conteudo.setPadding(new Insets(0, 4, 0, 0));
        rolagem.setFitToWidth(true);
        rolagem.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rolagem.getStyleClass().add("rolagem");
        esconder(rolagem);
        VBox.setVgrow(rolagem, Priority.ALWAYS);
        getChildren().addAll(faixa, avisoOutroCredor, rolagem, detalhes);
    }

    /** Uma linha do que a ferramenta está lendo, mostrada na hora, antes de o resumo ficar pronto. */
    public void aoVivo(String linha) {
        if (texto.getText().isEmpty()) {
            definirFaixa("Lendo o SIAFI... Nada é escrito nesta etapa.", "faixa-neutra");
            detalhes.setExpanded(true);
        }
        texto.appendText(linha + "\n");
    }

    public void mostrar(Resumo resumo, List<String> leitura) {
        List<AvisoDoResumo> avisos = resumo.avisos().stream().map(AvisoDoResumo::de).toList();
        int total = avisos.size() + (resumo.outroCredor() ? 1 : 0);
        if (total == 0) {
            definirFaixa("Tudo certo para preencher. Confira o pedido abaixo e clique em Preencher.", "faixa-ok");
        } else {
            definirFaixa(total == 1 ? "1 aviso: leia antes de preencher."
                    : total + " avisos: leia antes de preencher.", "faixa-aviso");
        }
        conteudo.getChildren().clear();
        for (AvisoDoResumo aviso : avisos) {
            conteudo.getChildren().add(cartaoDeAviso(aviso));
        }
        conteudo.getChildren().add(pedido(resumo));
        mostrarNo(rolagem, true);
        texto.setText(leitura.isEmpty() ? "" : String.join("\n", leitura) + "\n");
        texto.positionCaret(0);
        detalhes.setExpanded(false);
        definirAviso(resumo.outroCredor());
    }

    public void limpar() {
        texto.clear();
        conteudo.getChildren().clear();
        mostrarNo(rolagem, false);
        esconder(faixa);
        detalhes.setExpanded(true);
        definirAviso(false);
    }

    public TextArea texto() {
        return texto;
    }

    public Label avisoOutroCredor() {
        return avisoOutroCredor;
    }

    public Label faixa() {
        return faixa;
    }

    public VBox conteudo() {
        return conteudo;
    }

    public TitledPane detalhes() {
        return detalhes;
    }

    // ---- montagem ------------------------------------------------------------------------------------------------

    private void definirFaixa(String mensagem, String estilo) {
        faixa.setText(mensagem);
        faixa.getStyleClass().removeAll("faixa-ok", "faixa-aviso", "faixa-neutra", "faixa-parou");
        faixa.getStyleClass().addAll("faixa", estilo);
        mostrarNo(faixa, true);
    }

    private static HBox cartaoDeAviso(AvisoDoResumo aviso) {
        Label selo = new Label("AVISO");
        selo.getStyleClass().addAll("selo", "selo-aviso");
        Label titulo = new Label(aviso.titulo());
        titulo.getStyleClass().add("titulo-aviso-cartao");
        Label corpo = new Label(aviso.texto());
        corpo.setWrapText(true);
        VBox texto = new VBox(3, titulo, corpo);
        HBox.setHgrow(texto, Priority.ALWAYS);
        HBox cartao = new HBox(12, selo, texto);
        cartao.setAlignment(Pos.TOP_LEFT);
        cartao.getStyleClass().add("cartao-aviso");
        return cartao;
    }

    private static VBox pedido(Resumo r) {
        DecimalFormat dinheiro = new DecimalFormat("#,##0.00",
                DecimalFormatSymbols.getInstance(new Locale("pt", "BR")));
        GridPane grade = new GridPane();
        grade.setHgap(16);
        grade.setVgap(8);
        ColumnConstraints rotulos = new ColumnConstraints(170);
        ColumnConstraints valores = new ColumnConstraints();
        valores.setHgrow(Priority.ALWAYS);
        grade.getColumnConstraints().addAll(rotulos, valores);
        List<String[]> dados = new java.util.ArrayList<>(List.of(
                new String[] {"Nota de empenho", r.pedido().ne().formatado()},
                new String[] {"Tipo de despesa", r.tipo() == null ? "não verificado"
                        : r.tipo() + " (situação " + r.tipo().situacao() + ")"},
                new String[] {"Documento hábil de origem", r.pedido().numeroDhOrigem() + (r.porCnpj() ? "  (achada pelo CNPJ)" : "  (informada)")
                        + (r.outroCredor() ? "  (nota de pagamento de outro credor)" : "")},
                new String[] {"Soma das notas fiscais", "R$ " + dinheiro.format(r.soma())},
                new String[] {"Vencimento", DATA.format(r.pedido().vencimento())},
                new String[] {"Ateste", DATA.format(r.pedido().ateste())},
                new String[] {"Número Doc. Origem", String.join("   ", r.numerosDocOrigem())},
                new String[] {"Observação", r.observacao()}));
        if (r.naoOptante()) {
            // Só no Não Optante: a dedução e o que sobra para o favorecido.
            dados.add(4, new String[] {"Valor da Receita", "R$ " + dinheiro.format(r.valorDaReceita())});
            dados.add(5, new String[] {"Valor líquido", "R$ " + dinheiro.format(r.liquido())});
        }
        for (int i = 0; i < dados.size(); i++) {
            Label rotulo = new Label(dados.get(i)[0]);
            rotulo.getStyleClass().add("rotulo-campo");
            Label valor = new Label(dados.get(i)[1]);
            valor.setWrapText(true);
            valor.getStyleClass().add("valor-dado");
            grade.add(rotulo, 0, i);
            grade.add(valor, 1, i);
        }
        Label titulo = new Label("Pedido");
        titulo.getStyleClass().add("secao-titulo");
        VBox caixa = new VBox(10, titulo, grade);
        caixa.getStyleClass().add("quadro");
        return caixa;
    }

    private void definirAviso(boolean visivel) {
        mostrarNo(avisoOutroCredor, visivel);
    }

    private static void esconder(javafx.scene.Node n) {
        mostrarNo(n, false);
    }

    private static void mostrarNo(javafx.scene.Node n, boolean visivel) {
        n.setVisible(visivel);
        n.setManaged(visivel);
    }
}
