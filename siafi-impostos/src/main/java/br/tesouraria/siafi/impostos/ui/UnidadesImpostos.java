package br.tesouraria.siafi.impostos.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import br.tesouraria.siafi.impostos.UnidadesConfig;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;

/**
 * Os dois controladores (Matriz e Secundária) e o arquivo com os dados das unidades. Só uma execução por vez no
 * total: cada controlador consulta o da outra unidade. Sem Swing.
 */
public final class UnidadesImpostos {
    private final Map<Unidade, ImpostosController> controladores;
    private final Path arquivo;
    private final List<String> avisos = new ArrayList<>();
    private UnidadesConfig config;

    public UnidadesImpostos(Map<Unidade, ImpostosController> controladores, UnidadesConfig config, Path arquivo) {
        this.controladores = new EnumMap<>(Objects.requireNonNull(controladores));
        this.config = Objects.requireNonNull(config);
        this.arquivo = arquivo;
        this.avisos.addAll(config.avisos());
        for (Unidade u : Unidade.values()) {
            ImpostosController c = Objects.requireNonNull(this.controladores.get(u));
            c.estado().dados(config.dados(u));
            Unidade outra = u == Unidade.MATRIZ ? Unidade.SECUNDARIA : Unidade.MATRIZ;
            ImpostosController daOutra = Objects.requireNonNull(this.controladores.get(outra));
            c.ocupadoNaOutra(daOutra::ocupadoAqui);
        }
    }

    public ImpostosController controlador(Unidade u) { return controladores.get(u); }

    public boolean ocupado() {
        return controladores.values().stream().anyMatch(ImpostosController::ocupadoAqui);
    }

    /**
     * Aplica os dados na unidade e, se valeu, grava o arquivo. Falha ao gravar não desfaz: vira aviso no resultado
     * (a mudança vale nesta sessão).
     */
    public synchronized ImpostosController.ResultadoAplicar aplicar(Unidade u, DadosUnidade dados) {
        Unidade outra = u == Unidade.MATRIZ ? Unidade.SECUNDARIA : Unidade.MATRIZ;
        String cnpjDaOutra = controladores.get(outra).estado().dados().cnpj();
        if (!dados.cnpj().isBlank() && dados.cnpj().equals(cnpjDaOutra)) {
            return new ImpostosController.ResultadoAplicar(false,
                    "Este CNPJ já está definido para a unidade " + outra.rotulo() + "; cada unidade tem o seu.");
        }
        ImpostosController.ResultadoAplicar r = controladores.get(u).aplicarDados(dados);
        if (!r.aplicado()) return r;
        config = config.com(u, dados);
        String aviso = r.aviso();
        try {
            config.gravar(arquivo);
        } catch (IOException | RuntimeException e) {
            String falha = "Não foi possível guardar os dados das unidades; eles valem só até fechar o programa.";
            aviso = aviso.isEmpty() ? falha : aviso + "\n" + falha;
        }
        return new ImpostosController.ResultadoAplicar(true, aviso);
    }

    /** Avisos de leitura do arquivo (campos inválidos deixados vazios). */
    public List<String> avisos() { return List.copyOf(avisos); }

    public synchronized Optional<Unidade> unidadeDoCnpj(String cnpj14) { return config.unidadeDoCnpj(cnpj14); }

    public void aoMudar(Runnable r) {
        controladores.values().forEach(c -> c.aoMudar(r));
    }
}
