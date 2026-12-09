package br.tesouraria.siafi.dh.ui;

import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * O estado da janela: quais botões estão liberados, quando o resumo deixa de valer e como cada tela do incdh
 * aparece. Não conhece Swing: os painéis só repassam eventos e desenham o que este controlador diz.
 */
public final class JanelaController {
    public enum Estado { DESCONECTADA, CONECTANDO, CONECTADA, CONFERINDO, COM_RESUMO, PREENCHENDO, CONCLUIDA, PAROU }

    /** NAO_SE_APLICA: telas da Dedução numa DH Optante; a janela não as mostra e elas nunca são "a que parou". */
    public enum Situacao { PENDENTE, OK, AVISO, PAROU, NAO_SE_APLICA }

    public record LinhaStatus(String tela, Situacao situacao) {}

    /** As telas do incdh na ordem em que o PreenchimentoDhService as percorre (os nomes são os do ResultadoTela). */
    public static final List<String> TELAS = List.of("Copiar de", "Dados Básicos", "Principal Com Orçamento",
            "Detacustos", "Dedução", "Dados de Pagamento", "Pré-Doc");

    /** O passo "Pré-Doc da Dedução" não tem linha própria: entra na da Dedução, que só fecha quando ele termina. */
    public static final String PREDOC_DA_DEDUCAO = "Pré-Doc da Dedução";
    private static final int DEDUCAO = TELAS.indexOf("Dedução");
    /** Só entra na lista na Não Optante de serviço (35, 39, 40). */
    private static final int DETACUSTOS = TELAS.indexOf("Detacustos");
    private boolean avisosDaDeducao;

    private Estado estado = Estado.DESCONECTADA;
    private final Situacao[] situacoes = new Situacao[TELAS.size()];
    private String ondeParou = "";
    private String respostaSiafi = "";
    private boolean retomavel;

    public JanelaController() {
        limparTelas();
    }

    // ---- transições -----------------------------------------------------------------------------------------

    public void iniciouConexao() {
        exigir(Set.of(Estado.DESCONECTADA));
        limparTelas();
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.CONECTANDO;
    }

    public void conectou() {
        exigir(Set.of(Estado.CONECTANDO));
        estado = Estado.CONECTADA;
    }

    public void falhouConexao() {
        exigir(Set.of(Estado.CONECTANDO));
        estado = Estado.DESCONECTADA;
    }

    public void iniciouConferir() {
        exigir(Set.of(Estado.CONECTADA, Estado.COM_RESUMO));
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.CONFERINDO;
    }

    public void conferiu() {
        exigir(Set.of(Estado.CONFERINDO));
        estado = Estado.COM_RESUMO;
    }

    /** O usuário cancelou na escolha da origem: nada foi preenchido e não há resumo. */
    public void conferiuCancelado() {
        exigir(Set.of(Estado.CONFERINDO));
        estado = Estado.CONECTADA;
    }

    /** Qualquer mudança no formulário depois do Conferir apaga o resumo (ele não corresponde mais ao digitado). */
    public void formularioMudou() {
        if (estado == Estado.COM_RESUMO) {
            estado = Estado.CONECTADA;
        }
    }

    public void iniciouPreencher() {
        iniciouPreencher(false);
    }

    /** {@code naoOptante}: as telas da Dedução entram na lista (a DH Optante não passa por elas). */
    public void iniciouPreencher(boolean naoOptante) {
        iniciouPreencher(naoOptante, false);
    }

    /** {@code servico}: a aba Detacustos também entra na lista (Não Optante de serviço). */
    public void iniciouPreencher(boolean naoOptante, boolean servico) {
        exigir(Set.of(Estado.COM_RESUMO));
        limparTelas();
        if (naoOptante) {
            situacoes[DEDUCAO] = Situacao.PENDENTE;
            if (servico) {
                situacoes[DETACUSTOS] = Situacao.PENDENTE;
            }
        }
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.PREENCHENDO;
    }

    public void telaConcluida(ResultadoTela resultado) {
        exigir(Set.of(Estado.PREENCHENDO));
        if ("Dedução".equals(resultado.tela())) {
            avisosDaDeducao = !resultado.avisos().isEmpty();
            return;
        }
        if (PREDOC_DA_DEDUCAO.equals(resultado.tela())) {
            situacoes[DEDUCAO] = avisosDaDeducao || !resultado.avisos().isEmpty() ? Situacao.AVISO : Situacao.OK;
            return;
        }
        int indice = TELAS.indexOf(resultado.tela());
        if (indice < 0) {
            indice = primeiraPendente();
        }
        if (indice >= 0) {
            situacoes[indice] = resultado.avisos().isEmpty() ? Situacao.OK : Situacao.AVISO;
        }
    }

    public void concluiu() {
        exigir(Set.of(Estado.PREENCHENDO));
        estado = Estado.CONCLUIDA;
    }

    /**
     * A ferramenta parou (ParadaNoSiafiException). No Conferir (só lê) o formulário continua editável: o usuário corrige e
     * confere de novo. No Preencher só "Nova DH" sai daqui, depois de conferir o SIAFI.
     */
    public void parou(String onde, String resposta) {
        parou(onde, resposta, false);
    }

    /**
     * {@code semEfeito}: nada foi escrito no SIAFI (por exemplo, aba extra antes do primeiro clique). Mesmo no
     * Preencher o resumo continua valendo e o usuário pode corrigir o problema e Preencher de novo.
     */
    public void parou(String onde, String resposta, boolean semEfeito) {
        parou(onde, resposta, semEfeito, false);
    }

    /**
     * {@code retomavel}: um clique ficou sem resposta a tempo e o Preencher pode continuar esperando a tela dele
     * ("Tentar Novamente"), sem clicar de novo.
     */
    public void parou(String onde, String resposta, boolean semEfeito, boolean retomavel) {
        exigir(Set.of(Estado.CONFERINDO, Estado.PREENCHENDO));
        ondeParou = onde == null ? "" : onde;
        respostaSiafi = resposta == null ? "" : resposta;
        if (estado == Estado.CONFERINDO) {
            estado = Estado.CONECTADA;
            return;
        }
        if (semEfeito) {
            limparTelas();
            estado = Estado.COM_RESUMO;
            return;
        }
        int pendente = primeiraPendente();
        if (pendente >= 0) {
            situacoes[pendente] = Situacao.PAROU;
        }
        this.retomavel = retomavel;
        estado = Estado.PAROU;
    }

    /** "Tentar Novamente": volta a Preenchendo na tela que parou; o que já estava concluído continua assim. */
    public void retomouPreencher() {
        exigir(Set.of(Estado.PAROU));
        if (!retomavel) {
            throw new IllegalStateException("Esta parada não pode ser retomada.");
        }
        int parada = indiceDaParada();
        if (parada >= 0) {
            situacoes[parada] = Situacao.PENDENTE;
        }
        retomavel = false;
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.PREENCHENDO;
    }

    public boolean podeTentarNovamente() {
        return estado == Estado.PAROU && retomavel;
    }

    /**
     * A sessão com o Chrome não pôde ser aberta ou reaberta no meio de um Conferir ou Preencher. Não é parada do
     * SIAFI: a janela volta a Desconectada com a mensagem e o que o usuário digitou continua no formulário.
     */
    public void sessaoPerdida(String mensagem) {
        exigir(Set.of(Estado.CONFERINDO, Estado.PREENCHENDO));
        if (estado == Estado.PREENCHENDO) {
            int pendente = primeiraPendente();
            if (pendente >= 0) {
                situacoes[pendente] = Situacao.PAROU;
            }
        }
        ondeParou = mensagem == null ? "" : mensagem;
        respostaSiafi = "";
        estado = Estado.DESCONECTADA;
    }

    /**
     * O usuário escolheu voltar à etapa de conexão (por exemplo, fechou o Chrome da ferramenta sem querer). O
     * formulário é mantido; o resumo, se havia, perde a validade. Nada foi escrito no SIAFI nestes estados.
     */
    public void voltouParaConexao() {
        exigir(Set.of(Estado.CONECTADA, Estado.COM_RESUMO));
        limparTelas();
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.DESCONECTADA;
    }

    public boolean podeVoltarParaConexao() {
        return estado == Estado.CONECTADA || estado == Estado.COM_RESUMO;
    }

    public void novaDh() {
        exigir(Set.of(Estado.CONCLUIDA, Estado.PAROU));
        limparTelas();
        ondeParou = "";
        respostaSiafi = "";
        estado = Estado.CONECTADA;
    }

    // ---- consultas ------------------------------------------------------------------------------------------

    public Estado estado() {
        return estado;
    }

    /** A etapa guiada que a janela mostra para o estado atual. Só leitura: nenhuma transição depende dela. */
    public Etapa etapaAtual() {
        return switch (estado) {
            case DESCONECTADA, CONECTANDO -> Etapa.CONECTAR;
            case CONECTADA -> Etapa.PEDIDO;
            case CONFERINDO, COM_RESUMO -> Etapa.CONFERIR;
            case PREENCHENDO, CONCLUIDA, PAROU -> Etapa.PREENCHER;
        };
    }

    public boolean barraDeConexaoAtiva() {
        return estado == Estado.DESCONECTADA;
    }

    public boolean formularioEditavel() {
        return estado == Estado.CONECTADA || estado == Estado.COM_RESUMO;
    }

    public boolean podeConferir() {
        return formularioEditavel();
    }

    public boolean podePreencher() {
        return estado == Estado.COM_RESUMO;
    }

    public boolean podeNovaDh() {
        return estado == Estado.CONCLUIDA || estado == Estado.PAROU;
    }

    public boolean ocupado() {
        return estado == Estado.CONECTANDO || estado == Estado.CONFERINDO || estado == Estado.PREENCHENDO;
    }

    /** Fechar no meio do Preencher pode deixar um rascunho aberto no SIAFI: a janela pede confirmação. */
    public boolean confirmarAoFechar() {
        return estado == Estado.PREENCHENDO;
    }

    public List<LinhaStatus> telas() {
        List<LinhaStatus> linhas = new ArrayList<>();
        for (int i = 0; i < TELAS.size(); i++) {
            linhas.add(new LinhaStatus(TELAS.get(i), situacoes[i]));
        }
        return List.copyOf(linhas);
    }

    public String ondeParou() {
        return ondeParou;
    }

    public String respostaSiafi() {
        return respostaSiafi;
    }

    // ---- internos -------------------------------------------------------------------------------------------

    private void exigir(Set<Estado> permitidos) {
        if (!permitidos.contains(estado)) {
            throw new IllegalStateException("Transição inválida a partir de " + estado);
        }
    }

    private int indiceDaParada() {
        for (int i = 0; i < situacoes.length; i++) {
            if (situacoes[i] == Situacao.PAROU) {
                return i;
            }
        }
        return -1;
    }

    private int primeiraPendente() {
        for (int i = 0; i < situacoes.length; i++) {
            if (situacoes[i] == Situacao.PENDENTE) {
                return i;
            }
        }
        return -1;
    }

    private void limparTelas() {
        retomavel = false;
        avisosDaDeducao = false;
        for (int i = 0; i < situacoes.length; i++) {
            situacoes[i] = i == DEDUCAO || i == DETACUSTOS ? Situacao.NAO_SE_APLICA : Situacao.PENDENTE;
        }
    }
}
