package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.NavegadorDeTeste;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class NpRegistradaReaderTest {
    private static NavegadorDeTeste chrome;

    @BeforeAll
    static void abrir() {
        assumeTrue(NavegadorDeTeste.chromeDisponivel(), "Chrome não encontrado: testes de navegador ignorados");
        chrome = NavegadorDeTeste.iniciar(TelasImpostosTeste.permissoes());
    }

    @AfterAll
    static void fechar() {
        if (chrome != null) chrome.close();
    }

    @Test
    void lePopUpResultadoDoRegistrarPelaLegenda() {
        var aba = chrome.html("<html><body><div class=\"popup\"><h3>Resultado do Registrar</h3><fieldset>"
                + "<legend class=\"legend\">Número do Documento Hábil Registrado: 2026NP000777</legend></fieldset>"
                + "<span>2026NP000555 copiado</span></div></body></html>",
                TelasImpostosTeste.seletoresPadrao(), TelasImpostosTeste.permissoes());
        assertEquals(Optional.of("2026NP000777"), NpRegistradaReader.ler(aba.navegador(), "2026NP000555"));
    }

    @Test
    void leONumeroDaNpNaMensagemDeSucesso() {
        assertEquals(Optional.of("2026NP000777"),
                NpRegistradaReader.daMensagem("Documento Hábil 2026NP000777 registrado com sucesso.", "2026NP000555"));
    }

    @Test
    void ignoraONumeroDaOrigemENaoAdivinhaComDoisNumeros() {
        assertEquals(Optional.of("2026NP000777"),
                NpRegistradaReader.daMensagem("Copiado de 2026NP000555. Registrado: 2026NP000777", "2026NP000555"));
        assertEquals(Optional.empty(),
                NpRegistradaReader.daMensagem("2026NP000777 e 2026NP000778", "2026NP000555"));
    }

    @Test
    void semNumeroOuSoComOdaOrigemDevolveVazio() {
        assertEquals(Optional.empty(), NpRegistradaReader.daMensagem("Operação realizada.", "2026NP000555"));
        assertEquals(Optional.empty(), NpRegistradaReader.daMensagem("2026NP000555", "2026NP000555"));
        assertEquals(Optional.empty(), NpRegistradaReader.daMensagem(null, null));
    }

    @Test
    void completaOsZerosDoNumero() {
        assertEquals(Optional.of("2026NP000045"), NpRegistradaReader.daMensagem("DH 2026NP45 registrada", ""));
    }
}
