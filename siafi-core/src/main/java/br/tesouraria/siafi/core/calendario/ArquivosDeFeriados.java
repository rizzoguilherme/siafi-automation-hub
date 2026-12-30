package br.tesouraria.siafi.core.calendario;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Edita os arquivos de feriados que {@link Feriados} lê, um por ano. Mexe só na linha da data pedida: comentários e
 * as outras linhas ficam como estão. A gravação é atômica (ou o arquivo novo inteiro, ou o antigo).
 */
public final class ArquivosDeFeriados {
    /** Uma data e o que vem depois do "#" na linha (vazio se não houver). */
    public record Feriado(LocalDate data, String nome) {}

    private static final String BOM = "\uFEFF";
    private final Path pasta;

    public ArquivosDeFeriados(Path pasta) {
        this.pasta = pasta;
    }

    /** A pasta da ferramenta, já com os anos que vêm prontos (nunca por cima do que foi editado). */
    public static ArquivosDeFeriados padrao() {
        Path pasta = PastaLocal.base().resolve("feriados");
        Feriados.padrao(pasta);
        return new ArquivosDeFeriados(pasta);
    }

    /** Os anos que têm arquivo, do menor para o maior. */
    public List<Integer> anos() {
        List<Integer> anos = new ArrayList<>();
        if (!Files.isDirectory(pasta)) {
            return anos;
        }
        try (DirectoryStream<Path> arquivos = Files.newDirectoryStream(pasta, "????.txt")) {
            for (Path arquivo : arquivos) {
                String ano = arquivo.getFileName().toString().substring(0, 4);
                if (ano.matches("\\d{4}")) {
                    anos.add(Integer.parseInt(ano));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Não consegui ler a pasta de feriados.", e);
        }
        anos.sort(null);
        return anos;
    }

    /** Os feriados do ano, em ordem de data. Linha que não é uma data fica de fora (e continua no arquivo). */
    public List<Feriado> doAno(int ano) {
        List<Feriado> feriados = new ArrayList<>();
        for (String linha : linhas(ano)) {
            LocalDate data = dataDa(linha);
            if (data != null) {
                int comentario = linha.indexOf('#');
                feriados.add(new Feriado(data, comentario < 0 ? "" : linha.substring(comentario + 1).strip()));
            }
        }
        feriados.sort(Comparator.comparing(Feriado::data));
        return feriados;
    }

    /** Inclui o feriado no arquivo do ano da data, na posição certa. Recusa data repetida e ano sem arquivo. */
    public void incluir(LocalDate data, String nome) {
        if (!anos().contains(data.getYear())) {
            throw new IllegalArgumentException("Não há arquivo de feriados de " + data.getYear() + ".");
        }
        List<String> linhas = linhas(data.getYear());
        int posicao = linhas.size();
        for (int i = linhas.size() - 1; i >= 0; i--) {
            LocalDate outra = dataDa(linhas.get(i));
            if (data.equals(outra)) {
                throw new IllegalArgumentException("Este dia já está na lista de feriados.");
            }
            if (outra != null && outra.isAfter(data)) {
                posicao = i;
            }
        }
        String limpo = nome == null ? "" : nome.replaceAll("[\\s#]+", " ").strip();
        linhas.add(posicao, limpo.isEmpty() ? data.toString() : data + " # " + limpo);
        gravar(data.getYear(), linhas);
    }

    /** Tira o feriado do arquivo do ano; sem ele no arquivo, nada muda. */
    public void tirar(LocalDate data) {
        List<String> linhas = linhas(data.getYear());
        if (linhas.removeIf(linha -> data.equals(dataDa(linha)))) {
            gravar(data.getYear(), linhas);
        }
    }

    private List<String> linhas(int ano) {
        Path arquivo = pasta.resolve(ano + ".txt");
        if (!Files.isRegularFile(arquivo)) {
            return new ArrayList<>();
        }
        try {
            List<String> linhas = new ArrayList<>(Files.readAllLines(arquivo, StandardCharsets.UTF_8));
            if (!linhas.isEmpty() && linhas.get(0).startsWith(BOM)) {
                linhas.set(0, linhas.get(0).substring(1));
            }
            return linhas;
        } catch (IOException e) {
            throw new UncheckedIOException("Não consegui ler os feriados de " + ano + ".", e);
        }
    }

    private static LocalDate dataDa(String linha) {
        int comentario = linha.indexOf('#');
        try {
            return LocalDate.parse((comentario < 0 ? linha : linha.substring(0, comentario)).strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private void gravar(int ano, List<String> linhas) {
        Path arquivo = pasta.resolve(ano + ".txt");
        Path tmp = pasta.resolve(ano + ".txt.tmp");
        try {
            Files.write(tmp, linhas, StandardCharsets.UTF_8);
            Files.move(tmp, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignorado) {
                // sobra só o temporário: o arquivo de feriados está intacto
            }
            throw new UncheckedIOException("Não consegui gravar os feriados de " + ano + ".", e);
        }
    }
}
