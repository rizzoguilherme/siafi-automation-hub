package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.Scene;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PedidoStepTest {
    private static PedidoStep nova() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(() -> {
            PedidoStep e = new PedidoStep();
            e.usarHoje(java.time.LocalDate.of(2026, 10, 6)); // "333" vale 2026NE000333 em qualquer ano em que o teste rode
            return e;
        });
    }

    private static void preencher(PedidoStep e) {
        e.campo("ne").setText("333");
        e.campo("cnpj").setText("11222333000181");
        e.campo("apelido").setText("DINO");
        e.campo("ateste").setText("06/10/2026");
        e.linhas().get(0).nf().set("5070");
        e.linhas().get(0).emissao().set("01/10/2026");
        e.linhas().get(0).valor().set("1.500,00");
    }

    @Test
    void cnpjCompletoDisparaUmaVezSoQuandoChegaA14Digitos() throws Exception {
        PedidoStep etapa = nova();
        List<String> avisados = new java.util.ArrayList<>();
        FxTeste.naThread(() -> {
            etapa.aoCompletarCnpj(avisados::add);
            etapa.campo("cnpj").setText("1122233300018");
            etapa.campo("cnpj").setText("11222333000181");
            etapa.campo("cnpj").setText("11.222.333/0001-81");
            return null;
        });
        assertEquals(List.of("11222333000181"), avisados);
    }

    @Test
    void ateste_ganhaBarrasAoSairDoCampo() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.campo("ateste").setText("15122026"); etapa.campo("ateste").getParent().requestFocus(); return null; });
        assertEquals("15/12/2026", FxTeste.naThread(() -> etapa.campo("ateste").getText()));
    }

    @Test
    void sugerirApelidoSoPreencheCampoVazioParaOCnpjAindaDigitado() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.campo("cnpj").setText("11222333000181");
            etapa.sugerirApelido("11222333000181", "ACME");
            return null;
        });
        assertEquals("ACME", FxTeste.naThread(() -> etapa.campo("apelido").getText()));

        FxTeste.naThread(() -> { etapa.campo("apelido").setText("MEU"); etapa.sugerirApelido("11222333000181", "ACME"); return null; });
        assertEquals("MEU", FxTeste.naThread(() -> etapa.campo("apelido").getText()), "não sobrescreve o digitado");

        FxTeste.naThread(() -> {
            etapa.campo("apelido").setText("");
            etapa.campo("cnpj").setText("99888777000166");
            etapa.sugerirApelido("11222333000181", "ACME");
            return null;
        });
        assertEquals("", FxTeste.naThread(() -> etapa.campo("apelido").getText()), "o CNPJ mudou: resposta velha é ignorada");
    }

    @Test
    void neDigitadaAvisaACadaMudancaDoCampo() throws Exception {
        PedidoStep etapa = nova();
        List<String> avisados = new java.util.ArrayList<>();
        FxTeste.naThread(() -> {
            etapa.aoDigitarNe(avisados::add);
            etapa.campo("ne").setText("3");
            etapa.campo("ne").setText("333");
            return null;
        });
        assertEquals(List.of("3", "333"), avisados);
    }

    @Test
    void emJaneiroMostraOAnoDaNeDigitadaSemAnoESemTrocarOTexto() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.usarHoje(java.time.LocalDate.of(2027, 1, 4)); etapa.campo("ne").setText("333"); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.avisoAno().isVisible()));
        assertEquals("Vai valer a 2027NE000333. Se a nota é do ano passado, digite 2026NE000333.",
                FxTeste.naThread(() -> etapa.avisoAno().getText()));
        assertEquals("333", FxTeste.naThread(() -> etapa.campo("ne").getText()), "o aviso nunca muda o que foi digitado");

        FxTeste.naThread(() -> { etapa.campo("ne").setText("2026NE000333"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.avisoAno().isVisible()), "com o ano digitado não há o que avisar");
    }

    @Test
    void dicaDaNeSoApareceSeANeDoCampoAindaEAMesma() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.campo("ne").setText("333");
            etapa.mostrarNeLembrada("2026NE000333", "Descrição lembrada: X");
            return null;
        });
        assertEquals("Descrição lembrada: X", FxTeste.naThread(() -> etapa.dicaNe().getText()));
        assertTrue(FxTeste.naThread(() -> etapa.dicaNe().isVisible()));

        FxTeste.naThread(() -> { etapa.campo("ne").setText("444"); etapa.mostrarNeLembrada("2026NE000333", "velha"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaNe().isVisible()), "resposta de outra NE é ignorada");

        FxTeste.naThread(() -> { etapa.campo("ne").setText("333"); etapa.mostrarNeLembrada("2026NE000333", ""); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaNe().isVisible()), "texto vazio esconde a dica");
    }

    @Test
    void lerEntradaMontaOPedidoComOsTextosDigitados() throws Exception {
        PedidoStep etapa = nova();
        EntradaDh lida = FxTeste.naThread(() -> { preencher(etapa); return etapa.lerEntrada(); });
        EntradaDh esperada = EntradaDh.deTextos("333", "", "11222333000181", "DINO", "", "", "06/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}, new String[] {"", "", ""},
                        new String[] {"", "", ""}));
        assertEquals(esperada, lida);
    }

    @Test
    void celulaEmEdicaoEGravadaPorConfirmarEdicao() throws Exception {
        PedidoStep etapa = nova();
        AtomicInteger mudancas = new AtomicInteger();
        FxTeste.naThread(() -> {
            etapa.aoMudar(mudancas::incrementAndGet);
            Stage palco = new Stage();
            palco.setScene(new Scene(etapa, 800, 600));
            palco.show();
            return null;
        });
        FxTeste.naThread(() -> { etapa.tabela().edit(0, etapa.tabela().getColumns().get(0)); return null; });
        FxTeste.naThread(() -> {
            TableCell<?, ?> celula = etapa.tabela().lookupAll(".table-cell").stream()
                    .map(n -> (TableCell<?, ?>) n).filter(TableCell::isEditing).findFirst().orElseThrow();
            ((TextField) celula.getGraphic()).setText("5070");
            return null;
        });
        assertEquals("", FxTeste.naThread(() -> etapa.linhas().get(0).nf().get()));
        int antes = mudancas.get();
        FxTeste.naThread(() -> { etapa.confirmarEdicao(); return null; });
        assertEquals("5070", FxTeste.naThread(() -> etapa.linhas().get(0).nf().get()));
        assertTrue(mudancas.get() > antes, "aoMudar deve ser acionado pela célula gravada");
    }

    @Test
    void naoOptanteComecaDesmarcadoEVoltaAoLimpar() throws Exception {
        PedidoStep etapa = nova();
        assertFalse(FxTeste.naThread(etapa::naoOptante));
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(true); return null; });
        assertTrue(FxTeste.naThread(etapa::naoOptante));
        FxTeste.naThread(() -> { etapa.limpar(); return null; });
        assertFalse(FxTeste.naThread(etapa::naoOptante));
    }

    @Test
    void limparDeixaTresLinhasVazias() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { preencher(etapa); etapa.limpar(); return null; });
        assertEquals(3, FxTeste.naThread(() -> etapa.linhas().size()));
        assertEquals("", FxTeste.naThread(() -> etapa.linhas().get(0).nf().get()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("ne").getText()));
    }

    @Test
    void editavelFalsoTravaCamposTabelaEBotoes() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.editavel(false); return null; });
        assertTrue(FxTeste.naThread(() -> List.of("ne", "dhOrigem", "cnpj", "apelido", "vencimento",
                "ateste").stream().noneMatch(c -> etapa.campo(c).isEditable())));
        assertFalse(FxTeste.naThread(() -> etapa.tabela().isEditable()));
        assertTrue(FxTeste.naThread(() -> etapa.caixaNaoOptante().isDisable() && etapa.adicionar().isDisable()
                && etapa.remover().isDisable()));
        FxTeste.naThread(() -> { etapa.editavel(true); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.campo("ne").isEditable() && etapa.tabela().isEditable()));
    }

    @Test
    void aoMudarAvisaEmQualquerCampo() throws Exception {
        PedidoStep etapa = nova();
        AtomicInteger n = new AtomicInteger();
        FxTeste.naThread(() -> { etapa.aoMudar(n::incrementAndGet); return null; });
        for (String c : List.of("ne", "dhOrigem", "cnpj", "apelido", "vencimento", "ateste")) {
            int antes = n.get();
            FxTeste.naThread(() -> { etapa.campo(c).setText("1"); return null; });
            assertTrue(n.get() > antes, c);
        }
        int antes = n.get();
        FxTeste.naThread(() -> { etapa.linhas().get(0).nf().set("9"); return null; });
        assertTrue(n.get() > antes, "tabela");
        antes = n.get();
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(true); return null; });
        assertTrue(n.get() > antes, "caixa");
    }

    @Test
    void adicionarEMoverNaoFazemNadaSemSelecao() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.adicionar().fire(); return null; });
        assertEquals(4, FxTeste.naThread(() -> etapa.linhas().size()));
        FxTeste.naThread(() -> { etapa.remover().fire(); return null; });
        assertEquals(4, FxTeste.naThread(() -> etapa.linhas().size()));
    }

    @Test
    void capturaDoPedido() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { preencher(etapa); return null; });
        Path png = Path.of("target", "visual", "pedido.png");
        FxTeste.capturar(etapa, png);
        assertTrue(Files.size(png) > 0);
    }

    // ---- sugestão da DH de origem ---------------------------------------------------------------------------------

    private static void formularioComNeECnpj(PedidoStep e) {
        e.campo("ne").setText("333");
        e.campo("cnpj").setText("11222333000181");
    }

    @Test
    void sugestaoDeOrigemApareceComBotaoUsarEUsarPreencheOCampo() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { formularioComNeECnpj(etapa); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "começa escondida");
        FxTeste.naThread(() -> { etapa.sugerirOrigem("2026NE000333", "11222333000181", "2026NP000555"); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()));
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(etapa.dicaOrigem())).contains("2026NP000555"));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("dhOrigem").getText()), "a dica não preenche sozinha");
        FxTeste.naThread(() -> { etapa.botaoUsarOrigem().fire(); return null; });
        assertEquals("2026NP000555", FxTeste.naThread(() -> etapa.campo("dhOrigem").getText()));
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "depois de usar, a dica some");
    }

    @Test
    void tresSugestoesComTipoEOrigemECadaUmComSeuBotaoUsar() throws Exception {
        PedidoStep etapa = nova();
        var origens = List.of(
                new br.tesouraria.siafi.dh.dados.OrigemSugerida("2026NP000300", br.tesouraria.siafi.dh.regras.TipoDespesa.CONSUMO,
                        br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte.FEITA_PELA_FERRAMENTA, true, false),
                new br.tesouraria.siafi.dh.dados.OrigemSugerida("2026NP000200", br.tesouraria.siafi.dh.regras.TipoDespesa.PERMANENTE,
                        br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte.VARRIDA_DO_SIAFI, false, true),
                new br.tesouraria.siafi.dh.dados.OrigemSugerida("2026NP000100", br.tesouraria.siafi.dh.regras.TipoDespesa.SERVICO,
                        br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte.VARRIDA_DO_SIAFI, false, true));
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.sugerirOrigens("2026NE000333", "11222333000181", origens);
            return null;
        });
        String textos = FxTeste.naThread(() -> FxTeste.textos(etapa.dicaOrigem()));
        assertTrue(textos.contains("Consumo") && textos.contains("Permanente") && textos.contains("Serviço"), textos);
        assertTrue(textos.contains("feita pela ferramenta") && textos.contains("varrida do SIAFI"), textos);
        var botoes = FxTeste.naThread(() -> etapa.dicaOrigem().lookupAll(".button").stream()
                .map(n -> (javafx.scene.control.Button) n).toList());
        assertEquals(3, botoes.size());
        FxTeste.naThread(() -> { botoes.get(1).fire(); return null; });
        assertEquals("2026NP000200", FxTeste.naThread(() -> etapa.campo("dhOrigem").getText()));
    }

    @Test
    void usarSubstituiOQueEstavaNoCampoPorqueFoiUmCliqueDoUsuario() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.campo("dhOrigem").setText("123");
            etapa.sugerirOrigem("2026NE000333", "11222333000181", "2026NP000555");
            return null;
        });
        assertTrue(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "o campo tem outro valor: a dica continua");
        FxTeste.naThread(() -> { etapa.botaoUsarOrigem().fire(); return null; });
        assertEquals("2026NP000555", FxTeste.naThread(() -> etapa.campo("dhOrigem").getText()));
    }

    @Test
    void dicaSomeSeANeOuOCnpjMudamEVoltaSeOCampoFicaDiferente() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.sugerirOrigem("2026NE000333", "11222333000181", "2026NP000555");
            return null;
        });
        FxTeste.naThread(() -> { etapa.campo("ne").setText("400"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "outra NE: a sugestão não vale mais");
        FxTeste.naThread(() -> { etapa.campo("ne").setText("333"); etapa.campo("cnpj").setText("99888777000166"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "outro CNPJ: a sugestão não vale mais");
        FxTeste.naThread(() -> { etapa.campo("cnpj").setText("11222333000181"); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "voltou ao mesmo pedido: volta a dica");
        FxTeste.naThread(() -> { etapa.campo("dhOrigem").setText("2026NP000555"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "o campo já tem a sugestão");
        FxTeste.naThread(() -> { etapa.campo("dhOrigem").setText(""); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()));
    }

    @Test
    void respostaDeOutraNeOuSemNpEhIgnorada() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { formularioComNeECnpj(etapa); return null; });
        FxTeste.naThread(() -> { etapa.sugerirOrigem("2026NE000999", "11222333000181", "2026NP000555"); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "resposta de outra NE");
        FxTeste.naThread(() -> { etapa.sugerirOrigem("2026NE000333", "11222333000181", ""); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.dicaOrigem().isVisible()), "sem NP, não há o que sugerir");
    }

    @Test
    void botaoUsarSegueOEstadoEditavelDoFormulario() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.editavel(false); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.botaoUsarOrigem().isDisable()));
        FxTeste.naThread(() -> { etapa.editavel(true); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.botaoUsarOrigem().isDisable()));
    }

    @Test
    void aoDigitarCnpjAvisaACadaMudancaComSoOsDigitos() throws Exception {
        PedidoStep etapa = nova();
        List<String> vistos = new java.util.ArrayList<>();
        FxTeste.naThread(() -> {
            etapa.aoDigitarCnpj(vistos::add);
            etapa.campo("cnpj").setText("11.222");
            etapa.campo("cnpj").setText("11222333000181");
            return null;
        });
        assertEquals(List.of("11222", "11222333000181"), vistos);
    }

    @Test
    void capturaDoFormularioComASugestaoDeOrigem() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.setPrefWidth(900);
            etapa.setPrefHeight(560);
            preencher(etapa);
            etapa.mostrarNeLembrada("2026NE000333",
                    "Descrição lembrada (lida em 10/10/2026): MATERIAL DE CONSUMO | Último Valor a Liquidar visto: R$ 1.500,00 em 10/10/2026 (o Conferir relê o CONNE)");
            etapa.sugerirOrigem("2026NE000333", "11222333000181", "2026NP000555");
            return null;
        });
        java.nio.file.Path png = java.nio.file.Path.of("target", "visual", "pedido-sugestao-origem.png");
        FxTeste.capturar(etapa, png);
        assertTrue(java.nio.file.Files.size(png) > 0);
    }

    // ---- CNPJ sozinho pelo credor da NE ----------------------------------------------------------------------------

    @Test
    void credorDaNePreencheOCnpjVazioQuandoANeDoCampoEEssa() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.campo("ne").setText("333"); etapa.sugerirCnpj("2026NE000333", "11222333000181"); return null; });
        assertEquals("11.222.333/0001-81", FxTeste.naThread(() -> etapa.campo("cnpj").getText()));
    }

    @Test
    void credorDaNeNuncaSobrescreveOCnpjDigitado() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.campo("ne").setText("333");
            etapa.campo("cnpj").setText("99888777000166");
            etapa.sugerirCnpj("2026NE000333", "11222333000181");
            return null;
        });
        assertEquals("99.888.777/0001-66", FxTeste.naThread(() -> etapa.campo("cnpj").getText()));
    }

    @Test
    void credorDeOutraNeOuVazioEIgnorado() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            etapa.campo("ne").setText("400");
            etapa.sugerirCnpj("2026NE000333", "11222333000181"); // resposta de outra NE
            etapa.campo("ne").setText("333");
            etapa.sugerirCnpj("2026NE000333", "");
            return null;
        });
        assertEquals("", FxTeste.naThread(() -> etapa.campo("cnpj").getText()));
    }

    @Test
    void campoUgDaNotaVaziaPorPadraoEEntraNaEntrada() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { preencher(etapa); return null; });
        assertEquals("", FxTeste.naThread(() -> etapa.lerEntrada().ugDaNota()));
        FxTeste.naThread(() -> { etapa.campo("ug").setText(" 167777 "); return null; });
        assertEquals("167777", FxTeste.naThread(() -> etapa.lerEntrada().ugDaNota()));
    }

    @Test
    void ugDaNotaInvalidaApareceComoErroDaEntrada() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { preencher(etapa); etapa.campo("ug").setText("1673"); return null; });
        EntradaDh entrada = FxTeste.naThread(etapa::lerEntrada);
        assertTrue(entrada.validar().orElse("").contains("UG da nota"));
    }

    @Test
    void limparApagaAUgDaNota() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.campo("ug").setText("167777"); etapa.limpar(); return null; });
        assertEquals("", FxTeste.naThread(() -> etapa.campo("ug").getText()));
    }


    private static void preencherNaoOptante(PedidoStep etapa) {
        etapa.campo("percentual").setText("2,2");
        etapa.campo("codigo").setText("6147");
        etapa.campo("natureza").setText("17001");
    }

    @Test
    void blocoNaoOptanteAparecePorMarcar() throws Exception {
        PedidoStep etapa = nova();
        assertFalse(FxTeste.naThread(() -> etapa.blocoNaoOptante().isVisible()));
        assertFalse(FxTeste.naThread(() -> etapa.blocoNaoOptante().isManaged()));
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(true); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.blocoNaoOptante().isVisible()));
        assertTrue(FxTeste.naThread(() -> etapa.blocoNaoOptante().isManaged()));
    }

    @Test
    void desmarcarLimpaEEsconde() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(true); preencherNaoOptante(etapa); return null; });
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(false); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.blocoNaoOptante().isVisible()));
        assertFalse(FxTeste.naThread(() -> etapa.blocoNaoOptante().isManaged()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("percentual").getText()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("codigo").getText()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("natureza").getText()));
        FxTeste.naThread(() -> { etapa.caixaNaoOptante().setSelected(true); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.blocoNaoOptante().isVisible()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("codigo").getText()), "marcar de novo mostra vazio");
    }

    @Test
    void lerEntradaDoNaoOptanteLevaOsTresTextos() throws Exception {
        PedidoStep etapa = nova();
        EntradaDh lida = FxTeste.naThread(() -> {
            preencher(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            preencherNaoOptante(etapa);
            return etapa.lerEntrada();
        });
        assertEquals("6147", lida.deducao().codigo());
        assertEquals("17001", lida.deducao().natureza());
    }

    @Test
    void lerEntradaDoOptanteNaoTemDeducao() throws Exception {
        PedidoStep etapa = nova();
        EntradaDh lida = FxTeste.naThread(() -> { preencher(etapa); return etapa.lerEntrada(); });
        assertNull(lida.deducao());
    }

    private static br.tesouraria.siafi.dh.dados.OrigemSugerida naoOptanteSugerida(String codigo, String natureza) {
        return new br.tesouraria.siafi.dh.dados.OrigemSugerida("2026NP000555", null,
                br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte.VARRIDA_DO_SIAFI, false, true, codigo, natureza);
    }

    @Test
    void usarNoNaoOptantePreencheCodigoENaturezaVaziosComOsDaNp() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            etapa.sugerirOrigens("2026NE000333", "11222333000181", List.of(naoOptanteSugerida("6147", "17001")));
            etapa.botaoUsarOrigem().fire();
            return null;
        });
        assertEquals("2026NP000555", FxTeste.naThread(() -> etapa.campo("dhOrigem").getText()));
        assertEquals("6147", FxTeste.naThread(() -> etapa.campo("codigo").getText()));
        assertEquals("17001", FxTeste.naThread(() -> etapa.campo("natureza").getText()));
    }

    @Test
    void usarNaoSobrescreveCodigoENaturezaJaDigitados() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            etapa.campo("codigo").setText("6190");
            etapa.sugerirOrigens("2026NE000333", "11222333000181", List.of(naoOptanteSugerida("6147", "17001")));
            etapa.botaoUsarOrigem().fire();
            return null;
        });
        assertEquals("6190", FxTeste.naThread(() -> etapa.campo("codigo").getText()), "o digitado fica");
        assertEquals("17001", FxTeste.naThread(() -> etapa.campo("natureza").getText()));
    }

    @Test
    void usarSemCodigoNoCatalogoOuNoOptanteNaoPreencheNada() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            etapa.sugerirOrigens("2026NE000333", "11222333000181", List.of(naoOptanteSugerida("", "")));
            etapa.botaoUsarOrigem().fire();
            return null;
        });
        assertEquals("", FxTeste.naThread(() -> etapa.campo("codigo").getText()));
        assertEquals("", FxTeste.naThread(() -> etapa.campo("natureza").getText()));

        PedidoStep optante = nova();
        FxTeste.naThread(() -> {
            formularioComNeECnpj(optante);
            optante.sugerirOrigens("2026NE000333", "11222333000181", List.of(naoOptanteSugerida("6147", "17001")));
            optante.botaoUsarOrigem().fire();
            return null;
        });
        assertEquals("", FxTeste.naThread(() -> optante.campo("codigo").getText()), "Optante: sem dedução");
    }

    @Test
    void lerEntradaDoNaoOptanteComCodigoENaturezaVaziosVaiComoVazio() throws Exception {
        PedidoStep etapa = nova();
        EntradaDh lida = FxTeste.naThread(() -> {
            preencher(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            etapa.campo("percentual").setText("2,2");
            return etapa.lerEntrada();
        });
        assertEquals("", lida.deducao().codigo());
        assertEquals("", lida.deducao().natureza());
    }

    @Test
    void percentualEscolhidoNaListaComOsCincoDisponiveisEOsTributosDeCadaUm() throws Exception {
        PedidoStep etapa = nova();
        var itens = FxTeste.naThread(() -> List.copyOf(etapa.comboPercentual().getItems()));
        assertEquals(List.of("2,2", "1,24", "5,85", "7,05", "9,45"), itens);
        String descricao = FxTeste.naThread(() -> etapa.comboPercentual().getConverter().toString("9,45"));
        assertEquals("9,45%  (IR 4,8 + CSLL 1 + COFINS 3 + PIS/PASEP 0,65)", descricao);
        assertEquals("Escolha o percentual", FxTeste.naThread(() -> etapa.comboPercentual().getPromptText()));
    }

    @Test
    void escolherNaListaPreencheOPercentualDaEntradaELimparDesmarca() throws Exception {
        PedidoStep etapa = nova();
        EntradaDh lida = FxTeste.naThread(() -> {
            preencher(etapa);
            etapa.caixaNaoOptante().setSelected(true);
            etapa.comboPercentual().setValue("5,85");
            return etapa.lerEntrada();
        });
        assertEquals("5,85", lida.deducao().percentual());
        assertEquals("5,85", FxTeste.naThread(() -> etapa.campo("percentual").getText()));

        FxTeste.naThread(() -> { etapa.limpar(); return null; });
        assertNull(FxTeste.naThread(() -> etapa.comboPercentual().getValue()));
    }

    @Test
    void mudarOTextoDoPercentualEscolheOItemDaLista() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.campo("percentual").setText("2.2"); return null; });
        assertEquals("2,2", FxTeste.naThread(() -> etapa.comboPercentual().getValue()));
        FxTeste.naThread(() -> { etapa.campo("percentual").setText("3,0"); return null; });
        assertNull(FxTeste.naThread(() -> etapa.comboPercentual().getValue()), "fora da lista: nenhum item escolhido");
    }

    @Test
    void listaDePercentualSegueOEstadoEditavelDoFormulario() throws Exception {
        PedidoStep etapa = nova();
        FxTeste.naThread(() -> { etapa.editavel(false); return null; });
        assertTrue(FxTeste.naThread(() -> etapa.comboPercentual().isDisable()));
        FxTeste.naThread(() -> { etapa.editavel(true); return null; });
        assertFalse(FxTeste.naThread(() -> etapa.comboPercentual().isDisable()));
    }
}
