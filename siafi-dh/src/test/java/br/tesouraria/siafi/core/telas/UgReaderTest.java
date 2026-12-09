package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UgReaderTest {
    @Test
    void aceitaSeisDigitosComOuSemEspacos() {
        assertEquals(Optional.of("999001"), UgReader.interpretar("999001"));
        assertEquals(Optional.of("999001"), UgReader.interpretar(" 999001 \n"));
    }

    @Test
    void recusaOQueNaoEUmaUg() {
        assertEquals(Optional.empty(), UgReader.interpretar(""));
        assertEquals(Optional.empty(), UgReader.interpretar(null));
        assertEquals(Optional.empty(), UgReader.interpretar("99900"));
        assertEquals(Optional.empty(), UgReader.interpretar("9990012"));
    }
}
