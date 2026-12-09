package br.tesouraria.siafi.app.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CampoCnpjTest {
    @Test
    void quatorzeNumerosGanhamPontuacao() {
        assertEquals("11.222.333/0001-81", CampoCnpj.formatar("11222333000181"));
        assertEquals("11.222.333/0001-81", CampoCnpj.formatar(" 11.222.333/0001-81 "));
        assertEquals("11.222.333/0001-81", CampoCnpj.formatar("11222333/000181"));
    }

    @Test
    void onzeNumerosViramCpf() {
        org.junit.jupiter.api.Assertions.assertEquals("123.456.789-09", CampoCnpj.formatar("12345678909"));
    }

    @Test
    void incompletoFicaComoFoiDigitado() {
        assertEquals("1122233300018", CampoCnpj.formatar("1122233300018"));
        assertEquals("", CampoCnpj.formatar(""));
        assertEquals("", CampoCnpj.formatar(null));
    }

    @Test
    void campoPreenchidoDeForaFicaFormatado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        String texto = FxTeste.naThread(() -> {
            javafx.scene.control.TextField campo = new javafx.scene.control.TextField();
            CampoCnpj.formatarSozinho(campo);
            campo.setText("11222333000181");
            return campo.getText();
        });
        assertEquals("11.222.333/0001-81", texto);
    }
}
