package pe.utp.rentamax.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Matriz de priorizacion impacto x urgencia (Sesion 27): la calcula el servidor, no el usuario. */
class TicketPrioridadTest {

    @ParameterizedTest(name = "{0} + {1} -> {2}")
    @DisplayName("Matriz impacto x urgencia")
    @CsvSource({
            "ALTO,ALTA,P1", "ALTO,MEDIA,P2", "MEDIO,ALTA,P2",
            "ALTO,BAJA,P3", "MEDIO,MEDIA,P3", "BAJO,ALTA,P3",
            "MEDIO,BAJA,P4", "BAJO,MEDIA,P4", "BAJO,BAJA,P4"})
    void matriz(String impacto, String urgencia, String esperada) {
        assertEquals(esperada, TicketService.prioridadPara(impacto, urgencia));
    }

    @org.junit.jupiter.api.Test
    @DisplayName("Valores fuera de la matriz se rechazan con 400")
    void invalido() {
        assertThrows(ResponseStatusException.class, () -> TicketService.prioridadPara("CRITICO", "YA"));
    }
}
