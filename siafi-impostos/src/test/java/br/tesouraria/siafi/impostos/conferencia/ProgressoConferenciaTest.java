package br.tesouraria.siafi.impostos.conferencia;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.impostos.Periodos.Periodo;
import br.tesouraria.siafi.impostos.planilha.CodigoNP;
import br.tesouraria.siafi.impostos.planilha.Lancamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

class ProgressoConferenciaTest {

    @TempDir Path pasta;

    private static final Periodo PAG = new Periodo(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30));
    private static final Periodo VEN = new Periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

    private Path planilha() throws IOException {
        Path p = pasta.resolve("impostos.xlsx");
        Files.write(p, new byte[] {1, 2, 3});
        return p;
    }

    private static ProgressoConferencia.Chave chave() {
        return new ProgressoConferencia.Chave(3L, 20, PAG, VEN);
    }

    private static LeituraNp leitura() {
        var lanc = new Lancamento(12, 2026, "11222333000181", 123456L, "6147", 2, 5);
        var codigos = List.of(new CodigoNP(12, "6147", 1000L, "11222333000181"),
                new CodigoNP(12, "1708", 2000L, null));
        var recolhedores = List.of(new CodigoNP(12, "6147", 1000L, "00394460000141"));
        var regs = List.of(
                new RegistroReinf(12, "11222333000181", "10001", "2026-09-10", "Serviço; a=b\nlinha 2 ção", 5000L, 6000L, "João & Cia"),
                new RegistroReinf(12, "11222333000181", null, null, null, 0L, 0L, null));
        return new LeituraNp(12, 2026, lanc, codigos, recolhedores, true, true, true, regs,
                List.of("10001", "x=y;z"), "11222333000181:123456");
    }

    @Test
    void gravarELerDevolveAsMesmasLeituras() throws IOException {
        Path p = planilha();
        var lidas = List.of(leitura(), leitura());
        ProgressoConferencia.gravar(p, chave(), lidas);
        var carga = ProgressoConferencia.ler(p, chave());
        assertNull(carga.descartado());
        assertEquals(lidas, carga.lidas());
        assertEquals(2, ProgressoConferencia.quantasLidas(p));
        assertTrue(ProgressoConferencia.existe(p));
    }

    @Test
    void outraPlanilhaTamanhoDiferenteDescarta() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        var carga = ProgressoConferencia.ler(p, new ProgressoConferencia.Chave(4L, 20, PAG, VEN));
        assertTrue(carga.lidas().isEmpty());
        assertTrue(carga.descartado().contains("planilha"));
    }

    @Test
    void outroDiaDeVencimentoDescarta() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        var carga = ProgressoConferencia.ler(p, new ProgressoConferencia.Chave(3L, 10, PAG, VEN));
        assertTrue(carga.lidas().isEmpty());
        assertNotNull(carga.descartado());
        assertTrue(carga.descartado().contains("dia de vencimento"));
    }

    @Test
    void periodoDiferenteDescartaComMotivoOPeriodoMudou() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        var outro = new Periodo(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31));
        var carga = ProgressoConferencia.ler(p, new ProgressoConferencia.Chave(3L, 20, outro, VEN));
        assertTrue(carga.lidas().isEmpty());
        assertTrue(carga.descartado().contains("período mudou"));
        var outroVen = new Periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        var carga2 = ProgressoConferencia.ler(p, new ProgressoConferencia.Chave(3L, 20, PAG, outroVen));
        assertTrue(carga2.lidas().isEmpty());
        assertTrue(carga2.descartado().contains("período mudou"));
    }

    @Test
    void arquivoCorrompidoOuTruncadoDescartaSemLancar() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura(), leitura()));
        Path arq = ProgressoConferencia.caminho(p);
        byte[] todo = Files.readAllBytes(arq);
        Files.write(arq, Arrays.copyOf(todo, todo.length / 2));
        var truncado = ProgressoConferencia.ler(p, chave());
        assertTrue(truncado.lidas().isEmpty());
        assertEquals("o arquivo de progresso está ilegível", truncado.descartado());

        Files.write(arq, new byte[] {(byte) 0xff, (byte) 0xfe, 0, 1, 2, 3});
        var lixo = ProgressoConferencia.ler(p, chave());
        assertTrue(lixo.lidas().isEmpty());
        assertNotNull(lixo.descartado());
        assertEquals(0, ProgressoConferencia.quantasLidas(p));
    }

    @Test
    void versaoDesconhecidaDescarta() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        Path arq = ProgressoConferencia.caminho(p);
        String txt = Files.readString(arq, StandardCharsets.UTF_8).replace("versao=2", "versao=99");
        Files.writeString(arq, txt, StandardCharsets.UTF_8);
        var carga = ProgressoConferencia.ler(p, chave());
        assertTrue(carga.lidas().isEmpty());
        assertNotNull(carga.descartado());
    }

    @Test
    void versaoAntigaSemImpressaoDasLinhasEDescartadaComMotivo() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        Path arq = ProgressoConferencia.caminho(p);
        String txt = Files.readString(arq, StandardCharsets.UTF_8).replace("versao=2", "versao=1");
        Files.writeString(arq, txt, StandardCharsets.UTF_8);
        var carga = ProgressoConferencia.ler(p, chave());
        assertTrue(carga.lidas().isEmpty());
        assertEquals("o arquivo de progresso é de outra versão da ferramenta", carga.descartado());
        assertEquals(0, ProgressoConferencia.quantasLidas(p));
    }

    @Test
    void semArquivoDevolveListaVaziaSemMotivo() throws IOException {
        Path p = planilha();
        var carga = ProgressoConferencia.ler(p, chave());
        assertTrue(carga.lidas().isEmpty());
        assertNull(carga.descartado());
        assertFalse(ProgressoConferencia.existe(p));
        assertEquals(0, ProgressoConferencia.quantasLidas(p));
    }

    @Test
    void gravacaoNaoDeixaArquivoPelaMetade() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        assertTrue(Files.exists(ProgressoConferencia.caminho(p)));
        assertFalse(Files.exists(pasta.resolve("impostos.xlsx.progresso.tmp")));

        Path inexistente = pasta.resolve("nao-existe").resolve("outra.xlsx");
        assertThrows(IOException.class, () -> ProgressoConferencia.gravar(inexistente, chave(), List.of(leitura())));
        assertFalse(Files.exists(pasta.resolve("nao-existe")));
    }

    @Test
    void apagarRemoveEÉSilenciosoSeNaoExiste() throws IOException {
        Path p = planilha();
        assertDoesNotThrow(() -> ProgressoConferencia.apagar(p));
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        ProgressoConferencia.apagar(p);
        assertFalse(ProgressoConferencia.existe(p));
        assertDoesNotThrow(() -> ProgressoConferencia.apagar(p));
    }

    private void idaEVolta(List<LeituraNp> lidas) throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), lidas);
        var carga = ProgressoConferencia.ler(p, chave());
        assertNull(carga.descartado());
        assertEquals(lidas, carga.lidas());
    }

    @Test
    void semAsChavesOpcionaisDoArquivoDescartaComoIlegivel() throws IOException {
        Path p = planilha();
        ProgressoConferencia.gravar(p, chave(), List.of(leitura()));
        Path arq = ProgressoConferencia.caminho(p);
        List<String> linhas = new ArrayList<>(Files.readAllLines(arq, StandardCharsets.UTF_8));
        int antes = linhas.size();
        linhas.removeIf(l -> l.matches("np\\.0\\.(lanc\\.cnpj|lanc\\.codigo|codigo\\.\\d\\.cnpj|reg\\.\\d\\.(cnpj|natureza|data|obs|nome)).*"));
        assertTrue(linhas.size() < antes);
        Files.write(arq, linhas, StandardCharsets.UTF_8);
        var carga = ProgressoConferencia.ler(p, chave());
        assertTrue(carga.lidas().isEmpty());
        assertEquals("o arquivo de progresso está ilegível", carga.descartado());
        assertEquals(0, ProgressoConferencia.quantasLidas(p));
    }

    @Test
    void listasVaziasELancamentoNuloOuComCamposNulos() throws IOException {
        var vazia = new LeituraNp(1, 2026, new Lancamento(1, 2026, "", 0L, null, 0, 0), List.of(), List.of(),
                false, false, false, List.of(), List.of(), "");
        var semLanc = new LeituraNp(2, 2026, null, List.of(), List.of(), false, false, false, List.of(), List.of(), "");
        idaEVolta(List.of(vazia, semLanc));
        idaEVolta(List.of());
    }

    @Test
    void textoVazioNuloEEspeciaisSobrevivem() throws IOException {
        var regs = List.of(
                new RegistroReinf(1, "", "", "", "", 0L, 0L, ""),
                new RegistroReinf(1, null, null, null, null, 0L, 0L, null),
                new RegistroReinf(1, "c", "n", "d", "  espaço no começo e fim  ", 1L, 2L, "a\r\nb\\c=d:e#f!g"),
                new RegistroReinf(1, "c", "n", "d", "\tTab\t", -5L, Long.MAX_VALUE, " "));
        var l = new LeituraNp(1, 2026, new Lancamento(1, 2026, " 1 ", Long.MIN_VALUE, "a=b", -1, 7),
                List.of(new CodigoNP(1, "#x", -100L, "")), List.of(new CodigoNP(1, "", Long.MAX_VALUE, " ")),
                false, true, false, regs, List.of("", " a ", "b\\"), " x=y;z ");
        idaEVolta(List.of(l));
    }

    @Test
    void maisDeDezLeiturasMantemAOrdem() throws IOException {
        List<LeituraNp> lidas = new ArrayList<>();
        for (int i = 0; i < 13; i++)
            lidas.add(new LeituraNp(100 + i, 2026, new Lancamento(100 + i, 2026, "c" + i, i, "k", 1, i),
                    List.of(new CodigoNP(100 + i, "x" + i, i, null)), List.of(), false, false, false, List.of(), List.of(), "c" + i + ":" + i));
        idaEVolta(lidas);
    }
}
