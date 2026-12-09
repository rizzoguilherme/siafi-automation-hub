package br.tesouraria.siafi.dh.fluxo;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.regras.RegraDeOrigem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Conferir do Não Optante: a dedução chega ao pedido, o resumo mostra receita e líquido, e serviço para antes de escrever. */
class DhServiceNaoOptanteTest {
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("240.00")));
    private static final DadosDeducao DEDUCAO = new DadosDeducao("2,2", "6147", "17001");
    private static final String AVISO_FIXO = "Código, Natureza e Recolhedor da aba Dedução serão conferidos";

    private static EntradaDh entrada(DadosDeducao deducao) {
        return new EntradaDh("333", "2026NP000555", "11222333000181", "ACME", "17", LocalDate.of(2026, 11, 23),
                LocalDate.of(2026, 10, 7), NFS, "", deducao);
    }

    private static DhService.LeitorNe leitor(String natureza) {
        return new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO DA NE", "Subelemento 17 - ALGO", BigDecimal.TEN,
                        BigDecimal.TEN);
            }

            @Override
            public String natureza() {
                return natureza;
            }
        };
    }

    /** Origem informada (2026NP000555), então o localizador nunca é chamado: se for, o teste falha. */
    private static final DhService.LocalizadorOrigem NUNCA = (cnpj, confirmador) -> {
        throw new AssertionError("a origem informada não passa pelo localizador");
    };

    private static void assertValor(String esperado, BigDecimal lido) {
        assertEquals(0, new BigDecimal(esperado).compareTo(lido), "esperado " + esperado + ", lido " + lido);
    }

    @Test
    void conferirGuardaADeducaoNoPedidoEMostraReceitaELiquido() {
        Resumo r = new DhService(leitor("3.3.90.30"), NUNCA, (p, t, c, f, o) -> List.of())
                .conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(r.naoOptante());
        assertEquals(DEDUCAO, r.pedido().deducao());
        assertValor("5.28", r.valorDaReceita());
        assertValor("234.72", r.liquido());
        assertTrue(r.avisos().stream().anyMatch(a -> a.startsWith(AVISO_FIXO)), r.avisos().toString());
    }

    @Test
    void optanteNaoGuardaDeducaoNemReceitaNemAvisoFixo() {
        Resumo r = new DhService(leitor("3.3.90.30"), NUNCA, (p, t, c, f, o) -> List.of())
                .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertFalse(r.naoOptante());
        assertNull(r.pedido().deducao());
        assertNull(r.valorDaReceita());
        assertNull(r.liquido());
        assertTrue(r.avisos().stream().noneMatch(a -> a.contains(AVISO_FIXO)), r.avisos().toString());
    }

    @Test
    void servicoComNaoOptanteAgoraPassaNoConferir() {
        Resumo r = new DhService(leitor("3.3.90.39"), NUNCA, (p, t, c, f, o) -> List.of())
                .conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(r.naoOptante());
        assertEquals(DEDUCAO, r.pedido().deducao());
    }

    @Test
    void elementoSemTipoConhecidoComNaoOptanteTambemParaNoConferir() {
        AtomicInteger escritas = new AtomicInteger();
        DhService.Preenchimento preenche = (p, t, c, f, o) -> {
            escritas.incrementAndGet();
            return List.of();
        };
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new DhService(leitor("3.3.90.33"), NUNCA, preenche)
                .conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        assertEquals("Não Optante só é suportado para os elementos 30, 52, 35, 39 e 40.", e.onde());
        assertEquals(0, escritas.get());
    }

    /** Localizador que só conta a conferência da origem informada; a busca por CNPJ não pode ser chamada. */
    private static final class LocalizadorInformado implements DhService.LocalizadorOrigem {
        int conferencias;
        String numeroConferido;
        int anoConferido;
        RegraDeOrigem regraConferida;
        String credorExigido = "(não chamado)";
        private final String recusa;

        LocalizadorInformado(String recusa) {
            this.recusa = recusa;
        }

        @Override
        public BuscaOrigemService.Origem achar(String cnpj, ConfirmadorOrigem confirmador) {
            throw new AssertionError("a origem informada não passa pela busca por CNPJ");
        }

        @Override
        public List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra, String ug, String credor) {
            credorExigido = credor;
            return conferirInformada(numeroDh, ano, regra);
        }

        @Override
        public List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra) {
            conferencias++;
            numeroConferido = numeroDh;
            anoConferido = ano;
            regraConferida = regra;
            if (recusa != null) {
                throw new ParadaNoSiafiException(recusa, null);
            }
            return List.of();
        }
    }

    @Test
    void naoOptanteComOrigemInformadaPassaPelaConferenciaComARegraNaoOptante() {
        LocalizadorInformado localizador = new LocalizadorInformado(null);

        Resumo r = new DhService(leitor("3.3.90.30"), localizador, (p, t, c, f, o) -> List.of())
                .conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { });

        assertEquals(1, localizador.conferencias);
        assertEquals("2026NP000555", localizador.numeroConferido);
        assertEquals(2026, localizador.anoConferido);
        assertEquals(RegraDeOrigem.NAO_OPTANTE, localizador.regraConferida);
        assertEquals("2026NP000555", r.pedido().numeroDhOrigem());
    }

    @Test
    void naoOptanteComOrigemInformadaRecusadaParaAntesDeQualquerEscrita() {
        LocalizadorInformado localizador = new LocalizadorInformado("A DH 2026NP000555 foi recusada: motivo X.");
        AtomicInteger escritas = new AtomicInteger();
        DhService.Preenchimento preenche = (p, t, c, f, o) -> {
            escritas.incrementAndGet();
            return List.of();
        };

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new DhService(leitor("3.3.90.30"),
                localizador, preenche).conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));

        assertEquals("A DH 2026NP000555 foi recusada: motivo X.", e.onde());
        assertEquals(0, escritas.get());
    }

    @Test
    void optanteComOrigemInformadaNaoChamaAConferenciaNaoOptante() {
        // Regressão: o fluxo Optante não pode tocar a conferência Não Optante (se tocar, a recusa abaixo aparece).
        LocalizadorInformado localizador = new LocalizadorInformado("a conferência Não Optante não devia rodar");

        Resumo r = new DhService(leitor("3.3.90.30"), localizador, (p, t, c, f, o) -> List.of())
                .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { });

        assertEquals(0, localizador.conferencias);
        assertEquals("2026NP000555", r.pedido().numeroDhOrigem());
    }

    @Test
    void pedidoNaoOptanteCalculaReceitaELiquidoComABaseBruta() {
        PedidoDh pedido = new PedidoDh(NumeroNE.interpretar("333", 2026).orElseThrow(), "2026NP000555", "11222333000181",
                "ACME", "DESCRICAO DA NE", "17", NFS, LocalDate.of(2026, 11, 23), LocalDate.of(2026, 10, 7), DEDUCAO);
        assertTrue(pedido.naoOptante());
        assertValor("240.00", pedido.total());
        assertValor("5.28", pedido.valorDaReceita());
        assertValor("234.72", pedido.liquido());
    }

    private static DhService.LeitorNe leitorDoTipo(ConneReader.TipoNe tipo, String aLiquidar) {
        return new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO DA NE", "Subelemento 17 - ALGO", BigDecimal.TEN,
                        new BigDecimal(aLiquidar));
            }

            @Override
            public String natureza() {
                return "3.3.90.30";
            }

            @Override
            public java.util.Optional<ConneReader.TipoNe> tipoDaNe() {
                return java.util.Optional.ofNullable(tipo);
            }
        };
    }

    @Test
    void neOrdinariaComNfsDiferentesDoValorALiquidarParaAntesDeEscrever() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> new DhService(leitorDoTipo(ConneReader.TipoNe.ORDINARIO, "239.99"), NUNCA, (p, t, c, f, o) -> List.of())
                        .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        assertTrue(e.onde().contains("Ordinário") && e.onde().contains("240.00") && e.onde().contains("239.99"), e.onde());
    }

    @Test
    void neOrdinariaComNfsIguaisAoValorALiquidarSegue() {
        Resumo r = new DhService(leitorDoTipo(ConneReader.TipoNe.ORDINARIO, "240.0"), NUNCA, (p, t, c, f, o) -> List.of())
                .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(r.avisos().stream().noneMatch(a -> a.contains("Tipo da NE")), r.avisos().toString());
    }

    @Test
    void neGlobalOuEstimativoNaoExigeSomaIgual() {
        for (ConneReader.TipoNe tipo : new ConneReader.TipoNe[] {ConneReader.TipoNe.GLOBAL, ConneReader.TipoNe.ESTIMATIVO}) {
            assertNotNull(new DhService(leitorDoTipo(tipo, "1000"), NUNCA, (p, t, c, f, o) -> List.of())
                    .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { }));
        }
    }

    @Test
    void tipoDaNeNaoLidoSoAvisa() {
        Resumo r = new DhService(leitorDoTipo(null, "1000"), NUNCA, (p, t, c, f, o) -> List.of())
                .conferir(entrada(null), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(r.avisos().stream().anyMatch(a -> a.contains("Tipo da NE")), r.avisos().toString());
    }

    @Test
    void origemInformadaComCodigoOuNaturezaVaziosExigeOMesmoCnpjDoPedido() {
        LocalizadorInformado vazios = new LocalizadorInformado(null);
        new DhService(leitor("3.3.90.30"), vazios, (p, t, c, f, o) -> List.of())
                .conferir(entrada(new DadosDeducao("2,2", "", "")), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals("11222333000181", vazios.credorExigido);

        LocalizadorInformado soNatureza = new LocalizadorInformado(null);
        new DhService(leitor("3.3.90.30"), soNatureza, (p, t, c, f, o) -> List.of())
                .conferir(entrada(new DadosDeducao("2,2", "6147", "")), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals("11222333000181", soNatureza.credorExigido);

        LocalizadorInformado preenchidos = new LocalizadorInformado(null);
        new DhService(leitor("3.3.90.30"), preenchidos, (p, t, c, f, o) -> List.of())
                .conferir(entrada(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals("", preenchidos.credorExigido, "com os dois digitados, o credor da origem não importa");
    }

    private static EntradaDh entradaPorCnpj(DadosDeducao deducao) {
        return new EntradaDh("333", "-", "11222333000181", "ACME", "17", LocalDate.of(2026, 11, 23),
                LocalDate.of(2026, 10, 7), NFS, "", deducao);
    }

    private static DhService.LocalizadorOrigem achaOrigem(boolean outroCredor) {
        return new DhService.LocalizadorOrigem() {
            @Override
            public BuscaOrigemService.Origem achar(String cnpj, ConfirmadorOrigem confirmador) {
                throw new AssertionError("a Conferir passa a regra explícita");
            }

            @Override
            public BuscaOrigemService.Origem achar(String cnpj, br.tesouraria.siafi.dh.regras.TipoDespesa tipo, String ug,
                                                   RegraDeOrigem regra, ConfirmadorOrigem confirmador) {
                return new BuscaOrigemService.Origem("2026NP000400", List.of(), outroCredor);
            }
        };
    }

    @Test
    void buscaPorCnpjComCodigoVazioEOrigemDeOutroCredorParaAntesDoIncdh() {
        AtomicInteger escritas = new AtomicInteger();
        DhService.Preenchimento preenche = (p, t, c, f, o) -> {
            escritas.incrementAndGet();
            return List.of();
        };

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> new DhService(leitor("3.3.90.30"),
                achaOrigem(true), preenche).conferir(entradaPorCnpj(new DadosDeducao("2,2", "", "17001")),
                ConfirmadorOrigem.SEMPRE_USAR, l -> { }));

        assertEquals(DhService.RECUSA_DEDUCAO_DE_OUTRO_CNPJ, e.onde());
        assertEquals(0, escritas.get());
    }

    @Test
    void buscaPorCnpjComCodigoVazioEOrigemDoMesmoCredorSegue() {
        Resumo r = new DhService(leitor("3.3.90.30"), achaOrigem(false), (p, t, c, f, o) -> List.of())
                .conferir(entradaPorCnpj(new DadosDeducao("2,2", "", "")), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertEquals("2026NP000400", r.pedido().numeroDhOrigem());
    }

    @Test
    void buscaPorCnpjComCodigoENaturezaDigitadosAceitaOrigemDeOutroCredor() {
        Resumo r = new DhService(leitor("3.3.90.30"), achaOrigem(true), (p, t, c, f, o) -> List.of())
                .conferir(entradaPorCnpj(DEDUCAO), ConfirmadorOrigem.SEMPRE_USAR, l -> { });
        assertTrue(r.outroCredor());
    }
}
