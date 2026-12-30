package br.tesouraria.siafi.app.ui.tema;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * As escolhas do usuário neste computador (tema, animações e dia de vencimento dos impostos), em
 * preferencias.properties, na pasta da ferramenta. Falha ao ler ou gravar nunca atrapalha: vale o padrão.
 */
public final class Preferencias {
    public static final int PRIMEIRO_DIA = 20;
    public static final int ULTIMO_DIA = 25;
    public static final int DIA_PADRAO = 22;

    private static final String CHAVE = "tema";
    private static final String CHAVE_ANIMACOES = "reduzirAnimacoes";
    private static final String CHAVE_DIA = "impostos.diaVencimento";
    private final Path arquivo;

    public Preferencias(Path arquivo) {
        this.arquivo = arquivo;
    }

    public static Preferencias padrao() {
        return new Preferencias(PastaLocal.base().resolve("preferencias.properties"));
    }

    public boolean escuro() {
        return "escuro".equals(ler().getProperty(CHAVE));
    }

    public void gravar(boolean escuro) {
        gravar(CHAVE, escuro ? "escuro" : "claro");
    }

    public boolean reduzirAnimacoes() {
        return "sim".equals(ler().getProperty(CHAVE_ANIMACOES));
    }

    public void gravarReduzirAnimacoes(boolean reduzir) {
        gravar(CHAVE_ANIMACOES, reduzir ? "sim" : "nao");
    }

    /** O dia de vencimento das DARFs que o cartão 1 dos Impostos já traz (20 a 25; fora disso, 22). */
    public int diaVencimento() {
        try {
            int dia = Integer.parseInt(ler().getProperty(CHAVE_DIA, "").strip());
            return dia >= PRIMEIRO_DIA && dia <= ULTIMO_DIA ? dia : DIA_PADRAO;
        } catch (NumberFormatException e) {
            return DIA_PADRAO;
        }
    }

    public void gravarDiaVencimento(int dia) {
        gravar(CHAVE_DIA, Integer.toString(dia));
    }

    private void gravar(String chave, String valor) {
        Properties p = ler();
        p.setProperty(chave, valor);
        try {
            Files.createDirectories(arquivo.getParent());
            try (OutputStream out = Files.newOutputStream(arquivo)) {
                p.store(out, "Siafi Automation Hub: preferencias de tela");
            }
        } catch (IOException | RuntimeException e) {
            // sem gravar, a escolha vale só até fechar a janela
        }
    }

    private Properties ler() {
        Properties p = new Properties();
        if (Files.isRegularFile(arquivo)) {
            try (InputStream in = Files.newInputStream(arquivo)) {
                p.load(in);
            } catch (IOException | RuntimeException e) {
                // arquivo ilegível: tema claro
            }
        }
        return p;
    }
}
