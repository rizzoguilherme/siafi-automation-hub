package br.tesouraria.siafi.dh.fluxo;

import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.LinhaPco;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Divisão do valor entre subelementos e NEs no Conferir (sem SIAFI: leitor falso). */
class DhServiceDivisaoTest {
    private static final List<NotaFiscal> NFS =
            List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("92.00")));

    private static ConneReader.SubelementoLido sub(String codigo, String total) {
        return new ConneReader.SubelementoLido(codigo, "Subelemento " + codigo + " - ALGO", new BigDecimal(total),
                new BigDecimal(total));
    }

    /** NE 333 com os subelementos 26 (60,00) e 42 (32,00); a NE 334 tem só o 07 (50,00). */
    private static DhService servico(List<String> lidas) {
        DhService.LeitorNe leitor = new DhService.LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                lidas.add(ne.formatado());
                if (ne.numero() == 334) {
                    return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO 334", "Subelemento 07 - OUTRO",
                            new BigDecimal("50.00"), new BigDecimal("50.00"));
                }
                List<ConneReader.SubelementoLido> subs = List.of(sub("26", "60.00"), sub("42", "32.00"));
                return new ConneReader.DadosNE(ne.formatado(), "DESCRICAO 333", subs.get(0).titulo(),
                        new BigDecimal("92.00"), new BigDecimal("92.00"), subs);
            }

            @Override
            public String natureza() {
                return "3.3.90.30";
            }

            @Override
            public Optional<ConneReader.TipoNe> tipoDaNe() {
                return Optional.of(ConneReader.TipoNe.GLOBAL);
            }
        };
        DhService.LocalizadorOrigem origem = (cnpj, confirmador) -> new BuscaOrigemService.Origem("2026NP000555", List.of(), false);
        return new DhService(leitor, origem, (p, t, c, f, obs) -> List.of());
    }

    private static EntradaDh entrada(List<EntradaDh.LinhaDivisao> divisao) {
        return new EntradaDh("2026NE000333", "-", "11222333000181", "ACME", "", LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 7), NFS, "", null, divisao);
    }

    private static EntradaDh.LinhaDivisao linha(String ne, String sub, String valor) {
        return new EntradaDh.LinhaDivisao(ne, sub, new BigDecimal(valor));
    }

    @Test
    void neComVariosSubelementosSemDivisaoPedeADivisaoSemAbrirOIncdh() {
        DivisaoNecessariaException e = assertThrows(DivisaoNecessariaException.class,
                () -> servico(new ArrayList<>()).conferir(entrada(List.of()), ConfirmadorOrigem.SEMPRE_USAR, x -> { }));
        assertEquals(List.of("26", "42"), e.subelementos().stream().map(ConneReader.SubelementoLido::codigo).toList());
        assertEquals("2026NE000333", e.ne().formatado());
    }

    @Test
    void divisaoEntreDoisSubelementosDaMesmaNeViraDuasLinhas() {
        Resumo r = servico(new ArrayList<>()).conferir(
                entrada(List.of(linha("", "26", "60.00"), linha("", "42", "32.00"))),
                ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals(List.of("26", "42"), r.pedido().linhas().stream().map(LinhaPco::subelemento).toList());
        assertEquals(new BigDecimal("92.00"), r.soma());
        assertTrue(r.pedido().dividido());
        assertTrue(r.avisos().stream().anyMatch(a -> a.contains("dividido entre 2 subelementos")), r.avisos().toString());
    }

    @Test
    void subelementoQueANeNaoTemPara() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> servico(new ArrayList<>()).conferir(
                entrada(List.of(linha("", "26", "60.00"), linha("", "99", "32.00"))),
                ConfirmadorOrigem.SEMPRE_USAR, x -> { }));
        assertTrue(e.getMessage().contains("não tem o subelemento 99"), e.getMessage());
    }

    @Test
    void somaDaDivisaoDiferenteDasNfsPara() {
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> servico(new ArrayList<>()).conferir(
                entrada(List.of(linha("", "26", "60.00"), linha("", "42", "30.00"))),
                ConfirmadorOrigem.SEMPRE_USAR, x -> { }));
        assertTrue(e.getMessage().contains("soma da divisão"), e.getMessage());
    }

    @Test
    void divisaoEntreDuasNesLeAOutraNeEListaAsDuasNaObservacao() {
        List<String> lidas = new ArrayList<>();
        Resumo r = servico(lidas).conferir(
                entrada(List.of(linha("", "26", "60.00"), linha("2026NE000334", "07", "32.00"))),
                ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals(List.of("2026NE000333", "2026NE000334"), lidas);
        assertTrue(r.observacao().contains(" // 2026NE000333 2026NE000334 // NF: 5070 // "), r.observacao());
        assertEquals(2, r.pedido().nes().size());
    }

    @Test
    void naoExigeDivisaoQuandoANeTemUmSubelementoSo() {
        DhService.LeitorNe leitor = new DhService.LeitorNe() {
            @Override public ConneReader.DadosNE ler(NumeroNE ne) {
                return new ConneReader.DadosNE(ne.formatado(), "D", "Subelemento 17 - ALGO", new BigDecimal("92.00"),
                        new BigDecimal("92.00"));
            }
            @Override public String natureza() { return "3.3.90.30"; }
        };
        DhService.LocalizadorOrigem origem = (cnpj, confirmador) -> new BuscaOrigemService.Origem("2026NP000555", List.of(), false);
        Resumo r = new DhService(leitor, origem, (p, t, c, f, obs) -> List.of())
                .conferir(entrada(List.of()), ConfirmadorOrigem.SEMPRE_USAR, x -> { });
        assertEquals(1, r.pedido().linhas().size());
        assertEquals(Map.of("17", 1).size(), 1);
        assertEquals("17", r.pedido().linhas().get(0).subelemento());
    }
}
