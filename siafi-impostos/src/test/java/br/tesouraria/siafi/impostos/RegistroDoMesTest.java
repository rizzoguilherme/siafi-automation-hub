package br.tesouraria.siafi.impostos;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

class RegistroDoMesTest {
    private static final DadosUnidade DADOS = new DadosUnidade("11222333000181", "", "09/2026");
    private static final RegistroReinf LINHA = linha(123456, 100000);

    @TempDir
    Path pasta;

    private static RegistroReinf linha(int np, long base) {
        return new RegistroReinf(np, "44555666000199", "17002", "26/09/2026", "OBS", base, 1500, "FORNECEDOR FICTICIO");
    }

    private RegistroDoMes abrir() { return RegistroDoMes.abrir(pasta, Unidade.MATRIZ, DADOS); }

    private List<Path> arquivos() throws IOException {
        try (var s = Files.list(pasta)) { return s.toList(); }
    }

    @Test
    void andamentoDoPagamentoEmCurso() {
        RegistroDoMes r = abrir();
        assertEquals(RegistroDoMes.Andamento.NADA, r.andamentoDoAtual());
        r.declaradas(List.of(LINHA));
        assertEquals(RegistroDoMes.Andamento.REINF, r.andamentoDoAtual());
        r.guiaPreenchida("DOC-1");
        assertEquals(RegistroDoMes.Andamento.DARF, abrir().andamentoDoAtual());
        r.novoPagamento();
        assertEquals(RegistroDoMes.Andamento.NADA, abrir().andamentoDoAtual(), "o segundo pagamento começa do zero");
    }

    @Test
    void lembraDepoisDeFecharOPrograma() {
        RegistroDoMes r = abrir();
        r.declaradas(List.of(LINHA));
        r.guiaPreenchida("DOC-1");
        r.novoPagamento();
        RegistroDoMes outroDia = abrir();
        assertEquals(2, outroDia.numero());
        assertEquals(OptionalInt.of(1), outroDia.pagamentoDaGuia("DOC-1"));
        assertEquals(OptionalInt.empty(), outroDia.pagamentoDaGuia("DOC-2"));
        assertEquals(OptionalInt.of(1), outroDia.pagamentoDaLinha(LINHA));
        assertEquals(OptionalInt.of(1), outroDia.pagamentoDoBeneficiario(LINHA.cnpj()));
        assertTrue(outroDia.temDeclaradoAntes());
        assertFalse(outroDia.temAlgoNoAtual());
        assertEquals(List.of("1º pagamento: 1 beneficiário declarado no Reinf, DARF preenchida no SIAFI."),
                outroDia.resumoDosAnteriores());
        assertEquals("", outroDia.aviso());
    }

    @Test
    void valorCorrigidoContaComoLinhaNova() {
        RegistroDoMes r = abrir();
        r.declaradas(List.of(LINHA));
        assertEquals(OptionalInt.empty(), r.pagamentoDaLinha(linha(123456, 100001)));
    }

    @Test
    void repetirNoPagamentoSeguinteGuardaOPrimeiroNumero() {
        RegistroDoMes r = abrir();
        r.guiaPreenchida("DOC-1");
        r.novoPagamento();
        r.guiaPreenchida("DOC-1");
        assertEquals(OptionalInt.of(1), r.pagamentoDaGuia("DOC-1"));
    }

    @Test
    void outroMesEOutraUnidadeComecamDoZero() {
        abrir().novoPagamento();
        assertEquals(1, RegistroDoMes.abrir(pasta, Unidade.SECUNDARIA, DADOS).numero());
        assertEquals(1, RegistroDoMes.abrir(pasta, Unidade.MATRIZ,
                new DadosUnidade(DADOS.cnpj(), "", "10/2026")).numero());
    }

    @Test
    void oArquivoNaoTemCnpjValorNemDocumento() throws IOException {
        RegistroDoMes r = abrir();
        r.declaradas(List.of(LINHA));
        r.guiaPreenchida("07.01.26999.1234567-8");
        Path arquivo = arquivos().get(0);
        String tudo = arquivo.getFileName() + Files.readString(arquivo);
        for (String proibido : List.of(DADOS.cnpj(), LINHA.cnpj(), "FORNECEDOR", "26999")) {
            assertFalse(tudo.contains(proibido), proibido);
        }
        assertEquals(1, arquivos().size(), "sem temporário esquecido");
    }

    @Test
    void arquivoIlegivelAvisaENaoEhSobrescrito() throws IOException {
        abrir().novoPagamento();
        Path arquivo = arquivos().get(0);
        Files.writeString(arquivo, "pagamento=abc");
        RegistroDoMes r = abrir();
        assertEquals(1, r.numero());
        assertEquals(RegistroDoMes.SEM_LEITURA, r.aviso());
        r.guiaPreenchida("DOC-1");
        assertEquals("pagamento=abc", Files.readString(arquivo));
    }

    @Test
    void falhaAoGravarAvisaESegueEmMemoria() throws IOException {
        Path naoEhPasta = Files.writeString(pasta.resolve("arquivo"), "x");
        RegistroDoMes r = RegistroDoMes.abrir(naoEhPasta, Unidade.MATRIZ, DADOS);
        r.novoPagamento();
        assertEquals(2, r.numero());
        assertEquals(RegistroDoMes.SEM_GRAVACAO, r.aviso());
    }

    @Test
    void semCnpjOuPeriodoNaoCriaArquivo() throws IOException {
        RegistroDoMes.abrir(pasta, Unidade.MATRIZ, new DadosUnidade("", "", "09/2026")).novoPagamento();
        assertTrue(arquivos().isEmpty());
    }

    @Test
    void soVoltaAoAnteriorSemNadaNoAtual() {
        RegistroDoMes r = abrir();
        assertThrows(IllegalStateException.class, r::voltarAoAnterior);
        r.novoPagamento();
        r.voltarAoAnterior();
        assertEquals(1, abrir().numero());
        r.novoPagamento();
        r.guiaPreenchida("DOC-1");
        assertThrows(IllegalStateException.class, r::voltarAoAnterior);
    }
}
