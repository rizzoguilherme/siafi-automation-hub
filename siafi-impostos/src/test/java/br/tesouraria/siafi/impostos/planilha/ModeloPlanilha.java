package br.tesouraria.siafi.impostos.planilha;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Acesso à planilha-modelo fictícia (docs/modelo-planilha) e utilitários de teste. */
final class ModeloPlanilha {
    static final String CNPJ = "11111111111111";

    private ModeloPlanilha() {}

    static Path original() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (dir != null) {
            Path candidato = dir.resolve("docs/modelo-planilha/DARF Limite de Saque (2).xlsx");
            if (Files.isRegularFile(candidato)) {
                return candidato;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("docs/modelo-planilha não encontrado");
    }

    /** Cópia do modelo numa pasta temporária (o teste pode alterar à vontade). */
    static Path copia(Path pasta) throws IOException {
        Path destino = pasta.resolve(original().getFileName());
        Files.copy(original(), destino);
        return destino;
    }

    static void editar(Path arquivo, Consumer<Sheet> alteracao) throws IOException {
        XSSFWorkbook wb;
        try (InputStream in = Files.newInputStream(arquivo)) {
            wb = new XSSFWorkbook(in);
        }
        alteracao.accept(wb.getSheetAt(0));
        try (OutputStream out = Files.newOutputStream(arquivo)) {
            wb.write(out);
        }
        wb.close();
    }

    static XSSFWorkbook abrir(Path arquivo) throws IOException {
        try (InputStream in = Files.newInputStream(arquivo)) {
            return new XSSFWorkbook(in);
        }
    }
}
