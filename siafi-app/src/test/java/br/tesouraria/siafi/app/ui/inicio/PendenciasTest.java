package br.tesouraria.siafi.app.ui.inicio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.RegistroDoMes;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class PendenciasTest {
    private static final DadosUnidade MATRIZ = new DadosUnidade("11222333000181", "", "11/2026");

    @TempDir
    Path pasta;

    private Path arquivo() { return pasta.resolve("unidades.properties"); }

    private List<String> impostos() {
        return Pendencias.ler(DhLancadaRepository.semBanco(), arquivo()).impostos().stream()
                .map(Pendencias.Imposto::texto).toList();
    }

    @Test
    void semDadosNaoHaPendencia() {
        assertTrue(Pendencias.ler(DhLancadaRepository.semBanco(), arquivo()).vazia());
    }

    @Test
    void oImpostoSegueORegistroDoMesESomeComADarf() throws Exception {
        UnidadesConfig.carregar(arquivo()).com(Unidade.MATRIZ, MATRIZ).gravar(arquivo());
        assertEquals(List.of("Impostos de 11/2026, Matriz: nada registrado pela ferramenta ainda"), impostos());
        RegistroDoMes r = RegistroDoMes.abrir(pasta, Unidade.MATRIZ, MATRIZ);
        r.guiaPreenchida("DOC-1");
        assertEquals(List.of(), impostos());
        r.novoPagamento();
        assertEquals(List.of("Impostos de 11/2026, Matriz (2º pagamento): nada registrado pela ferramenta ainda"), impostos());
    }

    @Test
    void registroIlegivelNaoAfirmaNada() throws Exception {
        UnidadesConfig.carregar(arquivo()).com(Unidade.MATRIZ, MATRIZ).gravar(arquivo());
        RegistroDoMes.abrir(pasta, Unidade.MATRIZ, MATRIZ).guiaPreenchida("DOC-1");
        try (var s = Files.list(pasta)) {
            for (Path p : s.filter(p -> p.getFileName().toString().startsWith("impostos-")).toList()) {
                Files.writeString(p, "lixo");
            }
        }
        assertEquals(List.of(), impostos());
    }
}
