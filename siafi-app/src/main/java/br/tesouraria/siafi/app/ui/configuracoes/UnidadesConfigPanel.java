package br.tesouraria.siafi.app.ui.configuracoes;

import br.tesouraria.siafi.app.ui.CampoCnpj;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.ImpostosController.ResultadoAplicar;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;
import java.util.EnumMap;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * O CNPJ e a UG da Matriz e da Secundária, cada uma com o seu Guardar. Valem para os Impostos e para o catálogo de
 * notas de pagamento. O período não muda aqui (é da tela Impostos). Só guarda os dados, nunca mexe no SIAFI.
 */
public final class UnidadesConfigPanel extends VBox {
    /** Os campos de uma unidade. */
    private final class Linha extends VBox {
        private final Unidade unidade;
        private final TextField cnpj = new TextField();
        private final TextField ug = new TextField();
        private final Button guardar = new Button("Guardar");
        private final Label mensagem = new Label();
        private boolean editado;
        private boolean preenchendo;

        Linha(Unidade unidade) {
            super(6);
            this.unidade = unidade;
            Label nome = new Label(unidade.rotulo());
            nome.getStyleClass().add("rotulo-campo");
            cnpj.setPromptText("CNPJ: 00.000.000/0000-00");
            cnpj.setAccessibleText("CNPJ da " + unidade.rotulo());
            ug.setPromptText("UG: 6 números");
            ug.setAccessibleText("Unidade gestora da " + unidade.rotulo());
            ug.setPrefColumnCount(10);
            CampoCnpj.formatarSozinho(cnpj);
            for (TextField campo : new TextField[] {cnpj, ug}) {
                campo.textProperty().addListener((o, antes, agora) -> {
                    if (!preenchendo) {
                        editado = true;
                    }
                });
            }
            guardar.getStyleClass().add("botao-secundario");
            guardar.setMinWidth(Region.USE_PREF_SIZE);
            guardar.setOnAction(e -> guardar());
            mensagem.setWrapText(true);
            mensagem.managedProperty().bind(mensagem.textProperty().isNotEmpty());
            mensagem.visibleProperty().bind(mensagem.managedProperty());
            HBox.setHgrow(cnpj, Priority.ALWAYS);
            HBox campos = new HBox(12, cnpj, ug, guardar);
            campos.setAlignment(Pos.CENTER_LEFT);
            getChildren().addAll(nome, campos, mensagem);
        }

        private void guardar() {
            String periodo = unidades.controlador(unidade).estado().dados().periodo();
            DadosUnidade dados;
            try {
                dados = DadosUnidade.validar(cnpj.getText(), ug.getText(), periodo);
            } catch (IllegalArgumentException e) {
                mostrar(e.getMessage(), true);
                return;
            }
            ResultadoAplicar r = unidades.ocupado()
                    ? new ResultadoAplicar(false, "Há uma execução em andamento; espere terminar para mudar a unidade.")
                    : unidades.aplicar(unidade, dados);
            if (!r.aplicado()) {
                mostrar(r.aviso(), true);
                return;
            }
            editado = false;
            preencher();
            mostrar(r.aviso().isEmpty() ? "Dados da " + unidade.rotulo() + " guardados."
                    : "Dados da " + unidade.rotulo() + " guardados. " + r.aviso(), false);
        }

        /** Mostra o que está guardado, sem pisar no que foi digitado e ainda não guardado. */
        private void preencher() {
            if (editado) {
                return;
            }
            DadosUnidade d = unidades.controlador(unidade).estado().dados();
            preenchendo = true;
            try {
                cnpj.setText(CampoCnpj.formatar(d.cnpj()));
                ug.setText(d.ug());
            } finally {
                preenchendo = false;
            }
        }

        private void mostrar(String texto, boolean erro) {
            mensagem.setText(texto);
            mensagem.getStyleClass().removeAll("estado-parou", "estado-ok");
            mensagem.getStyleClass().add(erro ? "estado-parou" : "estado-ok");
        }
    }

    private final UnidadesImpostos unidades;
    private final Map<Unidade, Linha> linhas = new EnumMap<>(Unidade.class);

    public UnidadesConfigPanel(UnidadesImpostos unidades) {
        super(12);
        this.unidades = unidades;
        getStyleClass().add("cartao");
        Label titulo = new Label("Unidades");
        titulo.getStyleClass().add("secao-titulo");
        Label nota = new Label("O CNPJ e a unidade gestora (UG) de cada unidade, usados nos Impostos e no catálogo de notas "
                + "de pagamento.");
        nota.setWrapText(true);
        nota.getStyleClass().add("rotulo-campo");
        getChildren().addAll(titulo, nota);
        if (!unidades.avisos().isEmpty()) {
            Label avisos = new Label(String.join("\n", unidades.avisos()));
            avisos.setWrapText(true);
            avisos.getStyleClass().add("aviso-aba");
            getChildren().add(avisos);
        }
        for (Unidade u : Unidade.values()) {
            Linha linha = new Linha(u);
            linhas.put(u, linha);
            getChildren().add(linha);
        }
        atualizar();
    }

    public void atualizar() {
        linhas.values().forEach(Linha::preencher);
    }

    public TextField campoCnpj(Unidade u) {
        return linhas.get(u).cnpj;
    }

    public TextField campoUg(Unidade u) {
        return linhas.get(u).ug;
    }

    public Button botaoGuardar(Unidade u) {
        return linhas.get(u).guardar;
    }

    public Label mensagem(Unidade u) {
        return linhas.get(u).mensagem;
    }
}
