package br.tesouraria.siafi.app.ui.impostos;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.ImpostosController.ResultadoAplicar;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Topo da tela Impostos: escolhe a unidade (Matriz ou Secundária) e mostra o CNPJ, a UG e o período dela. Só
 * guarda os dados (nunca mexe no SIAFI). Enquanto alguma unidade executa, os campos e o Aplicar ficam travados,
 * mas o seletor não: ver os cartões da outra unidade não atrapalha ninguém.
 */
public final class UnidadePanel extends VBox {
    private final UnidadesImpostos unidades;
    private final DialogoFx dialogo;
    private final Consumer<Unidade> aoTrocar;
    private final Map<Unidade, ToggleButton> botoes = new EnumMap<>(Unidade.class);
    private final TextField cnpj = new TextField();
    private final TextField ug = new TextField();
    private final TextField periodo = new TextField();
    private final Button aplicar = new Button("Aplicar");
    private final Label mensagem = new Label();
    private final Label avisoUg = new Label();
    private final Label esperaOutra = new Label();
    private Unidade selecionada = Unidade.MATRIZ;
    // o usuário digitou e ainda não aplicou: o relógio da tela não pode pisar nisso (o foco não serve: sair para
    // outra janela, como o Chrome, tira o foco dos campos)
    private boolean editado;
    private boolean preenchendo;

    public UnidadePanel(UnidadesImpostos unidades, Consumer<Unidade> aoTrocar) {
        this(unidades, null, aoTrocar);
    }

    /** {@code dialogo} (pode ser nulo) diz se a outra unidade está esperando uma resposta do usuário. */
    public UnidadePanel(UnidadesImpostos unidades, DialogoFx dialogo, Consumer<Unidade> aoTrocar) {
        super(12);
        this.unidades = unidades;
        this.dialogo = dialogo;
        this.aoTrocar = aoTrocar;
        getStyleClass().add("cartao");

        Label titulo = new Label("Unidade");
        titulo.getStyleClass().add("secao-titulo");
        ToggleGroup grupo = new ToggleGroup();
        HBox seletor = new HBox(0);
        seletor.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        for (Unidade u : Unidade.values()) {
            ToggleButton b = new ToggleButton(u.rotulo());
            b.getStyleClass().add("seletor-unidade");
            b.setToggleGroup(grupo);
            b.setSelected(u == selecionada);
            b.setOnAction(e -> trocar(u));
            botoes.put(u, b);
            seletor.getChildren().add(b);
        }
        esperaOutra.getStyleClass().add("aviso-aba");
        HBox.setMargin(esperaOutra, new Insets(0, 0, 0, 12));
        esperaOutra.setVisible(false);
        esperaOutra.setManaged(false);
        seletor.getChildren().add(esperaOutra);
        // clicar no botão já escolhido não pode deixar o grupo sem seleção
        grupo.selectedToggleProperty().addListener((o, antigo, novo) -> {
            if (novo == null) botoes.get(selecionada).setSelected(true);
        });

        for (TextField campo : new TextField[] {cnpj, ug, periodo}) {
            campo.textProperty().addListener((o, antigo, novo) -> {
                if (!preenchendo) editado = true;
            });
        }
        br.tesouraria.siafi.app.ui.CampoCnpj.formatarSozinho(cnpj);
        cnpj.setPromptText("00.000.000/0000-00");
        ug.setPromptText("6 números");
        periodo.setPromptText("MM/AAAA");
        aplicar.getStyleClass().add("botao-secundario");
        aplicar.setOnAction(e -> aplicarDados());
        br.tesouraria.siafi.app.ui.tema.Dicas.em(aplicar, "Guarda o CNPJ, a UG e o período desta unidade. Não mexe no SIAFI.");
        VBox caixaCnpj = rotulado("CNPJ", cnpj);
        VBox caixaUg = rotulado("Unidade gestora", ug);
        VBox caixaPeriodo = rotulado("Período", periodo);
        HBox.setHgrow(caixaCnpj, javafx.scene.layout.Priority.ALWAYS);
        HBox.setHgrow(caixaUg, javafx.scene.layout.Priority.SOMETIMES);
        HBox.setHgrow(caixaPeriodo, javafx.scene.layout.Priority.SOMETIMES);
        aplicar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        // O Aplicar fica na linha dos campos, não na dos rótulos.
        HBox campos = new HBox(12, caixaCnpj, caixaUg, caixaPeriodo, aplicar);
        campos.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
        campos.setPadding(new Insets(0));

        mensagem.setWrapText(true);
        // sem mensagem, o rótulo não ocupa espaço no cartão
        mensagem.managedProperty().bind(mensagem.textProperty().isNotEmpty());
        mensagem.visibleProperty().bind(mensagem.managedProperty());
        avisoUg.setWrapText(true);

        getChildren().addAll(titulo, seletor, campos, avisoUg, mensagem);

        if (!unidades.avisos().isEmpty()) {
            mensagem.setText(String.join("\n", unidades.avisos()));
            mensagem.getStyleClass().add("estado-parou");
        }
        atualizar(true);
    }

    private static VBox rotulado(String nome, TextField campo) {
        Label rotulo = new Label(nome);
        rotulo.getStyleClass().add("rotulo-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        return new VBox(4, rotulo, campo);
    }

    public ToggleButton botaoUnidade(Unidade u) { return botoes.get(u); }

    public TextField campoCnpj() { return cnpj; }

    public TextField campoUg() { return ug; }

    public TextField campoPeriodo() { return periodo; }

    public Button aplicar() { return aplicar; }

    public Label mensagem() { return mensagem; }

    public Label avisoUg() { return avisoUg; }

    /** "✋ Matriz espera você": aparece ao lado do seletor quando a OUTRA unidade tem uma pergunta aberta. */
    public Label esperaOutra() { return esperaOutra; }

    public Unidade selecionada() { return selecionada; }

    private void trocar(Unidade u) {
        selecionada = u;
        botoes.get(u).setSelected(true);
        limparMensagem();
        atualizar(true);
        aoTrocar.accept(u);
    }

    private void aplicarDados() {
        limparMensagem();
        DadosUnidade dados;
        try {
            dados = DadosUnidade.validar(cnpj.getText(), ug.getText(), periodo.getText());
        } catch (IllegalArgumentException e) {
            mensagem.setText(e.getMessage());
            mensagem.getStyleClass().add("estado-parou");
            return;
        }
        ResultadoAplicar r = unidades.aplicar(selecionada, dados);
        if (!r.aplicado()) {
            mensagem.setText(r.aviso());
            mensagem.getStyleClass().add("estado-parou");
            return;
        }
        atualizar(true);
        mensagem.setText(r.aviso().isEmpty() ? "Dados da " + selecionada.rotulo() + " guardados." : r.aviso());
    }

    private void limparMensagem() {
        mensagem.setText("");
        mensagem.getStyleClass().remove("estado-parou");
    }

    /** Mostra os dados da unidade escolhida e trava campos e Aplicar durante uma execução (o seletor nunca trava). */
    public void atualizar() {
        atualizar(false);
    }

    private void atualizar(boolean forcar) {
        DadosUnidade d = unidades.controlador(selecionada).estado().dados();
        // o relógio da tela chama atualizar() a cada segundo: não pisa no que foi digitado e ainda não aplicado
        if (forcar || !editado) {
            preenchendo = true;
            try {
                cnpj.setText(d.cnpj());
                ug.setText(d.ug());
                periodo.setText(d.periodo());
            } finally {
                preenchendo = false;
            }
            editado = false;
        }
        atualizarEspera();
        boolean ocupado = unidades.ocupado();
        cnpj.setDisable(ocupado);
        ug.setDisable(ocupado);
        periodo.setDisable(ocupado);
        aplicar.setDisable(ocupado);
        // Sem UG é um cuidado (amarelo); com UG é só informação (azul).
        avisoUg.getStyleClass().removeAll("aviso-aba", "dica-origem");
        avisoUg.getStyleClass().add(d.ug().isEmpty() ? "aviso-aba" : "dica-origem");
        avisoUg.setText(d.ug().isEmpty()
                ? "Sem unidade gestora definida: confira à mão que o SIAFI está na UG de " + selecionada.rotulo()
                + " (ou defina a UG aqui para o app conferir e trocar)."
                : "O app confere a UG do SIAFI (UG " + d.ug() + ", " + selecionada.rotulo()
                + ") antes dos cartões 1 e 4 e só troca com a sua confirmação.");
    }

    private void atualizarEspera() {
        Unidade esperando = null;
        if (dialogo != null && dialogo.pedido().isPresent()) {
            for (Unidade u : Unidade.values()) {
                if (u != selecionada && unidades.controlador(u).emExecucao().isPresent()) esperando = u;
            }
        }
        esperaOutra.setText(esperando == null ? "" : "✋ " + esperando.rotulo() + " espera você");
        esperaOutra.setVisible(esperando != null);
        esperaOutra.setManaged(esperando != null);
    }
}
