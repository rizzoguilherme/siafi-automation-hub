package br.tesouraria.siafi.dh.deducao;

import br.tesouraria.siafi.core.calendario.Feriados;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatasDeducaoTest {
    @TempDir
    Path pasta;

    private LocalDate vencimento(LocalDate emissao) {
        return DatasDeducao.vencimento(emissao, Feriados.padrao(pasta));
    }

    @Test
    void emissaoEmOutubro_dia20ENovembroEFeriado_vaiPara23() {
        // 20/11/2026 é Consciência Negra (feriado nacional); 21 e 22 são fim de semana.
        assertEquals(LocalDate.of(2026, 11, 23), vencimento(LocalDate.of(2026, 10, 29)));
    }

    @Test
    void dia20Domingo_vaiParaSegunda21() {
        assertEquals(LocalDate.of(2026, 12, 21), vencimento(LocalDate.of(2026, 11, 5)));
    }

    @Test
    void dia20Util_naoAvanca() {
        assertEquals(LocalDate.of(2026, 8, 20), vencimento(LocalDate.of(2026, 7, 3)));
    }

    @Test
    void dezembroVaiParaJaneiro() {
        assertEquals(LocalDate.of(2027, 1, 20), vencimento(LocalDate.of(2026, 12, 10)));
    }
}
