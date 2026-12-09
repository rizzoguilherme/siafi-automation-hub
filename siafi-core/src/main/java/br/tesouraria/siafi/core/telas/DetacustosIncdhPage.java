package br.tesouraria.siafi.core.telas;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Aba Detacustos do incdh (serviço, situação DSP001): a linha de centro de custo que a "Copiar de" traz da própria UG, os
 * totalizadores e o Confirmar da linha. Neutra: não conhece nenhuma automação. Chaves em incdh_detacustos.properties.
 *
 * <p>Os únicos cliques desta tela são a aba e o ✔ da linha. Nunca Descartar, Incluir Detalhamento, Informar por Centro de
 * Custo, as lupas, Verificar Consistência, Salvar Rascunho nem Registrar. Nada é digitado: o Centro de Custo é da unidade,
 * vem da cópia e só é lido; quem chama confere antes de {@link #confirmarLinha()}.
 */
public final class DetacustosIncdhPage {
    private static final String TELA = "incdh (Detacustos)";

    /** A linha de centro de custo como a tela mostra (campos só lidos). */
    public record Linha(String centroCusto, String siorg, String ugBeneficiada, String valor) {}

    private final Navegador navegador;

    public DetacustosIncdhPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** Clica na aba Detacustos (se ainda não está aberta) e espera o painel. Se o SIAFI responder com aviso, para. */
    public void abrirAba() {
        if (!navegador.existe("incdh.detacustos.aba_ja_aberta")) {
            new IncdhPage(navegador).abrirAba("incdh.detacustos.aba", "incdh.detacustos.painel",
                    "o painel da aba Detacustos não abriu");
            return;
        }
        if (!navegador.aguardarResultado("incdh.detacustos.painel")) {
            throw parou("abrir a aba Detacustos", "O painel do Detacustos não apareceu");
        }
    }

    /** Lê a linha copiada. Para se não houver exatamente uma linha em edição: a ferramenta não adivinha qual confirmar. */
    public Linha ler() {
        int linhas = navegador.contar("incdh.detacustos.linha");
        if (linhas != 1) {
            throw parou("ler a linha de centro de custo", "Esperava uma linha de centro de custo; achei " + linhas);
        }
        if (navegador.contar("incdh.detacustos.linha_confirmar") != 1) {
            throw parou("ler a linha de centro de custo", "A linha não está em edição (não achei o Confirmar dela)");
        }
        return new Linha(navegador.valor("incdh.detacustos.centro_custo").strip(),
                navegador.valor("incdh.detacustos.siorg").strip(),
                navegador.valor("incdh.detacustos.ug_beneficiada").strip(),
                navegador.valor("incdh.detacustos.valor").strip());
    }

    /** "Centro de Custo a informar" do cabeçalho (só leitura). */
    public String lerAInformar() {
        return navegador.texto("incdh.detacustos.a_informar").strip();
    }

    /** "Centro de Custo informado" do cabeçalho (só leitura). */
    public String lerInformado() {
        return navegador.texto("incdh.detacustos.informado").strip();
    }

    /** Clica o ✔ da linha. Quem chama já conferiu a linha e lê o "informado" depois. */
    public void confirmarLinha() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.detacustos.linha_confirmar");
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return AcoesDeTela.parou(TELA, passo, mensagem);
    }
}
