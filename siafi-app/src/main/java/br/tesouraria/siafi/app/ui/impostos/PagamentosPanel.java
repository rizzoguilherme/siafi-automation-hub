package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Dicas;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.ImpostosController;

/**
 * Qual pagamento (qual DARF) do mês está em curso, o que já foi feito nos anteriores e o botão que abre outro. Sem lógica
 * de negócio: pergunta antes e delega ao controlador.
 */
public final class PagamentosPanel extends VBox {
    static final String TEXTO_NOVO = "Novo pagamento neste mês";
    static final String PERGUNTA_NOVO = "Use quando apareceu mais imposto para pagar no mesmo mês, depois de uma DARF já "
            + "feita. Os 4 cartões voltam ao começo, sem planilha e sem guia. O que já foi declarado e pago continua "
            + "anotado, para não repetir.";
    private final ImpostosController controlador;
    private final Label titulo = new Label();
    private final Label anteriores = new Label();
    private final Label aviso = new Label();
    private final Button novo = new Button(TEXTO_NOVO);
    private final Button voltar = new Button("Voltar ao pagamento anterior");
    private boolean perguntando;

    PagamentosPanel(ImpostosController controlador, Confirmador confirmador) {
        super(10);
        this.controlador = controlador;
        getStyleClass().add("cartao");
        titulo.getStyleClass().add("secao-titulo");
        anteriores.setWrapText(true);
        anteriores.getStyleClass().add("dica-cartao");
        aviso.setWrapText(true);
        aviso.getStyleClass().add("estado-parou");
        novo.getStyleClass().add("botao-secundario");
        voltar.getStyleClass().add("botao-secundario");
        Dicas.em(novo, "Para fazer mais de uma DARF no mesmo mês. Não mexe no SIAFI nem na Receita.");
        Dicas.em(voltar, "Desfaz o novo pagamento aberto por engano. Só aparece enquanto nada foi feito nele.");
        novo.setOnAction(e -> {
            if (perguntando) return;
            perguntando = true;
            confirmador.perguntar("Abrir outro pagamento neste mês?", PERGUNTA_NOVO, "Abrir novo pagamento", () -> {
                String recusa = controlador.novoPagamento();
                if (recusa != null) confirmador.avisar(TEXTO_NOVO, recusa);
                atualizar();
            }, () -> perguntando = false);
        });
        voltar.setOnAction(e -> {
            controlador.voltarAoPagamentoAnterior();
            atualizar();
        });
        getChildren().addAll(titulo, anteriores, aviso, new HBox(12, novo, voltar));
        atualizar();
    }

    public Button botaoNovo() { return novo; }

    public Button botaoVoltar() { return voltar; }

    public Label titulo() { return titulo; }

    public Label anteriores() { return anteriores; }

    public Label aviso() { return aviso; }

    /** Redesenha com o estado atual. Só na thread da interface. */
    public void atualizar() {
        EstadoImpostos estado = controlador.estado();
        String periodo = estado.dados().periodo();
        titulo.setText(estado.numeroPagamento() + "º pagamento de imposto" + (periodo.isEmpty() ? " do mês" : " de " + periodo));
        mostrar(anteriores, String.join("\n", estado.pagamentosAnteriores()));
        mostrar(aviso, estado.avisoDoRegistro());
        novo.setDisable(controlador.ocupado());
        boolean desfaz = controlador.podeVoltarAoPagamentoAnterior();
        voltar.setVisible(desfaz);
        voltar.setManaged(desfaz);
    }

    private static void mostrar(Label rotulo, String texto) {
        rotulo.setText(texto);
        rotulo.setVisible(!texto.isEmpty());
        rotulo.setManaged(!texto.isEmpty());
    }
}
