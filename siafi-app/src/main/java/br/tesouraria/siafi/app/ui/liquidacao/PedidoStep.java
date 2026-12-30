package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.app.ui.tema.Dicas;
import javafx.beans.Observable;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Etapa 2: os dados da DH e a tabela de NFs. Sem regra de negócio: só repassa os textos a EntradaDh.deTextos. */
public final class PedidoStep extends VBox {
    /** Uma linha da tabela de NFs. */
    public static final class LinhaNf {
        private final StringProperty nf = new SimpleStringProperty("");
        private final StringProperty emissao = new SimpleStringProperty("");
        private final StringProperty valor = new SimpleStringProperty("");

        public StringProperty nf() { return nf; }
        public StringProperty emissao() { return emissao; }
        public StringProperty valor() { return valor; }
    }

    private static final java.util.function.UnaryOperator<String> MASCARA_DATA = br.tesouraria.siafi.core.texto.Mascaras::data;
    private static final java.util.function.UnaryOperator<String> MASCARA_VALOR = br.tesouraria.siafi.core.texto.Mascaras::valor;

    private final Map<String, TextField> campos = new LinkedHashMap<>();
    private final CheckBox naoOptante = new CheckBox("Não Optante");
    private final javafx.scene.control.ComboBox<String> comboPercentual = new javafx.scene.control.ComboBox<>();
    /** Os três campos da dedução: visíveis só com a caixa marcada, e limpos ao desmarcar. */
    private final HBox blocoNaoOptante = new HBox(16);
    private final ObservableList<LinhaNf> linhas = FXCollections.observableArrayList(
            l -> new Observable[] {l.nf, l.emissao, l.valor});
    private final TableView<LinhaNf> tabela = new TableView<>(linhas);
    private final Button adicionar = new Button("Adicionar nota fiscal");
    private final Button remover = new Button("Remover nota fiscal");
    /**
     * Divisão do valor entre subelementos e NEs. Reaproveita {@link LinhaNf}: {@code nf} é a NE (vazia = a do pedido),
     * {@code emissao} é o subelemento e {@code valor} é o valor da linha.
     */
    private final CheckBox dividir = new CheckBox("Dividir o valor entre subelementos ou NEs");
    private final ObservableList<LinhaNf> divisao = FXCollections.observableArrayList(
            l -> new Observable[] {l.nf, l.emissao, l.valor});
    private final TableView<LinhaNf> tabelaDivisao = new TableView<>(divisao);
    private final Button adicionarLinhaDivisao = new Button("Adicionar linha");
    private final Button removerLinhaDivisao = new Button("Remover linha");
    private final VBox blocoDivisao = new VBox(8);
    private final Label mensagem = new Label(" ");
    private final Label dicaNe = new Label();
    private final Label avisoAno = new Label();
    private java.util.function.Supplier<java.time.LocalDate> hoje = java.time.LocalDate::now;
    private final VBox dicaOrigem = new VBox(6);
    private final Label tituloDicaOrigem = new Label("NPs já feitas para este CNPJ (escolha uma para usar como origem):");
    private final Label notaDicaOrigem = new Label(
            "O Conferir confere a regra de origem da NP escolhida. \"Realizada no SIAFI\" = a varredura do CONDH já a viu "
                    + "nesse estado; a que ainda não foi vista pode não servir como origem.");
    private final List<Label> textosDicaOrigem = new ArrayList<>();
    private final List<Button> botoesUsarOrigem = new ArrayList<>();
    private final List<HBox> linhasDicaOrigem = new ArrayList<>();
    private List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origensSugeridas = List.of();
    private String neDaSugestao = "";
    private String cnpjDaSugestao = "";
    private CelulaNf celulaAtiva;

    public PedidoStep() {
        super(14);
        getStyleClass().add("cartao");
        GridPane grade = new GridPane();
        grade.setHgap(20);
        grade.setVgap(10);
        ColumnConstraints metade = new ColumnConstraints();
        metade.setPercentWidth(50);
        grade.getColumnConstraints().addAll(metade, metade);
        // Rótulos curtos: o formato aparece em cinza dentro do campo vazio e a explicação, na dica do mouse.
        // Sem campo de subelemento: ele sempre vem da nota de empenho (CONNE) e é conferido lá.
        campo(grade, 0, 0, "ne", "Nota de empenho", "333 ou " + anoAtual() + "NE000333");
        campo(grade, 1, 0, "dhOrigem", "Documento hábil de origem", "vazio: busca pelo CNPJ");
        campo(grade, 0, 1, "cnpj", "CPF ou CNPJ do credor", "CPF ou 00.000.000/0000-00");
        campo(grade, 1, 1, "apelido", "Apelido", "ex.: DINO-TRANSP");
        campo(grade, 0, 2, "vencimento", "Vencimento", "vazio: sugerido");
        campo(grade, 1, 2, "ateste", "Ateste", "dd/mm/aaaa (ou aa)");
        campo(grade, 0, 3, "ug", "Unidade gestora da nota", "vazio: a atual do SIAFI");
        br.tesouraria.siafi.app.ui.CampoCnpj.formatarSozinho(campos.get("cnpj"));
        br.tesouraria.siafi.app.ui.CampoMascara.data(campos.get("vencimento"));
        br.tesouraria.siafi.app.ui.CampoMascara.data(campos.get("ateste"));
        dicasDosCampos();
        naoOptante.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        grade.add(naoOptante, 1, 3);
        GridPane.setValignment(naoOptante, javafx.geometry.VPos.BOTTOM);
        campoPercentual();
        campoDoBloco("codigo", "Código de recolhimento", "vazio: o da NP de origem",
                "Código de recolhimento da dedução, com 4 dígitos (ex.: 6147). Vazio: vale o da NP de origem, só se ela for"
                        + " do mesmo CNPJ.");
        campoDoBloco("natureza", "Natureza do rendimento", "vazio: a da NP de origem",
                "Natureza do rendimento da dedução, com 5 dígitos (ex.: 17001). Vazia: vale a da NP de origem, só se ela for"
                        + " do mesmo CNPJ.");
        campoDoBloco("vencDeducao", "Vencimento da dedução", "vazio: dia 20 do mês seguinte",
                "Data de vencimento da dedução (dd/mm/aaaa). Vazio: dia 20 do mês seguinte à emissão, ou o próximo dia útil.");
        campoDoBloco("pagDeducao", "Pagamento da dedução", "vazio: igual ao vencimento",
                "Data de pagamento da dedução (dd/mm/aaaa). Vazio: a mesma do vencimento da dedução.");
        blocoNaoOptante.setPadding(new Insets(0, 0, 0, 0));
        grade.add(blocoNaoOptante, 0, 4, 2, 1);
        blocoNaoOptante.setVisible(false);
        blocoNaoOptante.setManaged(false);
        naoOptante.selectedProperty().addListener((o, antes, marcada) -> {
            blocoNaoOptante.setVisible(marcada);
            blocoNaoOptante.setManaged(marcada);
            if (!marcada) {
                for (String chave : new String[] {"percentual", "codigo", "natureza", "vencDeducao", "pagDeducao"}) {
                    campos.get(chave).clear();
                }
            }
        });

        tabela.setEditable(true);
        tabela.setPrefHeight(150);
        tabela.setPlaceholder(new Label("Nenhuma nota fiscal"));
        tabela.getColumns().add(coluna("Nota fiscal", l -> l.nf, t -> t));
        tabela.getColumns().add(coluna("Emissão", l -> l.emissao, MASCARA_DATA));
        tabela.getColumns().add(coluna("Valor (R$)", l -> l.valor, MASCARA_VALOR));
        tabela.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        reiniciarLinhas();

        Dicas.em(adicionar, "Uma linha por nota fiscal. Cada uma vira uma linha em Dados de Documentos de Origem.");
        Dicas.em(remover, "Tira a nota fiscal selecionada na tabela.");
        adicionar.getStyleClass().add("botao-secundario");
        remover.getStyleClass().add("botao-secundario");
        adicionar.setOnAction(e -> linhas.add(new LinhaNf()));
        remover.setOnAction(e -> {
            LinhaNf selecionada = tabela.getSelectionModel().getSelectedItem();
            if (selecionada != null) {
                linhas.remove(selecionada);
            }
        });
        montarDivisao();
        mensagem.setWrapText(true);
        dicaNe.setWrapText(true);
        dicaNe.getStyleClass().add("rotulo-campo");
        dicaNe.setVisible(false);
        dicaNe.setManaged(false);
        avisoAno.setWrapText(true);
        avisoAno.getStyleClass().add("rotulo-campo");
        atualizarAvisoAno();
        campos.get("ne").textProperty().addListener((o, antes, agora) -> atualizarAvisoAno());
        tituloDicaOrigem.getStyleClass().add("valor-dado");
        notaDicaOrigem.getStyleClass().add("rotulo-campo");
        notaDicaOrigem.setWrapText(true);
        dicaOrigem.getChildren().add(tituloDicaOrigem);
        for (int i = 0; i < br.tesouraria.siafi.dh.dados.SugestoesDeOrigem.MAXIMO; i++) {
            Label texto = new Label();
            texto.getStyleClass().add("valor-dado");
            texto.setWrapText(true);
            texto.setMinWidth(0);
            HBox.setHgrow(texto, Priority.ALWAYS);
            Button usar = new Button("Usar");
            Dicas.em(usar, "Copia este número para o campo Documento hábil de origem.");
            usar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            usar.getStyleClass().add("botao-secundario");
            int indice = i;
            usar.setOnAction(e -> {
                if (indice < origensSugeridas.size()) {
                    var escolhida = origensSugeridas.get(indice);
                    campos.get("dhOrigem").setText(escolhida.np());
                    sugerirDeducaoDaOrigem(escolhida);
                }
            });
            HBox linha = new HBox(12, texto, usar);
            linha.setAlignment(Pos.CENTER_LEFT);
            textosDicaOrigem.add(texto);
            botoesUsarOrigem.add(usar);
            linhasDicaOrigem.add(linha);
            dicaOrigem.getChildren().add(linha);
        }
        dicaOrigem.getChildren().add(notaDicaOrigem);
        dicaOrigem.getStyleClass().add("dica-origem");
        dicaOrigem.setVisible(false);
        dicaOrigem.setManaged(false);
        for (String chave : new String[] {"ne", "cnpj", "dhOrigem"}) {
            campos.get(chave).textProperty().addListener((o, antes, agora) -> atualizarDicaOrigem());
        }
        VBox.setVgrow(tabela, Priority.SOMETIMES);
        getChildren().addAll(grade, avisoAno, dicaNe, dicaOrigem, tabela, new HBox(12, adicionar, remover), dividir, blocoDivisao,
                mensagem);
        setPadding(new Insets(20));
    }

    /**
     * Não Optante: o Código DARF e a Natureza que o catálogo leu na NP escolhida entram no Pedido só se o campo está vazio
     * (o que o usuário já digitou fica). Continuam editáveis; vazio, no Preencher, vale o da NP de origem.
     */
    private void sugerirDeducaoDaOrigem(br.tesouraria.siafi.dh.dados.OrigemSugerida origem) {
        if (!naoOptante.isSelected()) {
            return;
        }
        if (texto("codigo").isBlank() && !origem.codigoDarf().isBlank()) {
            campos.get("codigo").setText(origem.codigoDarf());
        }
        if (texto("natureza").isBlank() && !origem.naturezaRendimento().isBlank()) {
            campos.get("natureza").setText(origem.naturezaRendimento());
        }
    }

    /** A tabela da divisão do valor: escondida até a caixa ser marcada (ou o Conferir pedir a divisão). */
    private void montarDivisao() {
        tabelaDivisao.setEditable(true);
        tabelaDivisao.setPrefHeight(120);
        tabelaDivisao.setPlaceholder(new Label("Nenhuma linha"));
        tabelaDivisao.getColumns().add(coluna("NE (vazia: a do pedido)", l -> l.nf, t -> t));
        tabelaDivisao.getColumns().add(coluna("Subelemento", l -> l.emissao, t -> t));
        tabelaDivisao.getColumns().add(coluna("Valor (R$)", l -> l.valor, MASCARA_VALOR));
        tabelaDivisao.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        adicionarLinhaDivisao.getStyleClass().add("botao-secundario");
        removerLinhaDivisao.getStyleClass().add("botao-secundario");
        adicionarLinhaDivisao.setOnAction(e -> divisao.add(new LinhaNf()));
        removerLinhaDivisao.setOnAction(e -> {
            LinhaNf selecionada = tabelaDivisao.getSelectionModel().getSelectedItem();
            if (selecionada != null) {
                divisao.remove(selecionada);
            }
        });
        Label explicacao = new Label("Uma linha para cada subelemento (ou NE) do Principal Com Orçamento. A primeira linha é a "
                + "da NE do pedido; a soma dos valores tem que ser a soma das NFs.");
        explicacao.setWrapText(true);
        explicacao.getStyleClass().add("rotulo-campo");
        blocoDivisao.getChildren().addAll(explicacao, tabelaDivisao, new HBox(12, adicionarLinhaDivisao, removerLinhaDivisao));
        blocoDivisao.setVisible(false);
        blocoDivisao.setManaged(false);
        Dicas.em(dividir, "Marque quando a NE tem mais de um subelemento, ou quando parte do valor é de outra NE. Se a NE tiver"
                + " vários subelementos, o Conferir abre esta tabela sozinho.");
        dividir.selectedProperty().addListener((o, antes, marcada) -> {
            blocoDivisao.setVisible(marcada);
            blocoDivisao.setManaged(marcada);
            if (marcada && divisao.isEmpty()) {
                divisao.addAll(new LinhaNf(), new LinhaNf());
            } else if (!marcada) {
                divisao.clear();
            }
        });
    }

    /**
     * O Conferir leu uma NE com vários subelementos: abre a divisão com uma linha por subelemento, com o Valor a Liquidar de
     * cada um como ponto de partida. O usuário ajusta os valores e confere de novo.
     */
    public void preencherDivisao(String neFormatada, List<String[]> subelementos) {
        dividir.setSelected(true);
        divisao.clear();
        for (String[] s : subelementos) {
            LinhaNf linha = new LinhaNf();
            linha.nf.set(neFormatada);
            linha.emissao.set(s[0]);
            linha.valor.set(s[1]);
            divisao.add(linha);
        }
    }

    public boolean dividindo() {
        return dividir.isSelected();
    }

    public ObservableList<LinhaNf> linhasDivisao() {
        return divisao;
    }

    public CheckBox caixaDividir() {
        return dividir;
    }

    private void dicasDosCampos() {
        Dicas.em(campos.get("ne"), "A ferramenta completa o ano e os zeros: 333 vira " + anoAtual() + "NE000333. "
                + "Nota de outro ano: digite com o ano na frente.");
        Dicas.em(campos.get("dhOrigem"), "O documento hábil que será copiado no incdh. Vazio: a ferramenta procura o "
                + "desta nota de empenho no CONDH e, sem ele, a nota de pagamento Optante do mesmo CNPJ.");
        Dicas.em(campos.get("cnpj"), "CPF ou CNPJ do favorecido. Para uma nota de empenho já usada antes, aparece sozinho.");
        Dicas.em(campos.get("apelido"), "Entra no número da nota fiscal (NF.número.APELIDO). Maiúsculas, sem acento, palavras "
                + "separadas por traço: DINO-TRANSP.");
        Dicas.em(campos.get("vencimento"), "Vazio: emissão contábil + 7 dias, passando para o próximo dia útil se cair "
                + "em fim de semana ou feriado.");
        Dicas.em(campos.get("ateste"), "Data da assinatura do Comandante na nota fiscal.");
        Dicas.em(campos.get("ug"), "Só quando a nota é de outra unidade gestora (UG, 6 números). Vazio: usa a UG em que o SIAFI está.");
        Dicas.em(tabela, "Uma nota fiscal por linha. Digite só números: as barras, a vírgula e os pontos entram sozinhos (151226 vira 15/12/2026; 307540 vira 3.075,40).");
    }

    private void campo(GridPane grade, int coluna, int linha, String chave, String rotulo, String exemplo) {
        TextField campo = new TextField();
        campo.setPromptText(exemplo);
        campos.put(chave, campo);
        Label r = new Label(rotulo);
        r.getStyleClass().add("rotulo-campo");
        VBox caixa = new VBox(4, r, campo);
        grade.add(caixa, coluna, linha);
    }

    /**
     * O percentual da dedução é escolhido numa lista fechada (cada item mostra os tributos que o compõem), sem digitar. O
     * texto do campo "percentual" continua sendo o valor do formulário (e o que a captura e a leitura da entrada usam); a
     * lista só o escolhe, e mudar o texto escolhe o item.
     */
    private void campoPercentual() {
        TextField valor = new TextField();
        campos.put("percentual", valor);
        comboPercentual.setItems(javafx.collections.FXCollections.observableArrayList(
                br.tesouraria.siafi.dh.deducao.TributosDeducao.percentuaisAceitos()));
        comboPercentual.setPromptText("Escolha o percentual");
        comboPercentual.setMaxWidth(Double.MAX_VALUE);
        comboPercentual.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(String percentual) {
                return percentual == null ? "" : br.tesouraria.siafi.dh.deducao.TributosDeducao.descricao(percentual);
            }

            @Override
            public String fromString(String texto) {
                return null;
            }
        });
        Dicas.em(comboPercentual, "Percentual da dedução, como no SIAFI. A lista mostra os tributos de cada um.");
        comboPercentual.valueProperty().addListener((o, antes, agora) -> {
            String novo = agora == null ? "" : agora;
            if (!novo.equals(valor.getText())) {
                valor.setText(novo);
            }
        });
        valor.textProperty().addListener((o, antes, agora) -> {
            String canonico = br.tesouraria.siafi.dh.deducao.TributosDeducao.canonico(agora).orElse(null);
            if (!java.util.Objects.equals(canonico, comboPercentual.getValue())) {
                comboPercentual.setValue(canonico);
            }
        });
        Label r = new Label("Percentual (%)");
        r.getStyleClass().add("rotulo-campo");
        VBox caixa = new VBox(4, r, comboPercentual);
        HBox.setHgrow(caixa, Priority.ALWAYS);
        blocoNaoOptante.getChildren().add(caixa);
    }

    /** Um dos três campos da dedução: entra no bloco Não Optante e no mapa de campos, como os demais. */
    private void campoDoBloco(String chave, String rotulo, String exemplo, String dica) {
        TextField campo = new TextField();
        campo.setPromptText(exemplo);
        Dicas.em(campo, dica);
        campos.put(chave, campo);
        Label r = new Label(rotulo);
        r.getStyleClass().add("rotulo-campo");
        VBox caixa = new VBox(4, r, campo);
        HBox.setHgrow(caixa, Priority.ALWAYS);
        blocoNaoOptante.getChildren().add(caixa);
    }

    private TableColumn<LinhaNf, String> coluna(String titulo, java.util.function.Function<LinhaNf, StringProperty> prop,
                                                java.util.function.UnaryOperator<String> mascara) {
        TableColumn<LinhaNf, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> prop.apply(d.getValue()));
        c.setCellFactory(col -> new CelulaNf(mascara));
        c.setSortable(false);
        return c;
    }

    /** Célula que grava o que foi digitado ao sair dela, e que a etapa consegue fechar à força (confirmarEdicao). */
    private final class CelulaNf extends TableCell<LinhaNf, String> {
        private TextField editor;
        private final java.util.function.UnaryOperator<String> mascara;

        CelulaNf(java.util.function.UnaryOperator<String> mascara) {
            this.mascara = mascara;
        }

        @Override
        public void startEdit() {
            super.startEdit();
            if (!isEditing()) {
                return;
            }
            editor = new TextField(getItem());
            if (mascara == MASCARA_DATA) {
                br.tesouraria.siafi.app.ui.CampoMascara.aoVivo(editor, br.tesouraria.siafi.core.texto.Mascaras::dataAoDigitar);
            } else if (mascara == MASCARA_VALOR) {
                br.tesouraria.siafi.app.ui.CampoMascara.aoVivo(editor, (antes, agora) -> br.tesouraria.siafi.core.texto.Mascaras.valorAoDigitar(agora));
            }
            editor.setOnAction(e -> commitEdit(mascara.apply(editor.getText())));
            editor.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ESCAPE) {
                    cancelEdit();
                }
            });
            editor.focusedProperty().addListener((o, antes, agora) -> {
                if (!agora && isEditing()) {
                    commitEdit(mascara.apply(editor.getText()));
                }
            });
            setText(null);
            setGraphic(editor);
            celulaAtiva = this;
            editor.requestFocus();
        }

        @Override
        public void cancelEdit() {
            super.cancelEdit();
            setText(getItem());
            setGraphic(null);
            celulaAtiva = null;
        }

        @Override
        public void commitEdit(String valor) {
            super.commitEdit(valor);
            setText(valor);
            setGraphic(null);
            celulaAtiva = null;
        }

        @Override
        protected void updateItem(String item, boolean vazio) {
            super.updateItem(item, vazio);
            if (isEditing()) {
                return;
            }
            setText(vazio ? null : item);
            setGraphic(null);
        }

        String mascaraDoTexto(String texto) {
            return mascara.apply(texto == null ? "" : texto);
        }

        String textoDoEditor() {
            return editor == null ? getItem() : editor.getText();
        }
    }

    /** Lê o formulário. Lança IllegalArgumentException com a mensagem para o usuário. */
    public EntradaDh lerEntrada() {
        confirmarEdicao();
        List<String[]> lista = new ArrayList<>();
        for (LinhaNf l : linhas) {
            lista.add(new String[] {l.nf.get(), l.emissao.get(), l.valor.get()});
        }
        // Optante: os três textos da dedução vão vazios (deducao nulo). Só o Não Optante os leva adiante.
        boolean nao = naoOptante();
        return EntradaDh.deTextos(texto("ne"), texto("dhOrigem"), texto("cnpj"), texto("apelido"),
                "", texto("vencimento"), texto("ateste"), lista, texto("ug"),
                nao ? percentual() : "", nao ? codigoRecolhimento() : "", nao ? naturezaRendimento() : "",
                nao ? texto("vencDeducao") : "", nao ? texto("pagDeducao") : "", textosDaDivisao());
    }

    /** As linhas da divisão como textos {NE, subelemento, valor}; vazio se a caixa não está marcada. */
    private List<String[]> textosDaDivisao() {
        List<String[]> lista = new ArrayList<>();
        if (dividir.isSelected()) {
            for (LinhaNf l : divisao) {
                lista.add(new String[] {l.nf.get(), l.emissao.get(), l.valor.get()});
            }
        }
        return lista;
    }

    private String texto(String chave) {
        return campos.get(chave).getText();
    }

    /** Grava a célula da tabela que ainda está em edição (sem isso o modelo não mudou e o resumo continuaria valendo). */
    public void confirmarEdicao() {
        CelulaNf ativa = celulaAtiva;
        if (ativa != null && ativa.isEditing()) {
            ativa.commitEdit(ativa.mascaraDoTexto(ativa.textoDoEditor()));
        }
    }

    public boolean naoOptante() {
        return naoOptante.isSelected();
    }

    public String percentual() {
        return texto("percentual");
    }

    public String codigoRecolhimento() {
        return texto("codigo");
    }

    public String naturezaRendimento() {
        return texto("natureza");
    }

    /** A lista de percentuais da dedução (para os testes). */
    public javafx.scene.control.ComboBox<String> comboPercentual() {
        return comboPercentual;
    }

    public HBox blocoNaoOptante() {
        return blocoNaoOptante;
    }

    public void editavel(boolean sim) {
        campos.values().forEach(c -> c.setEditable(sim));
        comboPercentual.setDisable(!sim);
        tabela.setEditable(sim);
        tabelaDivisao.setEditable(sim);
        dividir.setDisable(!sim);
        adicionarLinhaDivisao.setDisable(!sim);
        removerLinhaDivisao.setDisable(!sim);
        naoOptante.setDisable(!sim);
        adicionar.setDisable(!sim);
        remover.setDisable(!sim);
        botoesUsarOrigem.forEach(b -> b.setDisable(!sim));
    }

    public void limpar() {
        campos.values().forEach(c -> c.setText(""));
        naoOptante.setSelected(false);
        dividir.setSelected(false);
        reiniciarLinhas();
    }

    /** Qualquer mudança no formulário: campos, tabela (inclusive célula gravada) e a caixa Não Optante. */
    public void aoMudar(Runnable acao) {
        campos.values().forEach(c -> c.textProperty().addListener((o, a, b) -> acao.run()));
        linhas.addListener((javafx.collections.ListChangeListener<LinhaNf>) c -> acao.run());
        divisao.addListener((javafx.collections.ListChangeListener<LinhaNf>) c -> acao.run());
        dividir.selectedProperty().addListener((o, a, b) -> acao.run());
        naoOptante.selectedProperty().addListener((o, a, b) -> acao.run());
    }

    private static String soDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    /** Chama a ação quando o campo do CNPJ passa a ter 11 (CPF) ou 14 (CNPJ) dígitos (com ou sem pontuação). */
    public void aoCompletarCnpj(java.util.function.Consumer<String> acao) {
        campos.get("cnpj").textProperty().addListener((o, antes, agora) -> {
            String digitos = soDigitos(agora);
            if ((digitos.length() == 11 || digitos.length() == 14) && !digitos.equals(soDigitos(antes))) {
                acao.accept(digitos);
            }
        });
    }

    /** Chama a ação a cada mudança do campo da NE, com o texto digitado. */
    public void aoDigitarNe(java.util.function.Consumer<String> acao) {
        campos.get("ne").textProperty().addListener((o, antes, agora) -> acao.accept(agora));
    }

    /** Mostra a dica só se a NE que o campo tem agora é a mesma da resposta; texto vazio esconde. */
    public void mostrarNeLembrada(String neFormatada, String texto) {
        boolean mostrar = texto != null && !texto.isBlank() && neFormatada != null
                && br.tesouraria.siafi.core.texto.NumeroNE.interpretar(texto("ne"), anoAtual())
                        .map(br.tesouraria.siafi.core.texto.NumeroNE::formatado).filter(neFormatada::equals).isPresent();
        dicaNe.setText(mostrar ? texto : "");
        dicaNe.setVisible(mostrar);
        dicaNe.setManaged(mostrar);
    }

    /**
     * As NPs já feitas do mesmo CNPJ que os dados locais conhecem (até 3, cada uma com tipo e origem, e o botão "Usar"). A
     * dica só aparece se a NE e o CNPJ do campo ainda são os da resposta; a NP que o campo da DH de origem já tem não é
     * oferecida de novo. Lista vazia esconde.
     */
    public void sugerirOrigens(String neFormatada, String cnpj, List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origens) {
        origensSugeridas = origens == null ? List.of() : List.copyOf(origens);
        neDaSugestao = neFormatada == null ? "" : neFormatada;
        cnpjDaSugestao = cnpj == null ? "" : cnpj;
        atualizarDicaOrigem();
    }

    /** Uma NP só, sem tipo nem origem (atalho para quem só sabe o número). */
    public void sugerirOrigem(String neFormatada, String cnpj, String np) {
        String limpa = np == null ? "" : np.strip();
        sugerirOrigens(neFormatada, cnpj, limpa.isEmpty() ? List.of() : List.of(new br.tesouraria.siafi.dh.dados.OrigemSugerida(
                limpa, null, br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte.FEITA_PELA_FERRAMENTA, false, false)));
    }

    private void atualizarDicaOrigem() {
        String neDoCampo = br.tesouraria.siafi.core.texto.NumeroNE.interpretar(texto("ne"), anoAtual())
                .map(br.tesouraria.siafi.core.texto.NumeroNE::formatado).orElse("");
        boolean valeAindaAResposta = neDoCampo.equals(neDaSugestao) && soDigitos(texto("cnpj")).equals(cnpjDaSugestao);
        String noCampo = texto("dhOrigem").strip();
        int mostradas = 0;
        for (int i = 0; i < linhasDicaOrigem.size(); i++) {
            boolean mostrar = valeAindaAResposta && i < origensSugeridas.size() && !origensSugeridas.get(i).np().equals(noCampo);
            if (mostrar) {
                textosDicaOrigem.get(i).setText(origensSugeridas.get(i).descricao());
                mostradas++;
            }
            linhasDicaOrigem.get(i).setVisible(mostrar);
            linhasDicaOrigem.get(i).setManaged(mostrar);
        }
        dicaOrigem.setVisible(mostradas > 0);
        dicaOrigem.setManaged(mostradas > 0);
    }

    /** Chama a ação a cada mudança do campo do CNPJ, com os dígitos que ele tem agora. */
    public void aoDigitarCnpj(java.util.function.Consumer<String> acao) {
        campos.get("cnpj").textProperty().addListener((o, antes, agora) -> {
            // a formatação sozinha (pontos e barra) não muda o CNPJ: só avisa quando os números mudam
            if (!soDigitos(agora).equals(soDigitos(antes))) acao.accept(soDigitos(agora));
        });
    }

    public VBox dicaOrigem() {
        return dicaOrigem;
    }

    /** O botão "Usar" da primeira NP oferecida. */
    public Button botaoUsarOrigem() {
        return botoesUsarOrigem.get(0);
    }

    private int anoAtual() {
        return hoje.get().getYear();
    }

    /** No começo do ano, mostra que ano vai valer para a NE digitada sem ano. */
    private void atualizarAvisoAno() {
        Optional<String> aviso = br.tesouraria.siafi.core.texto.NumeroNE.avisoDeInicioDeAno(texto("ne"), hoje.get());
        avisoAno.setText(aviso.orElse(""));
        avisoAno.setVisible(aviso.isPresent());
        avisoAno.setManaged(aviso.isPresent());
    }

    /** Só para os testes: a data que a etapa usa como hoje. */
    void usarHoje(java.time.LocalDate data) {
        hoje = () -> data;
        atualizarAvisoAno();
    }

    Label avisoAno() {
        return avisoAno;
    }

    public Label dicaNe() {
        return dicaNe;
    }

    /**
     * O CNPJ do favorecido da NE (lido antes no CONNE): só preenche se a NE do campo ainda é essa e o CNPJ está vazio.
     * Nunca sobrescreve o que o usuário digitou.
     */
    public void sugerirCnpj(String neFormatada, String cnpj) {
        String neDoCampo = br.tesouraria.siafi.core.texto.NumeroNE.interpretar(texto("ne"), anoAtual())
                .map(br.tesouraria.siafi.core.texto.NumeroNE::formatado).orElse("");
        if (neDoCampo.equals(neFormatada) && soDigitos(texto("cnpj")).isEmpty() && cnpj != null && !cnpj.isBlank()) {
            campos.get("cnpj").setText(cnpj);
        }
    }

    /** Só preenche se o CNPJ do campo ainda é o do pedido e o apelido está vazio: nunca sobrescreve o digitado. */
    public void sugerirApelido(String cnpj, String apelido) {
        TextField campoApelido = campos.get("apelido");
        if (soDigitos(texto("cnpj")).equals(cnpj) && campoApelido.getText().isBlank()) {
            campoApelido.setText(apelido);
        }
    }

    public void mensagem(String texto, Tom tom) {
        mensagem.setText(texto);
        Tons.aplicar(mensagem, tom);
    }

    private void reiniciarLinhas() {
        linhas.clear();
        for (int i = 0; i < 3; i++) {
            linhas.add(new LinhaNf());
        }
    }

    public TextField campo(String chave) {
        return campos.get(chave);
    }

    public ObservableList<LinhaNf> linhas() {
        return linhas;
    }

    public TableView<LinhaNf> tabela() {
        return tabela;
    }

    public CheckBox caixaNaoOptante() {
        return naoOptante;
    }

    public Button adicionar() {
        return adicionar;
    }

    public Button remover() {
        return remover;
    }
}
