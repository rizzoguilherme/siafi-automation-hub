package br.tesouraria.siafi.impostos.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;

class UnidadesImpostosTest {
    private final ExecutorSiafi executor = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
        public Navegador navegador() { return null; }
        public boolean viva() { return true; }
        public void close() { }
    });
    @TempDir Path tmp;

    @AfterEach
    void fechar() { executor.close(); }

    private UnidadesImpostos criar(UnidadesConfig config, Path arquivo) {
        Map<Unidade, ImpostosController> m = new EnumMap<>(Unidade.class);
        for (Unidade u : Unidade.values())
            m.put(u, new ImpostosController(new EstadoImpostos(u), Map.of(), executor));
        return new UnidadesImpostos(m, config, arquivo);
    }

    private UnidadesImpostos criar() {
        Path arq = tmp.resolve("u.properties");
        return criar(UnidadesConfig.carregar(arq), arq);
    }

    private static final DadosUnidade A = new DadosUnidade("12345678000195", "160804", "09/2026");
    private static final DadosUnidade B = new DadosUnidade("11222333000181", "160805", "09/2026");

    @Test
    void estadosSaoIndependentes() {
        UnidadesImpostos u = criar();
        EstadoImpostos m = u.controlador(Unidade.MATRIZ).estado();
        EstadoImpostos s = u.controlador(Unidade.SECUNDARIA).estado();
        m.planilhaConferida(Path.of("x - conferido.xlsx"));
        m.guiaPdf(Path.of("g.pdf"));
        m.iniciarBeneficiario(2);
        assertTrue(s.planilhaConferida().isEmpty());
        assertTrue(s.guiaPdf().isEmpty());
        assertTrue(s.beneficiarioAtual().isEmpty());
    }

    @Test
    void execucaoNaMatrizBloqueiaASecundaria() {
        UnidadesImpostos u = criar();
        u.controlador(Unidade.MATRIZ).estado().iniciar(Fase.PLANILHA);
        assertTrue(u.controlador(Unidade.SECUNDARIA).ocupado());
        assertTrue(u.ocupado());
    }

    @Test
    void aplicarRecusaCnpjIgualAoDaOutraUnidade() throws Exception {
        UnidadesImpostos u = criar();
        assertTrue(u.aplicar(Unidade.MATRIZ, A).aplicado());
        Path arq = tmp.resolve("u.properties");
        String antes = Files.readString(arq);
        DadosUnidade copia = new DadosUnidade(A.cnpj(), "160805", "08/2026");
        ImpostosController.ResultadoAplicar r = u.aplicar(Unidade.SECUNDARIA, copia);
        assertFalse(r.aplicado());
        assertEquals("Este CNPJ já está definido para a unidade Matriz; cada unidade tem o seu.", r.aviso());
        assertFalse(r.aviso().contains(A.cnpj()));
        assertEquals(DadosUnidade.VAZIO, u.controlador(Unidade.SECUNDARIA).estado().dados());
        assertEquals(antes, Files.readString(arq), "nada foi gravado");
        // CNPJ em branco não conflita, e o da própria unidade pode ser reaplicado
        assertTrue(u.aplicar(Unidade.SECUNDARIA, new DadosUnidade("", "160805", "09/2026")).aplicado());
        assertTrue(u.aplicar(Unidade.MATRIZ, A).aplicado());
    }

    @Test
    void aplicarGravaOArquivoELeDeVolta() {
        Path arq = tmp.resolve("u.properties");
        UnidadesImpostos u = criar(UnidadesConfig.carregar(arq), arq);
        assertTrue(u.aplicar(Unidade.SECUNDARIA, B).aplicado());
        assertEquals(B, UnidadesConfig.carregar(arq).dados(Unidade.SECUNDARIA));
        assertEquals(B, u.controlador(Unidade.SECUNDARIA).estado().dados());
        assertEquals(Unidade.SECUNDARIA, u.unidadeDoCnpj(B.cnpj()).orElseThrow());
    }

    @Test
    void carregaDadosDoConfigNosEstados() throws Exception {
        Path arq = tmp.resolve("u.properties");
        UnidadesConfig.carregar(arq).com(Unidade.MATRIZ, A).gravar(arq);
        UnidadesImpostos u = criar(UnidadesConfig.carregar(arq), arq);
        assertEquals(A, u.controlador(Unidade.MATRIZ).estado().dados());
    }

    @Test
    void aplicarSemPermissaoNaoGrava() {
        Path arq = tmp.resolve("u.properties");
        UnidadesImpostos u = criar(UnidadesConfig.carregar(arq), arq);
        u.controlador(Unidade.MATRIZ).estado().iniciar(Fase.PLANILHA);
        assertFalse(u.aplicar(Unidade.SECUNDARIA, B).aplicado());
        assertFalse(Files.exists(arq));
        assertEquals(DadosUnidade.VAZIO, u.controlador(Unidade.SECUNDARIA).estado().dados());
    }

    @Test
    void mudarCnpjDaMatrizNaoZeraBeneficiariosDaSecundaria() {
        UnidadesImpostos u = criar();
        u.aplicar(Unidade.MATRIZ, A);
        u.aplicar(Unidade.SECUNDARIA, B);
        EstadoImpostos m = u.controlador(Unidade.MATRIZ).estado();
        EstadoImpostos s = u.controlador(Unidade.SECUNDARIA).estado();
        m.iniciarBeneficiario(1);
        m.concluirBeneficiario(1);
        s.iniciarBeneficiario(1);
        s.concluirBeneficiario(1);
        u.aplicar(Unidade.MATRIZ, new DadosUnidade("55666777000199", A.ug(), A.periodo()));
        assertTrue(m.proximoBeneficiario().isEmpty());
        assertEquals(2, s.proximoBeneficiario().getAsInt());
    }

    @Test
    void falhaAoGravarViraAvisoENaoErro() throws Exception {
        Path comum = tmp.resolve("arquivo");
        Files.writeString(comum, "x");
        Path arq = comum.resolve("x.properties");
        UnidadesImpostos u = criar(UnidadesConfig.carregar(arq), arq);
        ImpostosController.ResultadoAplicar r = u.aplicar(Unidade.MATRIZ, A);
        assertTrue(r.aplicado());
        assertFalse(r.aviso().isBlank());
        assertEquals(A, u.controlador(Unidade.MATRIZ).estado().dados());
    }
}
