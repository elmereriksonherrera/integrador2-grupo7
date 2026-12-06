package pe.utp.rentamax.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Reloj unico de la aplicacion en hora de Peru. Los servicios piden la fecha a este Clock
 * (no a LocalDate.now() directo): asi el servidor en Virginia (Render) calcula atrasos y moras con
 * la fecha de Lima, y las pruebas unitarias pueden fijar la fecha.
 */
@Configuration
public class TiempoConfig {

    @Bean
    public Clock clock(@Value("${app.zona:America/Lima}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}
