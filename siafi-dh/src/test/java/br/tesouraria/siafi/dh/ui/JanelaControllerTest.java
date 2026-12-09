package br.tesouraria.siafi.dh.ui;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JanelaControllerTest {
    private static JanelaController conectada() {
        JanelaController c = new JanelaController();
        c.iniciouConexao();
        c.conectou();
        return c;
    }

    private static JanelaController comResumo() {
        JanelaController c = conectada();
        c.iniciouConferir();
        c.conferiu();
        return c;
    }

    private static ResultadoTela ok(String tela) {
        return new ResultadoTela(tela, List.of(new Conferencia("x", "a", "a", Conferencia.Nivel.OK)));
    }

    @Test
    void comecaDesconectadaSoComABarraDeConexaoAtiva() {
        JanelaController c = new JanelaController();
        assertEquals(JanelaController.Estado.DESCONECTADA, c.estado());
        assertTrue(c.barraDeConexaoAtiva());
        assertFalse(c.formularioEditavel());
        assertFalse(c.podeConferir());
        assertFalse(c.podePreencher());
    }

    @Test
    void conectadaLiberaOFormularioEOConferirMasNaoOPreencher() {
        JanelaController c = conectada();
        assertTrue(c.formularioEditavel());
        assertTrue(c.podeConferir());
        assertFalse(c.podePreencher());
        assertFalse(c.barraDeConexaoAtiva());
    }

    @Test
    void falhaNaConexaoVoltaParaDesconectada() {
        JanelaController c = new JanelaController();
        c.iniciouConexao();
        assertTrue(c.ocupado());
        c.falhouConexao();
        assertEquals(JanelaController.Estado.DESCONECTADA, c.estado());
    }

    @Test
    void depoisDoConferirSoOPreencherEstaLiberado() {
        JanelaController c = comResumo();
        assertTrue(c.podePreencher());
        assertTrue(c.podeConferir());
    }

    @Test
    void mudarOFormularioDepoisDoConferirApagaOResumoEDesabilitaOPreencher() {
        JanelaController c = comResumo();
        c.formularioMudou();
        assertEquals(JanelaController.Estado.CONECTADA, c.estado());
        assertFalse(c.podePreencher());
    }

    @Test
    void mudarOFormularioEmOutroEstadoNaoMudaNada() {
        JanelaController c = conectada();
        c.formularioMudou();
        assertEquals(JanelaController.Estado.CONECTADA, c.estado());
    }

    @Test
    void cancelarNaOrigemVoltaParaConectadaSemResumo() {
        JanelaController c = conectada();
        c.iniciouConferir();
        assertTrue(c.ocupado());
        c.conferiuCancelado();
        assertEquals(JanelaController.Estado.CONECTADA, c.estado());
        assertFalse(c.podePreencher());
    }

    @Test
    void optanteNaoMostraAsTelasDaDeducaoENaoOptanteMostra() {
        JanelaController optante = comResumo();
        optante.iniciouPreencher();
        assertEquals(JanelaController.Situacao.NAO_SE_APLICA, optante.telas().get(3).situacao());
        optante.telaConcluida(ok("Copiar de"));
        optante.telaConcluida(ok("Dados Básicos"));
        optante.telaConcluida(ok("Principal Com Orçamento"));
        optante.parou("x", null);
        assertEquals("Dados de Pagamento", optante.telas().stream()
                .filter(l -> l.situacao() == JanelaController.Situacao.PAROU).findFirst().orElseThrow().tela());

        JanelaController nao = comResumo();
        nao.iniciouPreencher(true);
        assertTrue(nao.telas().stream().filter(l -> !"Detacustos".equals(l.tela()))
                .allMatch(l -> l.situacao() == JanelaController.Situacao.PENDENTE));
        assertEquals(JanelaController.Situacao.NAO_SE_APLICA, nao.telas().get(3).situacao());
        nao.telaConcluida(ok("Copiar de"));
        nao.telaConcluida(ok("Dados Básicos"));
        nao.telaConcluida(ok("Principal Com Orçamento"));
        nao.telaConcluida(ok("Dedução"));
        assertEquals(JanelaController.Situacao.PENDENTE, nao.telas().get(4).situacao());
        nao.parou("Esperava uma linha", null);
        assertEquals("Dedução", nao.telas().stream()
                .filter(l -> l.situacao() == JanelaController.Situacao.PAROU).findFirst().orElseThrow().tela());
    }

    @Test
    void duranteUmaTarefaNadaPodeSerClicadoEFormularioFicaBloqueado() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        assertTrue(c.ocupado());
        assertFalse(c.podeConferir());
        assertFalse(c.podePreencher());
        assertFalse(c.formularioEditavel());
    }

    @Test
    void preencherMarcaCadaTelaConformeTermina() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        assertTrue(c.telas().stream().allMatch(l -> l.situacao() == JanelaController.Situacao.PENDENTE
                || l.situacao() == JanelaController.Situacao.NAO_SE_APLICA));
        c.telaConcluida(ok("Copiar de"));
        c.telaConcluida(new ResultadoTela("Dados Básicos",
                List.of(new Conferencia("Data", "a", "b", Conferencia.Nivel.AVISO))));
        assertEquals(JanelaController.Situacao.OK, c.telas().get(0).situacao());
        assertEquals(JanelaController.Situacao.AVISO, c.telas().get(1).situacao());
        assertEquals(JanelaController.Situacao.PENDENTE, c.telas().get(2).situacao());
        for (String tela : JanelaController.TELAS.subList(2, 5)) {
            c.telaConcluida(ok(tela));
        }
        c.concluiu();
        assertEquals(JanelaController.Estado.CONCLUIDA, c.estado());
        assertTrue(c.podeNovaDh());
    }

    @Test
    void cliqueSemRespostaPermiteRetomarNaMesmaTela() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.telaConcluida(ok("Copiar de"));
        c.parou("O clique pode já ter sido feito.", null, false, true);
        assertTrue(c.podeTentarNovamente());
        assertEquals(JanelaController.Situacao.PAROU, c.telas().get(1).situacao());

        c.retomouPreencher();
        assertEquals(JanelaController.Estado.PREENCHENDO, c.estado());
        assertFalse(c.podeTentarNovamente());
        assertEquals("", c.ondeParou());
        assertEquals(JanelaController.Situacao.OK, c.telas().get(0).situacao());
        assertEquals(JanelaController.Situacao.PENDENTE, c.telas().get(1).situacao());

        c.parou("De novo.", null);
        assertEquals(JanelaController.Situacao.PAROU, c.telas().get(1).situacao());
        assertFalse(c.podeTentarNovamente());
    }

    @Test
    void paradaComumNaoPodeSerRetomada() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.parou("Tela inesperada.", null);
        assertFalse(c.podeTentarNovamente());
        assertThrows(IllegalStateException.class, c::retomouPreencher);
    }

    @Test
    void pararDuranteOPreencherMarcaAProximaTelaPendenteEBloqueiaTudoAteNovaDh() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.telaConcluida(ok("Copiar de"));
        c.parou("Tela inesperada.", "ER0287 vencimento ausente");

        assertEquals(JanelaController.Estado.PAROU, c.estado());
        assertEquals(JanelaController.Situacao.PAROU, c.telas().get(1).situacao());
        assertEquals("Tela inesperada.", c.ondeParou());
        assertEquals("ER0287 vencimento ausente", c.respostaSiafi());
        assertFalse(c.podeConferir());
        assertFalse(c.podePreencher());
        assertFalse(c.formularioEditavel());
        assertTrue(c.podeNovaDh());

        c.novaDh();
        assertEquals(JanelaController.Estado.CONECTADA, c.estado());
        assertTrue(c.telas().stream().allMatch(l -> l.situacao() == JanelaController.Situacao.PENDENTE
                || l.situacao() == JanelaController.Situacao.NAO_SE_APLICA));
        assertEquals("", c.ondeParou());
    }

    @Test
    void pararNoConferirMantemOFormularioEditavelSemExigirNovaDh() {
        JanelaController c = conectada();
        c.iniciouConferir();
        c.parou("O subelemento informado é diferente do da NE.", null);
        assertEquals(JanelaController.Estado.CONECTADA, c.estado());
        assertEquals("O subelemento informado é diferente do da NE.", c.ondeParou());
        assertTrue(c.formularioEditavel());
        assertTrue(c.podeConferir());
        assertFalse(c.podeNovaDh());
        c.iniciouConferir();
        assertEquals("", c.ondeParou());
    }

    @Test
    void pararSemEfeitoNoPreencherMantemOResumoEPermitePreencherDeNovo() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.parou("Há mais de uma aba aberta.", null, true);
        assertEquals(JanelaController.Estado.COM_RESUMO, c.estado());
        assertTrue(c.podePreencher());
        assertEquals("Há mais de uma aba aberta.", c.ondeParou());
        assertTrue(c.telas().stream().allMatch(l -> l.situacao() == JanelaController.Situacao.PENDENTE
                || l.situacao() == JanelaController.Situacao.NAO_SE_APLICA));
        c.iniciouPreencher();
        assertEquals("", c.ondeParou());
    }

    @Test
    void soPedeConfirmacaoAoFecharDuranteOPreencher() {
        JanelaController c = comResumo();
        assertFalse(c.confirmarAoFechar());
        c.iniciouPreencher();
        assertTrue(c.confirmarAoFechar());
        c.concluiu();
        assertFalse(c.confirmarAoFechar());
    }

    @Test
    void transicaoForaDeOrdemEhRecusada() {
        JanelaController c = new JanelaController();
        assertThrows(IllegalStateException.class, c::iniciouPreencher);
        assertThrows(IllegalStateException.class, c::iniciouConferir);
        assertThrows(IllegalStateException.class, c::novaDh);
        JanelaController d = conectada();
        assertThrows(IllegalStateException.class, d::iniciouPreencher);
    }

    @Test
    void sessaoPerdidaNoConferirVoltaParaDesconectadaEPermiteReconectar() {
        JanelaController c = conectada();
        c.iniciouConferir();
        c.sessaoPerdida("O Chrome da ferramenta não está aberto.");

        assertEquals(JanelaController.Estado.DESCONECTADA, c.estado());
        assertTrue(c.barraDeConexaoAtiva());
        assertFalse(c.podeConferir());
        assertEquals("O Chrome da ferramenta não está aberto.", c.ondeParou());

        c.iniciouConexao();
        assertEquals("", c.ondeParou());
        c.conectou();
        assertTrue(c.podeConferir());
    }

    @Test
    void usuarioVoltaParaAConexaoSoDeConectadaOuComResumo() {
        JanelaController c = new JanelaController();
        assertFalse(c.podeVoltarParaConexao());
        c = conectada();
        assertTrue(c.podeVoltarParaConexao());
        c.voltouParaConexao();
        assertEquals(JanelaController.Estado.DESCONECTADA, c.estado());
        assertTrue(c.barraDeConexaoAtiva());
        c.iniciouConexao();
        c.conectou();
        c.iniciouConferir();
        assertFalse(c.podeVoltarParaConexao());
        assertThrows(IllegalStateException.class, c::voltouParaConexao);
    }

    @Test
    void sessaoPerdidaNoPreencherMarcaATelaEVoltaParaDesconectada() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.telaConcluida(ok("Copiar de"));
        c.sessaoPerdida("A conexão com o Chrome caiu.");

        assertEquals(JanelaController.Estado.DESCONECTADA, c.estado());
        assertEquals(JanelaController.Situacao.PAROU, c.telas().get(1).situacao());
        assertFalse(c.confirmarAoFechar());
    }

    @Test
    void etapaAtualSegueOEstado() {
        JanelaController c = new JanelaController();
        assertEquals(Etapa.CONECTAR, c.etapaAtual());
        c.iniciouConexao();
        assertEquals(Etapa.CONECTAR, c.etapaAtual());
        c.conectou();
        assertEquals(Etapa.PEDIDO, c.etapaAtual());
        c.iniciouConferir();
        assertEquals(Etapa.CONFERIR, c.etapaAtual());
        c.conferiu();
        assertEquals(Etapa.CONFERIR, c.etapaAtual());
        c.formularioMudou();
        assertEquals(Etapa.PEDIDO, c.etapaAtual());
        c.iniciouConferir();
        c.conferiu();
        c.iniciouPreencher();
        assertEquals(Etapa.PREENCHER, c.etapaAtual());
        c.concluiu();
        assertEquals(Etapa.PREENCHER, c.etapaAtual());
    }

    @Test
    void etapaAtualContinuaPreencherDepoisDeParar() {
        JanelaController c = comResumo();
        c.iniciouPreencher();
        c.parou("onde", "resposta");
        assertEquals(Etapa.PREENCHER, c.etapaAtual());
    }

    @Test
    void sessaoPerdidaVoltaAConectar() {
        JanelaController c = conectada();
        c.iniciouConferir();
        c.sessaoPerdida("x");
        assertEquals(Etapa.CONECTAR, c.etapaAtual());
    }
}
