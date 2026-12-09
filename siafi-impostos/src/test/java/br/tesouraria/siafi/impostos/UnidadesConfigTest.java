package br.tesouraria.siafi.impostos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UnidadesConfigTest {

    @TempDir Path pasta;

    @Test
    void gravaELeDeVolta() throws IOException {
        Path arq = pasta.resolve("unidades.properties");
        UnidadesConfig c = UnidadesConfig.carregar(arq)
                .com(Unidade.MATRIZ, DadosUnidade.validar("11.222.333/0001-81", "160001", "09/2026"))
                .com(Unidade.SECUNDARIA, DadosUnidade.validar("44555666000199", "160002", "10/2026"));
        c.gravar(arq);
        UnidadesConfig lida = UnidadesConfig.carregar(arq);
        assertEquals(new DadosUnidade("11222333000181", "160001", "09/2026"), lida.dados(Unidade.MATRIZ));
        assertEquals(new DadosUnidade("44555666000199", "160002", "10/2026"), lida.dados(Unidade.SECUNDARIA));
        assertTrue(lida.avisos().isEmpty());
    }

    @Test
    void arquivoAusenteDaTudoVazioSemAviso() {
        UnidadesConfig c = UnidadesConfig.carregar(pasta.resolve("nao-existe.properties"));
        assertEquals(DadosUnidade.VAZIO, c.dados(Unidade.MATRIZ));
        assertEquals(DadosUnidade.VAZIO, c.dados(Unidade.SECUNDARIA));
        assertTrue(c.avisos().isEmpty());
    }

    @Test
    void arquivoIlegivelDaTudoVazioComAviso() throws IOException {
        Path arq = pasta.resolve("unidades.properties");
        Files.write(arq, new byte[] {(byte) 0xFF, (byte) 0xFE, (byte) 0xC3, 0x28, (byte) 0x80, (byte) 0xFF});
        UnidadesConfig c = UnidadesConfig.carregar(arq);
        assertEquals(DadosUnidade.VAZIO, c.dados(Unidade.MATRIZ));
        assertEquals(DadosUnidade.VAZIO, c.dados(Unidade.SECUNDARIA));
        assertFalse(c.avisos().isEmpty());
    }

    @Test
    void campoInvalidoViraVazioComAvisoEOsOutrosValem() throws IOException {
        Path arq = pasta.resolve("unidades.properties");
        Files.writeString(arq, "matriz.cnpj=123\nmatriz.periodo=09/2026\n", StandardCharsets.UTF_8);
        UnidadesConfig c = UnidadesConfig.carregar(arq);
        assertEquals("", c.dados(Unidade.MATRIZ).cnpj());
        assertEquals("09/2026", c.dados(Unidade.MATRIZ).periodo());
        assertFalse(c.avisos().isEmpty());
    }

    @Test
    void mesmoCnpjNasDuasUnidadesFicaComAMatrizEEsvaziaASecundaria() throws IOException {
        Path arq = pasta.resolve("unidades.properties");
        Files.writeString(arq, "matriz.cnpj=12345678000195\nmatriz.ug=160804\nsecundaria.cnpj=12345678000195\n"
                + "secundaria.ug=160805\nsecundaria.periodo=09/2026\n", StandardCharsets.UTF_8);
        UnidadesConfig c = UnidadesConfig.carregar(arq);
        assertEquals("12345678000195", c.dados(Unidade.MATRIZ).cnpj());
        assertEquals("", c.dados(Unidade.SECUNDARIA).cnpj());
        assertEquals("160805", c.dados(Unidade.SECUNDARIA).ug());
        assertEquals("09/2026", c.dados(Unidade.SECUNDARIA).periodo());
        assertEquals(1, c.avisos().size());
        assertTrue(c.avisos().get(0).contains("Secundária"), c.avisos().get(0));
        assertFalse(c.avisos().get(0).contains("12345678000195"));
    }

    @Test
    void validarAceitaMascaraENormaliza() {
        assertEquals("11222333000181", DadosUnidade.validar("11.222.333/0001-81", "", "").cnpj());
    }

    @Test
    void validarRecusaCnpjDe13Digitos() {
        var e = assertThrows(IllegalArgumentException.class, () -> DadosUnidade.validar("1122233300018", "", ""));
        assertEquals("O CNPJ deve ter 14 números.", e.getMessage());
    }

    @Test
    void validarRecusaPeriodo13_2026() {
        var e = assertThrows(IllegalArgumentException.class, () -> DadosUnidade.validar("", "", "13/2026"));
        assertEquals("O período deve estar no formato MM/AAAA, como 09/2026.", e.getMessage());
    }

    @Test
    void validarRecusaUgDe5Digitos() {
        var e = assertThrows(IllegalArgumentException.class, () -> DadosUnidade.validar("", "16000", ""));
        assertEquals("A UG deve ter 6 números.", e.getMessage());
    }

    @Test
    void validarAceitaCamposVazios() {
        assertEquals(DadosUnidade.VAZIO, DadosUnidade.validar("", "", ""));
        assertEquals(DadosUnidade.VAZIO, DadosUnidade.validar(null, null, null));
        assertFalse(DadosUnidade.VAZIO.prontoParaReinf());
    }

    @Test
    void prontoEMesmoProcesso() {
        DadosUnidade a = new DadosUnidade("11222333000181", "", "09/2026");
        DadosUnidade b = new DadosUnidade("11222333000181", "160001", "09/2026");
        assertTrue(a.prontoParaReinf());
        assertTrue(a.mesmoProcessoQue(b));
        assertFalse(a.mesmoProcessoQue(new DadosUnidade("11222333000181", "", "10/2026")));
    }

    @Test
    void unidadeDoCnpjAcha() {
        UnidadesConfig c = UnidadesConfig.carregar(pasta.resolve("x.properties"))
                .com(Unidade.SECUNDARIA, DadosUnidade.validar("44555666000199", "", ""));
        assertEquals(Optional.of(Unidade.SECUNDARIA), c.unidadeDoCnpj("44555666000199"));
        assertEquals(Optional.empty(), c.unidadeDoCnpj("11222333000181"));
        assertEquals(Optional.empty(), c.unidadeDoCnpj(""));
    }

    @Test
    void gravarNaoDeixaArquivoTmp() throws IOException {
        Path arq = pasta.resolve("sub/unidades.properties");
        UnidadesConfig.carregar(arq).com(Unidade.MATRIZ, DadosUnidade.validar("", "160001", "")).gravar(arq);
        assertTrue(Files.isRegularFile(arq));
        try (Stream<Path> s = Files.list(arq.getParent())) {
            assertEquals(1, s.count());
        }
    }
}
