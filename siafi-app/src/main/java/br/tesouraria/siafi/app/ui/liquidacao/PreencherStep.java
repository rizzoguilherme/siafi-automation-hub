package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import br.tesouraria.siafi.dh.ui.JanelaController;
import br.tesouraria.siafi.dh.ui.JanelaController.LinhaStatus;
import br.tesouraria.siafi.dh.ui.JanelaController.Situacao;

import java.util.ArrayList;
import java.util.List;

/**
 * Etapa 4: o andamento tela a tela do incdh, onde parou (se parou) e o que a ferramenta conferiu em cada tela. Cada
 * tela é um cartão: o cabeçalho mostra a situação (Ok, Aviso, Parou) e, clicando nele, a lista do que foi conferido
 * com selos coloridos. As telas com aviso abrem sozinhas. O texto corrido completo fica recolhido no fim.
 */
public final class PreencherStep extends VBox {
    private final List<VBox> cartoes = new ArrayList<>();
    private final List<HBox> linhas = new ArrayList<>();
    private final List<VBox> corpos = new ArrayList<>();
    private final List<Label> nomes = new ArrayList<>();
    private final List<Label> situacoes = new ArrayList<>();
    private final List<Label> contagens = new ArrayList<>();
    private final List<Region> pontos = new ArrayList<>();
    private final List<Situacao> anteriores = new ArrayList<>();
    private final List<Integer> avisosPorTela = new ArrayList<>();
    private final Label parada = new Label();
    private final Button tentarNovamente = new Button("Tentar Novamente");
    private final Label explicacaoTentar = new Label("Não clica em nada: só espera a tela do SIAFI de novo e segue "
            + "de onde parou. Confira a tela antes.");
    private final HBox novaTentativa = new HBox(12, tentarNovamente, explicacaoTentar);
    private final Label conclusao = new Label();
    private final Label placar = new Label();
    private final Button lerNp = new Button("Registrar n° NP");
    private final Label mensagemRegistro = new Label();
    private final HBox registro = new HBox(12, mensagemRegistro);
    private final TextArea detalhes = new TextArea();
    private final TitledPane textoCompleto = new TitledPane("Texto completo (para copiar)", detalhes);

    public PreencherStep() {
        super(10);
        getStyleClass().add("cartao");
        parada.setWrapText(true);
        parada.getStyleClass().addAll("faixa", "faixa-parou", "texto-parada");
        parada.setMaxWidth(Double.MAX_VALUE);
        parada.setVisible(false);
        parada.setManaged(false);
        tentarNovamente.getStyleClass().add("botao-principal");
        explicacaoTentar.setWrapText(true);
        novaTentativa.setAlignment(Pos.CENTER_LEFT);
        novaTentativa.setVisible(false);
        novaTentativa.setManaged(false);
        conclusao.setWrapText(true);
        conclusao.getStyleClass().addAll("faixa", "faixa-ok");
        conclusao.setMaxWidth(Double.MAX_VALUE);
        conclusao.setVisible(false);
        conclusao.setManaged(false);
        placar.setWrapText(true);
        placar.getStyleClass().addAll("faixa", "faixa-aviso");
        placar.setMaxWidth(Double.MAX_VALUE);
        placar.setVisible(false);
        placar.setManaged(false);

        VBox telas = new VBox(8);
        for (String tela : JanelaController.TELAS) {
            Region ponto = new Region();
            ponto.getStyleClass().add("ponto");
            ponto.setMinSize(14, 14);
            ponto.setMaxSize(14, 14);
            Label nome = new Label(tela);
            nome.getStyleClass().add("nome-tela");
            Label contagem = new Label();
            contagem.getStyleClass().add("rotulo-campo");
            Label situacao = new Label();
            situacao.getStyleClass().add("status-tela");
            Region espaco = new Region();
            HBox.setHgrow(espaco, Priority.ALWAYS);
            HBox linha = new HBox(10, ponto, nome, espaco, contagem, situacao);
            linha.setAlignment(Pos.CENTER_LEFT);
            linha.getStyleClass().add("linha-tela");
            VBox corpo = new VBox(4);
            corpo.getStyleClass().add("corpo-tela");
            corpo.setVisible(false);
            corpo.setManaged(false);
            VBox cartao = new VBox(0, linha, corpo);
            cartao.getStyleClass().add("quadro-tela");
            int indice = cartoes.size();
            linha.setOnMouseClicked(e -> alternar(indice));
            cartoes.add(cartao);
            linhas.add(linha);
            corpos.add(corpo);
            pontos.add(ponto);
            anteriores.add(Situacao.PENDENTE);
            avisosPorTela.add(0);
            nomes.add(nome);
            situacoes.add(situacao);
            contagens.add(contagem);
            telas.getChildren().add(cartao);
        }
        ScrollPane rolagem = new ScrollPane(telas);
        rolagem.setFitToWidth(true);
        rolagem.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        rolagem.getStyleClass().add("rolagem");
        VBox.setVgrow(rolagem, Priority.ALWAYS);

        detalhes.setEditable(false);
        detalhes.setWrapText(true);
        detalhes.setPrefRowCount(8);
        detalhes.getStyleClass().add("detalhes");
        textoCompleto.setExpanded(false);
        textoCompleto.setAnimated(false);
        lerNp.getStyleClass().add("botao-secundario");
        mensagemRegistro.setWrapText(true);
        registro.setAlignment(Pos.CENTER_LEFT);
        registro.setVisible(false);
        registro.setManaged(false);
        getChildren().addAll(parada, novaTentativa, conclusao, registro, placar, rolagem, textoCompleto);
        setPadding(new Insets(16));
    }

    public void atualizar(List<LinhaStatus> telas, String ondeParou, String respostaSiafi, boolean concluida) {
        for (int i = 0; i < telas.size(); i++) {
            Situacao s = telas.get(i).situacao();
            if (anteriores.get(i) == Situacao.PENDENTE && (s == Situacao.OK || s == Situacao.AVISO)) {
                Movimento.pop(pontos.get(i));
            }
            anteriores.set(i, s);
            HBox linha = linhas.get(i);
            boolean visivel = s != Situacao.NAO_SE_APLICA;
            cartoes.get(i).setVisible(visivel);
            cartoes.get(i).setManaged(visivel);
            linha.getStyleClass().removeAll("estado-ok", "estado-aviso", "estado-parou");
            switch (s) {
                case OK -> linha.getStyleClass().add("estado-ok");
                case AVISO -> linha.getStyleClass().add("estado-aviso");
                case PAROU -> linha.getStyleClass().add("estado-parou");
                case PENDENTE, NAO_SE_APLICA -> { }
            }
            situacoes.get(i).setText(switch (s) {
                case PENDENTE, NAO_SE_APLICA -> "Pendente";
                case OK -> "Ok";
                case AVISO -> "Aviso";
                case PAROU -> "Parou";
            });
        }
        boolean parou = !ondeParou.isEmpty();
        if (parou) {
            String resposta = respostaSiafi.isEmpty() ? "" : "  O SIAFI respondeu: " + respostaSiafi;
            parada.setText("PAROU: " + ondeParou + resposta
                    + "\nNada foi repetido. Confira a tela do SIAFI antes de qualquer outra ação.");
        }
        parada.setVisible(parou);
        parada.setManaged(parou);
        conclusao.setText(concluida
                ? "PAROU AQUI. Confira a tela e clique você mesmo em Verificar Consistência e Registrar." : "");
        conclusao.setVisible(concluida);
        conclusao.setManaged(concluida);
        registro.setVisible(concluida);
        registro.setManaged(concluida);
    }

    /** O que a ferramenta leu e conferiu numa tela, item por item, para o usuário conferir (só na tela, nunca em log). */
    public void mostrarTela(ResultadoTela resultado) {
        // O Pré-Doc da Dedução entra no cartão da Dedução (um cartão só): acrescenta em vez de limpar.
        boolean daDeducao = JanelaController.PREDOC_DA_DEDUCAO.equals(resultado.tela());
        int indice = JanelaController.TELAS.indexOf(daDeducao ? "Dedução" : resultado.tela());
        if (indice < 0) {
            return;
        }
        VBox corpo = corpos.get(indice);
        if (!daDeducao) {
            corpo.getChildren().clear();
        }
        int avisos = daDeducao ? avisosPorTela.get(indice) : 0;
        for (Conferencia item : resultado.itens()) {
            corpo.getChildren().add(linhaDoItem(item));
            if (item.nivel() == Conferencia.Nivel.AVISO) {
                avisos++;
            }
        }
        avisosPorTela.set(indice, avisos);
        contagens.get(indice).setText(avisos > 0
                ? avisos + (avisos == 1 ? " aviso" : " avisos")
                : corpo.getChildren().size() + (corpo.getChildren().size() == 1 ? " item" : " itens"));
        boolean abrir = avisos > 0;
        corpo.setVisible(abrir);
        corpo.setManaged(abrir);
        atualizarPlacar();
    }

    /** O texto corrido completo, para copiar. */
    public void acrescentar(String texto) {
        detalhes.appendText(texto + "\n");
    }

    public void limparDetalhes() {
        detalhes.clear();
        for (int i = 0; i < corpos.size(); i++) {
            corpos.get(i).getChildren().clear();
            corpos.get(i).setVisible(false);
            corpos.get(i).setManaged(false);
            contagens.get(i).setText("");
            avisosPorTela.set(i, 0);
        }
        atualizarPlacar();
    }

    public List<String> nomesDasTelas() {
        return nomes.stream().map(Label::getText).toList();
    }

    public Region pontoDaTela(int indice) {
        return pontos.get(indice);
    }

    public HBox linhaDaTela(int indice) {
        return linhas.get(indice);
    }

    public VBox corpoDaTela(int indice) {
        return corpos.get(indice);
    }

    public Label rotuloParada() {
        return parada;
    }

    public Label rotuloConclusao() {
        return conclusao;
    }

    /** "Tentar Novamente": só aparece depois de um clique que ficou sem resposta a tempo. */
    public Button botaoTentarNovamente() {
        return tentarNovamente;
    }

    public void mostrarTentarNovamente(boolean mostrar) {
        novaTentativa.setVisible(mostrar);
        novaTentativa.setManaged(mostrar);
    }

    /** "Registrar n° NP" (fica no rodapé da janela, ao lado de Novo documento hábil), só depois de um Preencher que chegou ao Pré-Doc. */
    public Button botaoLerNp() {
        return lerNp;
    }

    public Label mensagemRegistro() {
        return mensagemRegistro;
    }

    public Label placar() {
        return placar;
    }

    public TextArea detalhes() {
        return detalhes;
    }

    // ---- montagem ------------------------------------------------------------------------------------------------

    private void alternar(int indice) {
        VBox corpo = corpos.get(indice);
        if (corpo.getChildren().isEmpty()) {
            return;
        }
        boolean abrir = !corpo.isVisible();
        corpo.setVisible(abrir);
        corpo.setManaged(abrir);
    }

    private void atualizarPlacar() {
        int total = avisosPorTela.stream().mapToInt(Integer::intValue).sum();
        long telasComAviso = avisosPorTela.stream().filter(n -> n > 0).count();
        boolean mostrar = total > 0;
        placar.setText(mostrar ? total + (total == 1 ? " aviso" : " avisos") + " em " + telasComAviso
                + (telasComAviso == 1 ? " tela" : " telas") + ": as telas com aviso estão abertas abaixo. "
                + "Confira antes de registrar." : "");
        placar.setVisible(mostrar);
        placar.setManaged(mostrar);
    }

    private static HBox linhaDoItem(Conferencia item) {
        Label selo = new Label(switch (item.nivel()) {
            case OK -> "OK";
            case AVISO -> "AVISO";
            case INFO -> "INFO";
        });
        selo.getStyleClass().addAll("selo", switch (item.nivel()) {
            case OK -> "selo-ok";
            case AVISO -> "selo-aviso";
            case INFO -> "selo-info";
        });
        selo.setMinWidth(56);
        selo.setAlignment(Pos.CENTER);
        Label campo = new Label(item.campo());
        campo.getStyleClass().add("campo-item");
        campo.setWrapText(true);
        campo.setMinWidth(190);
        campo.setPrefWidth(190);
        campo.setMaxWidth(190);
        String valor = item.nivel() == Conferencia.Nivel.AVISO
                ? "esperado " + item.esperado() + "  |  " + item.lido()
                : item.lido();
        Label lido = new Label(valor);
        lido.setWrapText(true);
        lido.getStyleClass().add(item.nivel() == Conferencia.Nivel.INFO ? "valor-info" : "valor-dado");
        HBox.setHgrow(lido, Priority.ALWAYS);
        lido.setMaxWidth(Double.MAX_VALUE);
        HBox linha = new HBox(12, selo, campo, lido);
        linha.setAlignment(Pos.TOP_LEFT);
        linha.getStyleClass().addAll("item-conferido", switch (item.nivel()) {
            case OK -> "item-ok";
            case AVISO -> "item-aviso";
            case INFO -> "item-info";
        });
        return linha;
    }
}
