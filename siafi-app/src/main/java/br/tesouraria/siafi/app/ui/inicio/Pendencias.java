package br.tesouraria.siafi.app.ui.inicio;

import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.RegistroDoMes;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.UnidadesConfig;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * O que a tela inicial lembra ao usuário, lido só dos dados desta máquina (nunca do SIAFI): documentos preenchidos sem
 * nota de pagamento informada e o imposto do período guardado em cada unidade. A ferramenta só sabe do que passou por
 * ela, e o texto diz isso. O que não der para ler não aparece: a tela inicial nunca mostra erro por causa disto.
 */
public record Pendencias(int documentosSemNp, List<Imposto> impostos) {
    /** O imposto de uma unidade que ainda não chegou à DARF. */
    public record Imposto(Unidade unidade, String texto) {}

    public static final Pendencias NENHUMA = new Pendencias(0, List.of());

    public Pendencias {
        impostos = List.copyOf(impostos);
    }

    public boolean vazia() {
        return documentosSemNp == 0 && impostos.isEmpty();
    }

    /** Lê disco e banco: chame fora da thread da janela. Nunca lança. */
    public static Pendencias ler(DhLancadaRepository dhs, Path arquivoUnidades) {
        return new Pendencias(semNp(dhs), impostos(arquivoUnidades));
    }

    private static int semNp(DhLancadaRepository dhs) {
        try {
            return (int) dhs.listar().stream()
                    .filter(d -> d.situacao() == DhLancadaRepository.Situacao.PREENCHIDA).count();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static List<Imposto> impostos(Path arquivoUnidades) {
        List<Imposto> lista = new ArrayList<>();
        try {
            UnidadesConfig config = UnidadesConfig.carregar(arquivoUnidades);
            for (Unidade u : Unidade.values()) {
                DadosUnidade dados = config.dados(u);
                if (!dados.prontoParaReinf()) continue;
                RegistroDoMes registro = RegistroDoMes.abrir(arquivoUnidades.getParent(), u, dados);
                if (!registro.aviso().isEmpty()) continue; // não deu para ler: não afirma nada
                String falta = switch (registro.andamentoDoAtual()) {
                    case NADA -> "nada registrado pela ferramenta ainda";
                    case REINF -> "Reinf já declarado, falta preencher a DARF";
                    case DARF -> null;
                };
                if (falta == null) continue;
                String qual = registro.numero() == 1 ? "" : " (" + registro.numero() + "º pagamento)";
                lista.add(new Imposto(u, "Impostos de " + dados.periodo() + ", " + u.rotulo() + qual + ": " + falta));
            }
        } catch (RuntimeException e) {
            return lista;
        }
        return lista;
    }
}
