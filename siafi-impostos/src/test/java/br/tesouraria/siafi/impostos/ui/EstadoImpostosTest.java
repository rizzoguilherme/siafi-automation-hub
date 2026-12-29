package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.impostos.conferencia.Andamento;

class EstadoImpostosTest {

    @Test
    void cartaoSoAbreQuandoAnteriorConcluido() {
        EstadoImpostos e = new EstadoImpostos();
        assertTrue(e.aberta(Fase.PLANILHA));
        assertFalse(e.aberta(Fase.REINF));
        assertEquals(Situacao.PENDENTE, e.situacao(Fase.REINF));
        e.iniciar(Fase.PLANILHA);
        assertEquals(Situacao.EM_ANDAMENTO, e.situacao(Fase.PLANILHA));
        assertFalse(e.aberta(Fase.REINF));
        e.concluir(Fase.PLANILHA);
        assertTrue(e.aberta(Fase.REINF));
        assertFalse(e.aberta(Fase.DCTFWEB));
        e.iniciar(Fase.DCTFWEB); // fora de ordem é permitido: o controlador e a tela pedem a confirmação
        assertEquals(Situacao.EM_ANDAMENTO, e.situacao(Fase.DCTFWEB));
    }

    @Test
    void refazerFaseAnteriorMarcaSeguintesDesatualizadas() {
        EstadoImpostos e = new EstadoImpostos();
        for (Fase f : Fase.values()) {
            e.iniciar(f);
            e.concluir(f);
        }
        e.refazer(Fase.PLANILHA);
        assertEquals(Situacao.PENDENTE, e.situacao(Fase.PLANILHA));
        assertEquals(Situacao.CONCLUIDO, e.situacao(Fase.REINF));
        assertEquals(Situacao.CONCLUIDO, e.situacao(Fase.GUIA_NP));
        assertTrue(e.desatualizada(Fase.REINF));
        assertTrue(e.desatualizada(Fase.DCTFWEB));
        assertTrue(e.desatualizada(Fase.GUIA_NP));
        assertFalse(e.desatualizada(Fase.PLANILHA));
        e.iniciar(Fase.PLANILHA);
        e.concluir(Fase.PLANILHA);
        e.iniciar(Fase.REINF);
        e.concluir(Fase.REINF);
        assertFalse(e.desatualizada(Fase.REINF));
        assertTrue(e.desatualizada(Fase.DCTFWEB));
    }

    @Test
    void parouComPassoNuloNaoLancaEMantemOMotivo() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        e.passo(Fase.PLANILHA, "ler", EstadoPasso.EM_CURSO, "");
        assertDoesNotThrow(() -> e.parou(Fase.PLANILHA, "GERCOMP", null, "ER0022"));
        assertEquals(Situacao.PAROU, e.situacao(Fase.PLANILHA));
        Parada p = e.parada(Fase.PLANILHA).orElseThrow();
        assertEquals("", p.passo());
        assertEquals("ER0022", p.mensagem());
    }

    @Test
    void parouGuardaTelaPassoMensagemSemExpor() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        e.parou(Fase.PLANILHA, "GERCOMP", "ler linha 3", "ER0022 CNPJ 00.000.000/0001-00 invalido");
        assertEquals(Situacao.PAROU, e.situacao(Fase.PLANILHA));
        Parada p = e.parada(Fase.PLANILHA).orElseThrow();
        assertEquals("GERCOMP", p.tela());
        assertEquals("ler linha 3", p.passo());
        assertEquals("ER0022 CNPJ 00.000.000/0001-00 invalido", p.mensagem());
        e.aguardarUsuario(Fase.PLANILHA, "fazer login");
        assertEquals(Situacao.AGUARDANDO_USUARIO, e.situacao(Fase.PLANILHA));
        assertEquals("fazer login", e.oQueESeu(Fase.PLANILHA).orElseThrow());
        assertTrue(e.parada(Fase.PLANILHA).isEmpty());
    }

    @Test
    void beneficiarioConcluidoNaoVoltaAPendenteAoRefazerReinf() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        e.concluir(Fase.PLANILHA);
        e.iniciar(Fase.REINF);
        e.planilhaConferida(Path.of("x - conferido.xlsx"));
        e.dados(new DadosUnidade("", "", "09/2026"));
        e.iniciarBeneficiario(1);
        e.concluirBeneficiario(1);
        e.iniciarBeneficiario(2);
        assertEquals(2, e.beneficiarioAtual().getAsInt());
        assertEquals(2, e.proximoBeneficiario().getAsInt());
        e.parou(Fase.REINF, "Reinf", "incluir", "erro");
        e.refazer(Fase.REINF);
        assertEquals(Situacao.PENDENTE, e.situacao(Fase.REINF));
        assertEquals(2, e.proximoBeneficiario().getAsInt());
        assertEquals(Path.of("x - conferido.xlsx"), e.planilhaConferida().orElseThrow());
        assertEquals("09/2026", e.periodo().orElseThrow());
        assertTrue(e.guiaPdf().isEmpty());
    }

    @Test
    void reiniciarBeneficiariosApagaOProgressoDoReinf() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciarBeneficiario(3);
        e.concluirBeneficiario(3);
        assertEquals(4, e.proximoBeneficiario().getAsInt());
        e.reiniciarBeneficiarios();
        assertTrue(e.proximoBeneficiario().isEmpty());
        assertTrue(e.beneficiarioAtual().isEmpty());
    }

    @Test
    void resumoDoCartaoFicaGuardadoEEhApagadoAoIniciarDeNovo() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        e.resumo(Fase.PLANILHA, "texto do resumo");
        e.concluir(Fase.PLANILHA);
        assertEquals("texto do resumo", e.resumo(Fase.PLANILHA).orElseThrow());
        e.refazer(Fase.PLANILHA);
        e.iniciar(Fase.PLANILHA);
        assertTrue(e.resumo(Fase.PLANILHA).isEmpty());
    }

    private static Andamento.NpLida np(int n) {
        return new Andamento.NpLida(n, 2026, "FAVORECIDO", 1000L, Andamento.NpLida.Situacao.CONFERE, "");
    }

    @Test
    void eventosViramAndamentoEChamamOGancho() {
        EstadoImpostos e = new EstadoImpostos();
        assertEquals("", e.andamentoPlanilha().etapa());
        assertEquals(0, e.andamentoPlanilha().total());
        int[] chamadas = new int[1];
        e.aoAndar(() -> chamadas[0]++);
        Andamento a = e.andamentoDaPlanilha(() -> 42L);
        a.etapa("lendo");
        a.total(2);
        a.npLida(np(1));
        a.npLida(np(2));
        EstadoImpostos.AndamentoPlanilha ap = e.andamentoPlanilha();
        assertEquals("lendo", ap.etapa());
        assertEquals(2, ap.total());
        assertEquals(2, ap.lidas().size());
        assertEquals(42L, ap.ultimoEventoMs());
        assertEquals(4, chamadas[0]);
    }

    @Test
    void iniciarDaPlanilhaZeraOAndamento() {
        EstadoImpostos e = new EstadoImpostos();
        Andamento a = e.andamentoDaPlanilha(() -> 1L);
        a.etapa("x");
        a.total(3);
        a.npLida(np(1));
        e.iniciar(Fase.PLANILHA);
        assertEquals("", e.andamentoPlanilha().etapa());
        assertEquals(0, e.andamentoPlanilha().total());
        assertTrue(e.andamentoPlanilha().lidas().isEmpty());
    }

    @Test
    void andamentoSobreviveAUmaParada() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        Andamento a = e.andamentoDaPlanilha(() -> 1L);
        a.total(3);
        a.npLida(np(1));
        e.parou(Fase.PLANILHA, "t", "p", "m");
        assertEquals(3, e.andamentoPlanilha().total());
        assertEquals(1, e.andamentoPlanilha().lidas().size());
    }

    @Test
    void avisoPontualFicaFixoDepoisDeOutrosEventosEDeUmaParadaEZeraAoIniciar() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        Andamento a = e.andamentoDaPlanilha(() -> 1L);
        a.aviso("Descartei o progresso anterior: o período mudou");
        a.etapa("Lendo a NP 5");
        a.total(3);
        a.npLida(np(1));
        a.aviso("Não consegui gravar o progresso (IOException)");
        a.etapa("Gravando a planilha conferida.");
        assertEquals(List.of("Descartei o progresso anterior: o período mudou",
                "Não consegui gravar o progresso (IOException)"), e.andamentoPlanilha().avisos());
        e.parou(Fase.PLANILHA, "t", "p", "m");
        assertEquals(2, e.andamentoPlanilha().avisos().size());
        e.iniciar(Fase.PLANILHA);
        assertTrue(e.andamentoPlanilha().avisos().isEmpty());
    }

    @Test
    void iniciarDesligaABandeiraDeInterrupcao() {
        EstadoImpostos e = new EstadoImpostos();
        e.interromper();
        assertTrue(e.interrompida());
        e.iniciar(Fase.PLANILHA);
        assertFalse(e.interrompida());
    }

    @Test
    void limparAndamentoPlanilhaZeraTudo() {
        EstadoImpostos e = new EstadoImpostos();
        var a = e.andamentoDaPlanilha(() -> 5L);
        a.etapa("Lendo");
        a.total(3);
        a.aviso("Descartei");
        a.npLida(new br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida(1, 2026, "F", 100, br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida.Situacao.CONFERE, null));
        e.interromper();
        e.limparAndamentoPlanilha();
        var v = e.andamentoPlanilha();
        assertEquals("", v.etapa());
        assertEquals(0, v.total());
        assertTrue(v.lidas().isEmpty());
        assertTrue(v.avisos().isEmpty());
        assertEquals(0, v.ultimoEventoMs());
        assertFalse(e.interrompida());
    }

    @Test
    void andamentoDoEstadoEnxergaABandeira() {
        EstadoImpostos e = new EstadoImpostos();
        var a = e.andamentoDaPlanilha(() -> 1L);
        assertFalse(a.interrompido());
        e.interromper();
        assertTrue(a.interrompido());
    }

    @Test
    void somaETempoMedioSoContamNpsLidasNaExecucao() {
        EstadoImpostos e = new EstadoImpostos();
        var a = e.andamentoDaPlanilha(() -> 1L);
        assertEquals("", e.resumoDeTempos());
        a.tempoNp(1, 14_000, java.util.Map.of());
        a.tempoNp(2, 16_000, java.util.Map.of());
        var v = e.andamentoPlanilha();
        assertEquals(2, v.lidasNaExecucao());
        assertEquals(30_000, v.somaMs());
        e.limparAndamentoPlanilha();
        assertEquals(0, e.andamentoPlanilha().lidasNaExecucao());
        assertEquals("", e.resumoDeTempos());
    }

    @Test
    void resumoDeTemposListaAsTresEtapasMaisLentas() {
        EstadoImpostos e = new EstadoImpostos();
        var a = e.andamentoDaPlanilha(() -> 1L);
        var etapas = new java.util.LinkedHashMap<String, Long>();
        etapas.put("abrir NP", 6_000L);
        etapas.put("aba Dedução", 2_000L);
        etapas.put("Pré-Doc", 4_000L);
        etapas.put("voltar", 2_000L);
        a.tempoNp(1, 14_000, etapas);
        a.tempoNp(2, 14_000, etapas);
        assertEquals("Tempo: 28 s no total; média 14 s por NP; mais lentas: abrir NP 6 s, Pré-Doc 4 s, aba Dedução 2 s",
                e.resumoDeTempos());
    }

    @Test
    void duracaoETextoDeEstimativa() {
        assertEquals("45 s", TempoTexto.duracao(45_000));
        assertEquals("4 min 12 s", TempoTexto.duracao(252_000));
        assertEquals("~30 s", TempoTexto.estimativa(28_000));
        assertEquals("~3 min 10 s", TempoTexto.estimativa(190_000));
    }

    @Test
    void dadosIniciaisSaoVazios() {
        EstadoImpostos e = new EstadoImpostos();
        assertEquals(DadosUnidade.VAZIO, e.dados());
        assertTrue(e.periodo().isEmpty());
        assertTrue(e.cnpjBatalhao().isEmpty());
    }

    @Test
    void periodoECnpjVemDosDados() {
        EstadoImpostos e = new EstadoImpostos(Unidade.SECUNDARIA);
        e.dados(new DadosUnidade("12345678000195", "160804", "09/2026"));
        assertEquals("09/2026", e.periodo().orElseThrow());
        assertEquals("12345678000195", e.cnpjBatalhao().orElseThrow());
        assertEquals(Unidade.SECUNDARIA, e.unidade());
    }

    @Test
    void construtorPadraoEMatriz() {
        assertEquals(Unidade.MATRIZ, new EstadoImpostos().unidade());
    }

    // Passos por cartão

    private static Passo passo(EstadoImpostos e, Fase f, String id) {
        return e.passos(f).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void iniciarReiniciaOsPassos() {
        EstadoImpostos e = new EstadoImpostos();
        assertEquals(CatalogoDePassos.de(Fase.PLANILHA), e.passos(Fase.PLANILHA));
        e.passo(Fase.PLANILHA, "ler", EstadoPasso.OK, "feito");
        e.passo(Fase.PLANILHA, "gercomp", EstadoPasso.ERRO, "x");
        e.iniciar(Fase.PLANILHA);
        assertEquals(CatalogoDePassos.de(Fase.PLANILHA), e.passos(Fase.PLANILHA));
    }

    @Test
    void avancarParaMarcaAnterioresOk() {
        EstadoImpostos e = new EstadoImpostos();
        e.passo(Fase.REINF, "login", EstadoPasso.EM_CURSO, "");
        e.avancarPara(Fase.REINF, "representar", "CNPJ da unidade");
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "login").estado());
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "captcha").estado()); // PENDENTE anterior também
        Passo atual = passo(e, Fase.REINF, "representar");
        assertEquals(EstadoPasso.EM_CURSO, atual.estado());
        assertEquals("CNPJ da unidade", atual.detalhe());
        assertEquals(EstadoPasso.PENDENTE, passo(e, Fase.REINF, "abrir").estado());
        assertTrue(passo(e, Fase.REINF, "captcha").seu()); // o resto do passo é preservado
    }

    @Test
    void esperandoVoceNaoSomeAteOFluxoAvancar() {
        EstadoImpostos e = new EstadoImpostos();
        e.passo(Fase.REINF, "captcha", EstadoPasso.ESPERANDO_VOCE, "resolva");
        e.aguardarUsuario(Fase.REINF, "captcha");
        assertEquals(EstadoPasso.ESPERANDO_VOCE, passo(e, Fase.REINF, "captcha").estado());
        e.avancarPara(Fase.REINF, "representar", "");
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "captcha").estado());
    }

    @Test
    void reiniciarPassosVoltaDoIdEmDiante() {
        EstadoImpostos e = new EstadoImpostos();
        e.concluirPassos(Fase.REINF);
        e.passo(Fase.REINF, "preencher", EstadoPasso.OK, "2 naturezas");
        e.reiniciarPassos(Fase.REINF, "preencher");
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "abrir").estado());
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "serpro").estado());
        for (String id : List.of("preencher", "enviar", "totalizador")) {
            assertEquals(EstadoPasso.PENDENTE, passo(e, Fase.REINF, id).estado());
            assertEquals("", passo(e, Fase.REINF, id).detalhe());
        }
    }

    @Test
    void paradaMarcaOPassoAtivoComoErroComMotivo() {
        EstadoImpostos e = new EstadoImpostos();
        e.avancarPara(Fase.GUIA_NP, "copiar", "");
        e.parou(Fase.GUIA_NP, "NP", "Copiar a NP, passo Confirmar.", "ER0001");
        Passo p = passo(e, Fase.GUIA_NP, "copiar");
        assertEquals(EstadoPasso.ERRO, p.estado());
        assertEquals("Copiar a NP, passo Confirmar.", p.detalhe());
        assertEquals(EstadoPasso.OK, passo(e, Fase.GUIA_NP, "origem").estado());
        // esperando você também vira erro
        e.avancarPara(Fase.GUIA_NP, "basicos", "");
        e.passo(Fase.GUIA_NP, "basicos", EstadoPasso.ESPERANDO_VOCE, "");
        e.parou(Fase.GUIA_NP, "NP", "motivo B", "");
        assertEquals(EstadoPasso.ERRO, passo(e, Fase.GUIA_NP, "basicos").estado());
        // sem passo ativo: nenhum é marcado
        EstadoImpostos limpo = new EstadoImpostos();
        limpo.parou(Fase.PLANILHA, "T", "P", "M");
        assertTrue(limpo.passos(Fase.PLANILHA).stream().noneMatch(x -> x.estado() == EstadoPasso.ERRO));
    }

    @Test
    void concluirMarcaTudoOk() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.PLANILHA);
        e.passo(Fase.PLANILHA, "gercomp", EstadoPasso.ERRO, "x");
        e.concluir(Fase.PLANILHA);
        assertEquals(EstadoPasso.ERRO, passo(e, Fase.PLANILHA, "gercomp").estado()); // erro não é apagado
        assertEquals(EstadoPasso.OK, passo(e, Fase.PLANILHA, "ler").estado());
        EstadoImpostos f = new EstadoImpostos();
        f.iniciar(Fase.PLANILHA);
        f.concluir(Fase.PLANILHA);
        assertTrue(f.passos(Fase.PLANILHA).stream().allMatch(x -> x.estado() == EstadoPasso.OK));
    }

    @Test
    void passosChamamOGancho() {
        EstadoImpostos e = new EstadoImpostos();
        int[] n = {0};
        e.aoAndar(() -> {
            // fora do bloqueio: ler o estado aqui não pode travar nem falhar
            e.passos(Fase.REINF);
            n[0]++;
        });
        e.passo(Fase.REINF, "login", EstadoPasso.EM_CURSO, "");
        e.avancarPara(Fase.REINF, "abrir", "");
        e.reiniciarPassos(Fase.REINF, "abrir");
        e.concluirPassos(Fase.REINF);
        assertEquals(4, n[0]);
    }

    @Test
    void passosDeUmaUnidadeNaoAparecemNaOutra() {
        EstadoImpostos m = new EstadoImpostos(Unidade.MATRIZ);
        EstadoImpostos s = new EstadoImpostos(Unidade.SECUNDARIA);
        m.passo(Fase.REINF, "login", EstadoPasso.OK, "ok");
        assertEquals(EstadoPasso.PENDENTE, passo(s, Fase.REINF, "login").estado());
    }

    @Test
    void passosDevolvidosSaoCopia() {
        EstadoImpostos e = new EstadoImpostos();
        assertThrows(UnsupportedOperationException.class, () -> e.passos(Fase.REINF).clear());
    }

    @Test
    void aguardarUsuarioConverteEmCursoEmOkEMantemEsperandoVoce() {
        EstadoImpostos e = new EstadoImpostos();
        e.passo(Fase.REINF, "login", EstadoPasso.EM_CURSO, "lendo");
        e.passo(Fase.REINF, "captcha", EstadoPasso.ESPERANDO_VOCE, "resolva");
        e.passo(Fase.GUIA_NP, "guia", EstadoPasso.EM_CURSO, "outro cartão");
        e.aguardarUsuario(Fase.REINF, "resolver");
        assertEquals(EstadoPasso.OK, passo(e, Fase.REINF, "login").estado());
        assertEquals("lendo", passo(e, Fase.REINF, "login").detalhe());
        assertEquals(EstadoPasso.ESPERANDO_VOCE, passo(e, Fase.REINF, "captcha").estado());
        assertEquals(EstadoPasso.EM_CURSO, passo(e, Fase.GUIA_NP, "guia").estado(), "só o cartão que espera");
    }

    @Test
    void retomarVoltaAEmAndamentoSemApagarPassosNemResumo() {
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.REINF);
        e.resumo(Fase.REINF, "histórico");
        e.passo(Fase.REINF, "serpro", EstadoPasso.ESPERANDO_VOCE, "");
        e.aguardarUsuario(Fase.REINF, "abra o SERPRO");
        e.retomar(Fase.REINF);
        assertEquals(Situacao.EM_ANDAMENTO, e.situacao(Fase.REINF));
        assertTrue(e.oQueESeu(Fase.REINF).isEmpty());
        assertEquals("histórico", e.resumo(Fase.REINF).orElseThrow());
        assertEquals(EstadoPasso.ESPERANDO_VOCE, passo(e, Fase.REINF, "serpro").estado());
    }

    @Test
    void refazerVoltaOsPassosAoCatalogo() {
        // cartão PENDENTE (Refazer, Recomeçar do zero) não mostra passos velhos de uma execução anterior
        EstadoImpostos e = new EstadoImpostos();
        e.iniciar(Fase.GUIA_NP);
        e.avancarPara(Fase.GUIA_NP, "copiar", "NP 123");
        e.parou(Fase.GUIA_NP, "Guia", "Copiar a NP", "ER0001");
        e.refazer(Fase.GUIA_NP);
        assertEquals(CatalogoDePassos.de(Fase.GUIA_NP), e.passos(Fase.GUIA_NP));
        assertEquals(Situacao.PENDENTE, e.situacao(Fase.GUIA_NP));
    }

    @Test
    void etapaAtualSegueOAndamentoDoMes() {
        EstadoImpostos e = new EstadoImpostos();
        assertEquals(Fase.PLANILHA, e.etapaAtual());
        e.iniciar(Fase.PLANILHA);
        assertEquals(Fase.PLANILHA, e.etapaAtual());
        e.concluir(Fase.PLANILHA);
        assertEquals(Fase.REINF, e.etapaAtual());
        e.iniciar(Fase.REINF);
        e.parou(Fase.REINF, "Reinf", "Incluir", "erro");
        assertEquals(Fase.REINF, e.etapaAtual(), "parou: continua nela");
        e.concluir(Fase.REINF);
        e.concluir(Fase.DCTFWEB);
        e.concluir(Fase.GUIA_NP);
        assertEquals(Fase.GUIA_NP, e.etapaAtual(), "tudo concluído: a última");
        e.refazer(Fase.PLANILHA);
        assertEquals(Fase.PLANILHA, e.etapaAtual(), "refazer volta para a primeira");
        e.iniciar(Fase.PLANILHA);
        assertEquals(Fase.PLANILHA, e.etapaAtual(), "refazendo a primeira");
        e.concluir(Fase.PLANILHA);
        assertEquals(Fase.REINF, e.etapaAtual(), "a primeira que ficou desatualizada");
    }
}
