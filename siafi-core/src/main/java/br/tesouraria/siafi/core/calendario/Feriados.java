package br.tesouraria.siafi.core.calendario;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Feriados {
    private static final int[] ANOS_INICIAIS = {2026, 2027};

    private final Map<Integer, Set<LocalDate>> porAno;

    private Feriados(Map<Integer, Set<LocalDate>> porAno) {
        this.porAno = porAno;
    }

    /** Lê os arquivos AAAA.txt da pasta: uma data AAAA-MM-DD por linha, "#" começa comentário. */
    public static Feriados carregar(Path pasta) {
        Map<Integer, Set<LocalDate>> porAno = new HashMap<>();
        if (Files.isDirectory(pasta)) {
            try (DirectoryStream<Path> arquivos = Files.newDirectoryStream(pasta, "????.txt")) {
                for (Path arquivo : arquivos) {
                    String nome = arquivo.getFileName().toString();
                    if (nome.substring(0, 4).matches("\\d{4}")) {
                        porAno.put(Integer.parseInt(nome.substring(0, 4)), ler(arquivo));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Não consegui ler a pasta de feriados " + pasta + ".", e);
            }
        }
        return new Feriados(porAno);
    }

    /** Pasta feriados da {@link PastaLocal}, copiando dos recursos os arquivos que faltarem. */
    public static Feriados padrao() {
        return padrao(PastaLocal.base().resolve("feriados"));
    }

    /** Como padrao(), numa pasta à escolha. Nunca sobrescreve um arquivo que o usuário já editou. */
    public static Feriados padrao(Path pasta) {
        try {
            Files.createDirectories(pasta);
            for (int ano : ANOS_INICIAIS) {
                Path destino = pasta.resolve(ano + ".txt");
                if (Files.exists(destino)) {
                    continue;
                }
                try (InputStream in = Feriados.class.getResourceAsStream("/br/tesouraria/siafi/feriados/" + ano + ".txt")) {
                    if (in == null) {
                        throw new IllegalStateException("Falta o recurso de feriados de " + ano + ".");
                    }
                    Files.copy(in, destino, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Não consegui preparar a pasta de feriados " + pasta + ".", e);
        }
        return carregar(pasta);
    }

    private static Set<LocalDate> ler(Path arquivo) throws IOException {
        Set<LocalDate> datas = new HashSet<>();
        int numeroLinha = 0;
        for (String linha : Files.readAllLines(arquivo, StandardCharsets.UTF_8)) {
            numeroLinha++;
            int comentario = linha.indexOf('#');
            String texto = (comentario >= 0 ? linha.substring(0, comentario) : linha).strip();
            if (texto.startsWith("﻿")) {
                texto = texto.substring(1).strip();
            }
            if (texto.isEmpty()) {
                continue;
            }
            try {
                datas.add(LocalDate.parse(texto));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Data inválida em " + arquivo.getFileName() + ", linha "
                        + numeroLinha + ": use AAAA-MM-DD.", e);
            }
        }
        return datas;
    }

    /** Falso em fim de semana e feriado; lança se não há arquivo do ano da data. */
    public boolean ehDiaUtil(LocalDate data) {
        Set<LocalDate> feriadosDoAno = porAno.get(data.getYear());
        if (feriadosDoAno == null) {
            throw new FeriadosAusentesException(data.getYear());
        }
        DayOfWeek dia = data.getDayOfWeek();
        return dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY && !feriadosDoAno.contains(data);
    }
}
