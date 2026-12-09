package br.tesouraria.siafi.dh.fluxo;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.regras.RegraDeOrigem;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.core.telas.GarantirUg;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.preenchimento.Conferencia;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DhServiceTest {
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("100.00")));

    private static EntradaDh entrada(String origem) {
        return new EntradaDh("333", origem, "11222333000181", "ACME", "17", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS);
    }

    private static DhService.LeitorNe leitor(String subelemento, String natureza) {
        return new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO DA NE", subelemento, BigDecimal.TEN,
                        BigDecimal.TEN);
            }

            @Override
            public String natureza() {
                return natureza;
            }
        };
    }

    private static final DhService.LocalizadorOrigem ORIGEM_DO_CREDOR = (cnpj, confirmador) -> {
        var origem = new BuscaOrigemService.Origem("2026NP000555", List.of(), false);
        if (confirmador.decidir(origem) == ConfirmadorOrigem.Decisao.CANCELAR) {
            throw new CanceladoPeloUsuarioException();
        }
        return origem;
    };

    private static final DhService.Preenchimento SEM_PREENCHER = (p, t, c, f, obs) -> List.of();

    @Test
    void conferirPorCnpjMontaOResumoComTipoOrigemEAvisos() {
        List<String> infos = new ArrayList<>();
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER);
        Resumo resumo = fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, infos::add);

        assertEquals(TipoDespesa.CONSUMO, resumo.tipo());
        assertTrue(resumo.porCnpj());
        assertFalse(resumo.outroCredor());
        assertEquals("2026NP000555", resumo.pedido().numeroDhOrigem());
        assertEquals("17", resumo.pedido().subelementoEsperado());
        assertEquals(new BigDecimal("100.00"), resumo.soma());
        assertEquals(List.of("NF.5070.ACME"), resumo.numerosDocOrigem());
        assertTrue(resumo.observacao().contains("DESCRICAO DA NE"), resumo.observacao());
        assertTrue(infos.stream().anyMatch(l -> l.startsWith("Tipo de despesa: CONSUMO")), infos.toString());
    }

    @Test
    void conferirGuardaAUgLogadaNaLeituraEFicaVaziaSeNaoLeu() {
        DhService.LeitorNe comUg = new DhService.LeitorNe() {
            @Override public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO DA NE", "Subelemento 17 - ALGO", BigDecimal.TEN,
                        BigDecimal.TEN);
            }
            @Override public String natureza() { return "3.3.90.30"; }
            @Override public Optional<String> ugLogada() { return Optional.of("160001"); }
        };
        Resumo com = new DhService(comUg, ORIGEM_DO_CREDOR, SEM_PREENCHER)
                .conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals("160001", com.leitura().ug());
        Resumo sem = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER)
                .conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals("", sem.leitura().ug());
    }

    @Test
    void conferirPassaANaoOptanteComDeducaoEAOptanteSemElaAoLocalizador() {
        List<RegraDeOrigem> usadas = new ArrayList<>();
        DhService.LocalizadorOrigem localizador = new DhService.LocalizadorOrigem() {
            @Override
            public BuscaOrigemService.Origem achar(String cnpj, ConfirmadorOrigem confirmador) {
                throw new AssertionError("a Conferir passa a regra explícita");
            }

            @Override
            public BuscaOrigemService.Origem achar(String cnpj, TipoDespesa tipo, String ug, RegraDeOrigem regra,
                                                   ConfirmadorOrigem confirmador) {
                usadas.add(regra);
                return new BuscaOrigemService.Origem("2026NP000555", List.of(), false);
            }
        };
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), localizador, SEM_PREENCHER);
        fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        EntradaDh naoOptante = new EntradaDh("333", "-", "11222333000181", "ACME", "17", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS, "", new DadosDeducao("2,2", "6147", "17001"));
        fluxo.conferir(naoOptante, ConfirmadorOrigem.SEMPRE_USAR, l -> { });

        assertEquals(List.of(RegraDeOrigem.OPTANTE, RegraDeOrigem.NAO_OPTANTE), usadas);
    }

    @Test
    void conferirComDhInformadaNaoBuscaOrigemENaoExigeTipo() {
        DhService.LocalizadorOrigem nunca = (cnpj, c) -> {
            throw new AssertionError("não deveria buscar origem");
        };
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "9.9.9.99"), nunca, SEM_PREENCHER);
        Resumo resumo = fluxo.conferir(entrada("2026NP000555"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });

        assertNull(resumo.tipo());
        assertFalse(resumo.porCnpj());
        assertEquals("2026NP000555", resumo.pedido().numeroDhOrigem());
    }

    @Test
    void entradaInvalidaParaAntesDeLerOSiafi() {
        DhService.LeitorNe nunca = new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                throw new AssertionError("não deveria abrir o CONNE");
            }

            @Override
            public String natureza() {
                throw new AssertionError();
            }
        };
        EntradaDh invalida = new EntradaDh("abc", "-", "11222333000181", "ACME", "17", null,
                LocalDate.of(2026, 10, 7), NFS);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DhService(nunca, ORIGEM_DO_CREDOR, SEM_PREENCHER)
                        .conferir(invalida, ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        assertTrue(e.onde().contains("Nada foi aberto no SIAFI"), e.onde());
    }

    private static DhService.LeitorNe leitorComFavorecidoEValor(String documento, BigDecimal aLiquidar) {
        return new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO DA NE", "Subelemento 17 - ALGO",
                        BigDecimal.TEN, aLiquidar);
            }

            @Override
            public String natureza() {
                return "3.3.90.30";
            }

            @Override
            public Optional<ConneReader.Favorecido> favorecido() {
                return Optional.of(new ConneReader.Favorecido(documento, "OUTRA EMPRESA"));
            }
        };
    }

    private static ConfirmadorOrigem confirmadorDeAviso(List<String> avisos, boolean resposta) {
        return new ConfirmadorOrigem() {
            @Override
            public Decisao decidir(BuscaOrigemService.Origem origem) {
                return Decisao.USAR;
            }

            @Override
            public boolean confirmarAviso(String aviso) {
                avisos.add(aviso);
                return resposta;
            }
        };
    }

    @Test
    void favorecidoDaNeDiferenteDoCnpjPedeConfirmacaoECancelaSeRecusar() {
        List<String> avisos = new ArrayList<>();
        DhService fluxo = new DhService(leitorComFavorecidoEValor("99888777000166", BigDecimal.TEN),
                ORIGEM_DO_CREDOR, SEM_PREENCHER);
        assertThrows(CanceladoPeloUsuarioException.class,
                () -> fluxo.conferir(entrada("-"), confirmadorDeAviso(avisos, false), l -> { }));
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("favorecido"), avisos.get(0));
    }

    @Test
    void resumoTrazAsLeiturasDoConneParaOsDadosLocais() {
        DhService fluxo = new DhService(leitorComFavorecidoEValor("11222333000181", new BigDecimal("1234.56")),
                ORIGEM_DO_CREDOR, SEM_PREENCHER);
        Resumo resumo = fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals(new BigDecimal("1234.56"), resumo.leitura().valorALiquidar());
        assertEquals("11222333000181", resumo.leitura().documentoFavorecido());
        assertEquals("OUTRA EMPRESA", resumo.leitura().nomeFavorecido());
    }

    @Test
    void resumoCriadoSemLeituraTemLeituraVazia() {
        Resumo base = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER)
                .conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        Resumo r = new Resumo(base.pedido(), null, false, false, List.of());
        assertEquals("", r.leitura().nomeFavorecido());
        assertNull(r.leitura().valorALiquidar());
    }

    @Test
    void favorecidoIgualAoCnpjNaoPergunta() {
        List<String> avisos = new ArrayList<>();
        DhService fluxo = new DhService(leitorComFavorecidoEValor("11222333000181", BigDecimal.TEN),
                ORIGEM_DO_CREDOR, SEM_PREENCHER);
        fluxo.conferir(entrada("-"), confirmadorDeAviso(avisos, false), l -> { });
        assertTrue(avisos.isEmpty());
    }

    @Test
    void valorALiquidarZeradoPedeConfirmacaoEContinuaSeAceitar() {
        List<String> avisos = new ArrayList<>();
        DhService fluxo = new DhService(leitorComFavorecidoEValor("11222333000181", BigDecimal.ZERO),
                ORIGEM_DO_CREDOR, SEM_PREENCHER);
        fluxo.conferir(entrada("-"), confirmadorDeAviso(avisos, true), l -> { });
        assertEquals(1, avisos.size());
        assertTrue(avisos.get(0).contains("zerado"), avisos.get(0));
    }

    @Test
    void subelementoVazioUsaODaNeSemConferir() {
        EntradaDh semSubelemento = new EntradaDh("333", "-", "11222333000181", "ACME", "", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS);
        DhService fluxo = new DhService(leitor("Subelemento 37 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER);
        Resumo resumo = fluxo.conferir(semSubelemento, ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals("37", resumo.pedido().subelementoEsperado());
    }

    @Test
    void subelementoDiferenteDoConnePara() {
        DhService fluxo = new DhService(leitor("Subelemento 37 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        assertTrue(e.onde().contains("subelemento"), e.onde());
    }

    @Test
    void tipoNaoSuportadoNoModoPorCnpjPara() {
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.37"), ORIGEM_DO_CREDOR, SEM_PREENCHER);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        assertTrue(e.onde().contains("não é suportado"), e.onde());
    }

    @Test
    void cancelarNaOrigemPropagaCanceladoPeloUsuario() {
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, SEM_PREENCHER);
        assertThrows(CanceladoPeloUsuarioException.class,
                () -> fluxo.conferir(entrada("-"), o -> ConfirmadorOrigem.Decisao.CANCELAR, l -> { }));
    }

    @Test
    void origemDeOutroCredorFicaMarcadaNoResumo() {
        DhService.LocalizadorOrigem outro = (cnpj, c) -> new BuscaOrigemService.Origem("2026NP000400",
                List.of("Nenhuma NP Optante do credor serviu."), true);
        Resumo resumo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), outro, SEM_PREENCHER)
                .conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(resumo.outroCredor());
        assertEquals("Nenhuma NP Optante do credor serviu.", resumo.avisos().get(0));
    }

    @Test
    void preencherEntregaCadaTelaAoObservadorNaOrdem() {
        List<String> chamadas = new ArrayList<>();
        DhService.Preenchimento falso = (pedido, tipo, porCnpj, forcada, obs) -> {
            chamadas.add(tipo + "/" + porCnpj + "/" + forcada);
            obs.accept(new ResultadoTela("Copiar de", List.of()));
            obs.accept(new ResultadoTela("Dados Básicos",
                    List.of(new Conferencia("x", "a", "b", Conferencia.Nivel.OK))));
            return List.of();
        };
        DhService fluxo = new DhService(leitor("Subelemento 17 - ALGO", "3.3.90.30"), ORIGEM_DO_CREDOR, falso);
        Resumo resumo = fluxo.conferir(entrada("-"), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        List<String> telas = new ArrayList<>();
        fluxo.preencher(resumo, r -> telas.add(r.tela()));

        assertEquals(List.of("Copiar de", "Dados Básicos"), telas);
        assertEquals(List.of("CONSUMO/true/false"), chamadas);
        fluxo.comTrocaForcada().preencher(resumo, r -> { });
        assertEquals("CONSUMO/true/true", chamadas.get(1));
    }

    @Test
    void naturezaIlegivelNoModoMesmaNeViraInfoSemParar() {
        List<String> linhas = new ArrayList<>();
        Optional<TipoDespesa> tipo = DhService.tipoDeDespesa(() -> {
            throw new ParadaNoSiafiException("Não encontrei a Natureza da Despesa.", null);
        }, false, linhas::add);
        assertTrue(tipo.isEmpty());
        assertTrue(linhas.get(0).startsWith("[info]"), linhas.toString());
    }

    @Test
    void naturezaIlegivelNoModoPorCnpjPara() {
        assertThrows(ParadaNoSiafiException.class, () -> DhService.tipoDeDespesa(() -> {
            throw new ParadaNoSiafiException("Não encontrei a Natureza da Despesa.", null);
        }, true, l -> { }));
    }

    @Test
    void subelementoIgualAoDoConneIgnoraZerosAEsquerda() {
        assertTrue(DhService.conferirSubelemento("07", "Subelemento 7 - ALGO").isEmpty());
        assertTrue(DhService.conferirSubelemento("17", "Subelemento 37 - ALGO").isPresent());
        assertTrue(DhService.conferirSubelemento("17", "sem codigo").isPresent());
    }

    // ---- Fase C: "UG da nota" ----

    private static EntradaDh entradaComUg(String ug) {
        return new EntradaDh("333", "-", "11222333000181", "ACME", "17", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS, ug);
    }

    /** O SIAFI falso: grava a ordem das chamadas e a UG atual; {@code garantir} usa a confirmação do usuário. */
    private static final class UgFalsa implements DhService.UgDoSiafi {
        final List<String> ordem;
        String atual;
        UgFalsa(List<String> ordem, String atual) { this.ordem = ordem; this.atual = atual; }

        @Override public void garantir(String ugDesejada, GarantirUg.ConfirmacaoDeUg confirmacao) {
            ordem.add("garantir");
            if (!atual.equals(ugDesejada)) {
                if (!confirmacao.confirmar(atual, ugDesejada)) {
                    throw new ParadaNoSiafiException("Trocar UG, confirmar a troca: Troca de UG cancelada por você; nada foi trocado", null);
                }
                atual = ugDesejada;
            }
        }

        @Override public String atual() { return atual; }
    }

    private static DhService fluxoComUg(List<String> ordem, UgFalsa ug) {
        DhService.LeitorNe base = leitor("Subelemento 17 - ALGO", "3.3.90.30");
        DhService.LeitorNe leitor = new DhService.LeitorNe() {
            @Override public ConneReader.DadosNE ler(NumeroNE ne) { ordem.add("conne"); return base.ler(ne); }
            @Override public String natureza() { return base.natureza(); }
        };
        return new DhService(leitor, ORIGEM_DO_CREDOR, (p, t, c, f, obs) -> { ordem.add("preencher"); return List.of(); }, ug);
    }

    private static ConfirmadorOrigem confirmadorDaUg(boolean resposta, List<String> perguntas) {
        return new ConfirmadorOrigem() {
            @Override public Decisao decidir(BuscaOrigemService.Origem o) { return Decisao.USAR; }
            @Override public boolean confirmarTrocaDeUg(String atual, String desejada) {
                perguntas.add(atual + ">" + desejada);
                return resposta;
            }
        };
    }

    @Test
    void ugDaNotaVaziaNaoChamaAGarantia() {
        List<String> ordem = new ArrayList<>();
        fluxoComUg(ordem, new UgFalsa(ordem, "160777")).conferir(entradaComUg(""), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals(List.of("conne"), ordem);
    }

    @Test
    void ugDaNotaDiferenteGaranteEPerguntaAntesDeLerOConne() {
        List<String> ordem = new ArrayList<>();
        List<String> perguntas = new ArrayList<>();
        Resumo r = fluxoComUg(ordem, new UgFalsa(ordem, "160777"))
                .conferir(entradaComUg("167777"), confirmadorDaUg(true, perguntas), x -> { });
        assertEquals(List.of("garantir", "conne"), ordem);
        assertEquals(List.of("160777>167777"), perguntas);
        assertEquals("167777", r.ugDaNota());
    }

    @Test
    void negarATrocaParaAConferirSemLerNada() {
        List<String> ordem = new ArrayList<>();
        assertThrows(ParadaNoSiafiException.class, () -> fluxoComUg(ordem, new UgFalsa(ordem, "160777"))
                .conferir(entradaComUg("167777"), confirmadorDaUg(false, new ArrayList<>()), x -> { }));
        assertEquals(List.of("garantir"), ordem);
    }

    @Test
    void ugDaNotaInvalidaParaAntesDeAbrirQualquerTela() {
        List<String> ordem = new ArrayList<>();
        assertThrows(ParadaNoSiafiException.class, () -> fluxoComUg(ordem, new UgFalsa(ordem, "160777"))
                .conferir(entradaComUg("16x"), ConfirmadorOrigem.SEMPRE_USAR, x -> { }));
        assertEquals(List.of(), ordem);
    }

    @Test
    void preencherParaSeAUgMudouDepoisDaConferir() {
        List<String> ordem = new ArrayList<>();
        UgFalsa ug = new UgFalsa(ordem, "160777");
        DhService fluxo = fluxoComUg(ordem, ug);
        Resumo r = fluxo.conferir(entradaComUg("160777"), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        ug.atual = "167777"; // alguém trocou a UG no SIAFI entre a Conferir e o Preencher
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> fluxo.preencher(r, x -> { }));
        assertFalse(ordem.contains("preencher"));
        assertFalse(e.getMessage().matches("(?s).*\\d{6}.*"), e.getMessage());
    }

    @Test
    void preencherSemUgDaNotaNaoConfereAUg() {
        List<String> ordem = new ArrayList<>();
        UgFalsa ug = new UgFalsa(ordem, "160777");
        DhService fluxo = fluxoComUg(ordem, ug);
        Resumo r = fluxo.conferir(entradaComUg(""), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        ug.atual = "167777";
        fluxo.preencher(r, x -> { });
        assertTrue(ordem.contains("preencher"));
    }

    @Test
    void preencherComAUgDaConferirSegue() {
        List<String> ordem = new ArrayList<>();
        UgFalsa ug = new UgFalsa(ordem, "160777");
        DhService fluxo = fluxoComUg(ordem, ug);
        Resumo r = fluxo.conferir(entradaComUg("160777"), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        fluxo.preencher(r, x -> { });
        assertTrue(ordem.contains("preencher"));
    }

    @Test
    void confirmadorPadraoNaoTrocaAUg() {
        assertFalse(ConfirmadorOrigem.SEMPRE_USAR.confirmarTrocaDeUg("160777", "167777"));
    }
}
