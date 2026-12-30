package br.tesouraria.siafi.app.ui.lancadas;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.dados.CredorRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;
import br.tesouraria.siafi.dh.dados.InMemoryDhLancadaRepository;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DhsLancadasViewTest {
    private static final String CNPJ = "11222333000181";
    private static final String OUTRO = "99888777000166";

    private final InMemoryDhLancadaRepository dhs = new InMemoryDhLancadaRepository(
            Clock.fixed(Instant.parse("2026-10-13T15:00:00Z"), ZoneOffset.UTC));

    private final CredorRepository credores = new CredorRepository() {
        @Override public Optional<String> apelido(String cnpj) { return CNPJ.equals(cnpj) ? Optional.of("ACME") : Optional.empty(); }
        @Override public void salvarApelido(String cnpj, String apelido) { }
        @Override public void salvarNome(String cnpj, String nome) { }
        @Override public Optional<String> nome(String cnpj) { return Optional.empty(); }
    };

    private long dh(int ne, String cnpj, String nf, String valor) {
        return dhs.registrarPreenchida(new PedidoDh(new NumeroNE(2026, ne), "2026NP000100", cnpj, "ACME", "DESCRICAO",
                "17", List.of(new NotaFiscal(nf, LocalDate.of(2026, 10, 1), new BigDecimal(valor))),
                LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 12)));
    }

    private static PedidoDh pedido(int ne, String cnpj, String nf) {
        return new PedidoDh(new NumeroNE(2026, ne), "2026NP000100", cnpj, "ACME", "DESCRICAO", "17",
                List.of(new NotaFiscal(nf, LocalDate.of(2026, 10, 1), new BigDecimal("10.00"))),
                LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 12));
    }

    private DhsLancadasView tela() throws Exception {
        return tela(dhs);
    }

    private DhsLancadasView tela(DhLancadaRepository fonte) throws Exception {
        return FxTeste.naThread(() -> {
            DhsLancadasView t = new DhsLancadasView(fonte, credores, Runnable::run, Runnable::run);
            t.atualizar();
            return t;
        });
    }

    private static void escolher(DhsLancadasView t, int indice) throws Exception {
        FxTeste.naThread(() -> { t.tabela().getSelectionModel().select(indice); return null; });
    }

    private static List<String> textoDaLinha(DhsLancadasView t, int indice) throws Exception {
        return FxTeste.naThread(() -> {
            var l = t.tabela().getItems().get(indice);
            return List.of(l.credor(), l.dh().ne(), l.dh().situacao().texto(), l.dh().np() == null ? "" : l.dh().np());
        });
    }

    @Test
    void mostraAsDhsDaMaisNovaParaAMaisAntigaComApelidoOuCnpj() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dh(301, CNPJ, "1", "8400.00");
        dh(333, OUTRO, "2", "1250.00");
        DhsLancadasView t = tela();
        assertEquals(2, FxTeste.naThread(() -> t.tabela().getItems().size()));
        assertEquals(List.of("99.888.777/0001-66", "2026NE000333", "preenchida", ""), textoDaLinha(t, 0));
        assertEquals(List.of("ACME", "2026NE000301", "preenchida", ""), textoDaLinha(t, 1));
    }

    @Test
    void osBotoesSeguemASituacaoDaDhEscolhida() throws Exception {
        assumeTrue(FxTeste.disponivel());
        long registrada = dh(1, CNPJ, "1", "1.00");
        dhs.informarNp(registrada, "2026NP000555");
        dhs.marcarNaoRegistrada(dh(2, CNPJ, "2", "1.00"));
        dh(3, CNPJ, "3", "1.00");
        DhsLancadasView t = tela(); // a lista: preenchida (3), não registrada (2), registrada (1)
        assertTrue(FxTeste.naThread(() -> t.botaoInformarNp().isDisable()), "nada escolhido");
        assertTrue(FxTeste.naThread(() -> t.botaoNaoRegistrada().isDisable()), "nada escolhido");
        assertTrue(FxTeste.naThread(() -> t.botaoApagar().isDisable()), "nada escolhido");

        escolher(t, 0); // preenchida: tudo liberado
        assertFalse(FxTeste.naThread(() -> t.botaoInformarNp().isDisable()));
        assertFalse(FxTeste.naThread(() -> t.botaoNaoRegistrada().isDisable()));
        assertFalse(FxTeste.naThread(() -> t.botaoApagar().isDisable()));
        escolher(t, 1); // não registrada: dá para informar a NP (registrou depois) ou apagar, não marcar de novo
        assertFalse(FxTeste.naThread(() -> t.botaoInformarNp().isDisable()));
        assertTrue(FxTeste.naThread(() -> t.botaoNaoRegistrada().isDisable()));
        assertFalse(FxTeste.naThread(() -> t.botaoApagar().isDisable()));
        escolher(t, 2); // registrada: corrigir a NP, tirar a NP (não registrada) ou apagar
        assertFalse(FxTeste.naThread(() -> t.botaoInformarNp().isDisable()));
        assertFalse(FxTeste.naThread(() -> t.botaoNaoRegistrada().isDisable()));
        assertFalse(FxTeste.naThread(() -> t.botaoApagar().isDisable()));
    }

    @Test
    void informarNpRegistraADhEMostraANpNaTabela() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dh(333, CNPJ, "5070", "1250.00");
        DhsLancadasView t = tela();
        escolher(t, 0);
        FxTeste.naThread(() -> { t.campoNp().setText("2026NP000555"); t.botaoInformarNp().fire(); return null; });

        assertEquals(List.of("ACME", "2026NE000333", "registrada", "2026NP000555"), textoDaLinha(t, 0));
        assertTrue(FxTeste.naThread(t::mensagem).contains("agora está registrada"), FxTeste.naThread(t::mensagem));
        assertEquals("", FxTeste.naThread(() -> t.campoNp().getText()), "o campo é limpo");
        assertEquals(Situacao.REGISTRADA, dhs.listar().get(0).situacao());
    }

    @Test
    void npForaDoFormatoMostraOMotivoENaoMudaNada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dh(333, CNPJ, "5070", "1250.00");
        DhsLancadasView t = tela();
        escolher(t, 0);
        FxTeste.naThread(() -> { t.campoNp().setText("555"); t.botaoInformarNp().fire(); return null; });

        assertTrue(FxTeste.naThread(t::mensagem).contains("2026NP000555"), FxTeste.naThread(t::mensagem));
        assertEquals(Situacao.PREENCHIDA, dhs.listar().get(0).situacao());
        assertEquals("555", FxTeste.naThread(() -> t.campoNp().getText()), "o que foi digitado fica para corrigir");
    }

    @Test
    void marcarNaoRegistradaDeUmaDhRegistradaTiraANpEMantemADhNaLista() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dhs.informarNp(dh(333, CNPJ, "5070", "1250.00"), "2026NP000999"); // NP informada errada
        DhsLancadasView t = tela();
        escolher(t, 0);
        FxTeste.naThread(() -> { t.botaoNaoRegistrada().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> t.painel().aberto()), "deve perguntar antes");
        assertEquals(Situacao.REGISTRADA, dhs.listar().get(0).situacao(), "ainda não mudou");

        FxTeste.naThread(() -> { t.painel().botoes().get(1).fire(); return null; }); // Cancelar
        assertFalse(FxTeste.naThread(() -> t.painel().aberto()));
        assertEquals(Situacao.REGISTRADA, dhs.listar().get(0).situacao());

        FxTeste.naThread(() -> { t.botaoNaoRegistrada().fire(); return null; });
        FxTeste.naThread(() -> { t.painel().botoes().get(0).fire(); return null; }); // Marcar como não registrada
        assertEquals(Situacao.NAO_REGISTRADA, dhs.listar().get(0).situacao());
        assertEquals(1, dhs.listar().size(), "a DH continua na lista");
        assertEquals(List.of("ACME", "2026NE000333", "não registrada", ""), textoDaLinha(t, 0), "sem NP");
        assertTrue(FxTeste.naThread(t::mensagem).contains("não registrada"));
    }

    @Test
    void depoisDeNaoRegistradaDaParaInformarANpCerta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dhs.marcarNaoRegistrada(dh(333, CNPJ, "5070", "1250.00"));
        DhsLancadasView t = tela();
        escolher(t, 0);
        FxTeste.naThread(() -> { t.campoNp().setText("2026NP000555"); t.botaoInformarNp().fire(); return null; });
        assertEquals(List.of("ACME", "2026NE000333", "registrada", "2026NP000555"), textoDaLinha(t, 0));
    }

    @Test
    void apagarPedeConfirmacaoETiraADhDoBanco() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dh(301, CNPJ, "1", "8400.00");
        dh(333, CNPJ, "5070", "1250.00");
        DhsLancadasView t = tela();
        escolher(t, 0); // a 333
        FxTeste.naThread(() -> { t.botaoApagar().fire(); return null; });
        assertTrue(FxTeste.naThread(() -> t.painel().aberto()));
        assertEquals(2, dhs.listar().size(), "ainda não apagou");
        FxTeste.naThread(() -> { t.painel().botoes().get(1).fire(); return null; }); // Cancelar
        assertEquals(2, dhs.listar().size());

        FxTeste.naThread(() -> { t.botaoApagar().fire(); return null; });
        FxTeste.naThread(() -> { t.painel().botoes().get(0).fire(); return null; }); // Apagar
        assertEquals(1, dhs.listar().size());
        assertEquals("2026NE000301", dhs.listar().get(0).ne());
        assertEquals(1, FxTeste.naThread(() -> t.tabela().getItems().size()), "a tabela foi atualizada");
        assertTrue(FxTeste.naThread(t::mensagem).contains("apagada"));
        assertTrue(dhs.nfsJaLancadas(CNPJ, List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1),
                new BigDecimal("1.00")))).isEmpty(), "as NFs também saíram");
    }

    @Test
    void colunaDoCredorDaNeDizSeConfereEDestacaOQueNaoConfere() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dhs.registrarPreenchida(pedido(301, CNPJ, "1"), CNPJ);
        dhs.registrarPreenchida(pedido(302, CNPJ, "2"), OUTRO);
        dhs.registrarPreenchida(pedido(303, CNPJ, "3"));
        DhsLancadasView t = tela(); // da mais nova: 303 (não verificado), 302 (diferente), 301 (confere)
        assertEquals(List.of("Data", "Unidade gestora", "Nota de empenho", "Credor", "Valor (R$)",
                        "Credor da nota de empenho", "Situação", "Nota de pagamento"),
                FxTeste.naThread(() -> t.tabela().getColumns().stream().map(c -> c.getText()).toList()));
        assertEquals(List.of("não verificado", "DIFERENTE: 99.888.777/0001-66", "confere"), FxTeste.naThread(() ->
                t.tabela().getItems().stream().map(l -> DhsLancadasView.credorDaNe(l)).toList()));
    }

    @Test
    void asColunasDaTabelaSaoCentralizadas() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dh(333, CNPJ, "5070", "1250.00");
        DhsLancadasView t = tela();
        assertTrue(FxTeste.naThread(() -> t.tabela().getColumns().stream()
                .allMatch(c -> c.getStyle().contains("-fx-alignment: CENTER"))));
    }

    @Test
    void bancoQueFalhaAoListarMostraMensagemSemDerrubarATela() throws Exception {
        assumeTrue(FxTeste.disponivel());
        DhLancadaRepository quebrado = new DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { return 0; }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { return List.of(); }
            @Override public List<DhLancada> listar() { throw new IllegalStateException("banco"); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public Optional<String> origemSugerida(String ug, String ne, String cnpj) { return Optional.empty(); }
        };
        DhsLancadasView t = tela(quebrado);
        assertTrue(FxTeste.naThread(t::mensagem).contains("Não consegui ler os dados locais"), FxTeste.naThread(t::mensagem));
    }

    @Test
    void capturaDaLista() throws Exception {
        assumeTrue(FxTeste.disponivel());
        long registrada = dhs.registrarPreenchida(pedido(301, CNPJ, "1"), CNPJ);
        dhs.informarNp(registrada, "2026NP000555");
        dhs.marcarNaoRegistrada(dhs.registrarPreenchida(pedido(288, OUTRO, "2"), OUTRO));
        dhs.registrarPreenchida(pedido(310, CNPJ, "4")); // antiga: não verificado
        dhs.registrarPreenchida(pedido(333, CNPJ, "3"), OUTRO); // CNPJ do pedido diferente do credor da NE
        DhsLancadasView t = tela();
        escolher(t, 0);
        Path png = Path.of("target", "visual", "dhs-lancadas.png");
        FxTeste.capturar(t, png);
        assertTrue(Files.size(png) > 0);
    }

    private static List<String> nes(DhsLancadasView t) throws Exception {
        return FxTeste.naThread(() -> t.tabela().getItems().stream().map(l -> l.dh().ne()).toList());
    }

    private static List<String> buscar(DhsLancadasView t, String texto) throws Exception {
        FxTeste.naThread(() -> { t.campoBusca().setText(texto); return null; });
        return nes(t);
    }

    @Test
    void aBuscaAchaPorEmpenhoCredorCnpjNotaDePagamentoEValor() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dhs.informarNp(dh(301, CNPJ, "1", "8400.00"), "2026NP000555");
        dh(333, OUTRO, "2", "1250.00");
        DhsLancadasView t = tela();
        assertEquals("2 de 2", FxTeste.naThread(t::contagem));
        for (String texto : List.of("acme", "2026NE000301", "ne301", "11222333", "11.222.333/0001-81", "NP555", "8400,00",
                "8.400,00", " Acme  8400 ")) {
            assertEquals(List.of("2026NE000301"), buscar(t, texto), texto);
        }
        assertEquals("1 de 2", FxTeste.naThread(t::contagem));
        assertEquals(List.of(), buscar(t, "acme 1250"), "todas as palavras precisam bater");
        assertEquals("0 de 2", FxTeste.naThread(t::contagem));
        assertEquals(2, buscar(t, "").size());
    }

    @Test
    void oFiltroSeparaPorSituacaoENuncaPassaAEscolhaParaOutroDocumento() throws Exception {
        assumeTrue(FxTeste.disponivel());
        dhs.informarNp(dh(1, CNPJ, "1", "1.00"), "2026NP000555");
        dhs.marcarNaoRegistrada(dh(2, CNPJ, "2", "1.00"));
        dh(3, CNPJ, "3", "1.00");
        dh(4, CNPJ, "4", "1.00");
        DhsLancadasView t = tela();
        FxTeste.naThread(() -> { t.filtrar(DhsLancadasView.Filtro.SEM_NP); return null; });
        assertEquals(List.of("2026NE000004", "2026NE000003"), nes(t));
        escolher(t, 1);
        FxTeste.naThread(() -> { t.campoBusca().setText("NE3"); return null; });
        assertEquals("2026NE000003", FxTeste.naThread(() -> t.tabela().getSelectionModel().getSelectedItem().dh().ne()),
                "continua no mesmo documento");
        FxTeste.naThread(() -> { t.campoBusca().clear(); t.campoNp().setText("2026NP000777"); t.botaoInformarNp().fire(); return null; });
        assertEquals(List.of("2026NE000004"), nes(t), "saiu do filtro ao ganhar a nota de pagamento");
        assertTrue(FxTeste.naThread(() -> t.tabela().getSelectionModel().isEmpty()), "a escolha não pula para o vizinho");
        assertTrue(FxTeste.naThread(() -> t.botaoApagar().isDisable()));
        FxTeste.naThread(() -> { t.filtro().setValue(DhsLancadasView.Filtro.REGISTRADOS); return null; });
        assertEquals(List.of("2026NE000003", "2026NE000001"), nes(t));
        FxTeste.naThread(() -> { t.filtro().setValue(DhsLancadasView.Filtro.NAO_REGISTRADOS); return null; });
        assertEquals(List.of("2026NE000002"), nes(t));
    }
}
