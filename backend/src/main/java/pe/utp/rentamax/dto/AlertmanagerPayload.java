package pe.utp.rentamax.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;

/** Cuerpo que envia Alertmanager por webhook (formato v4). Solo se leen los campos necesarios. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AlertmanagerPayload(String status, List<Alerta> alerts) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Alerta(String status, Map<String, String> labels, Map<String, String> annotations,
                         String startsAt, String fingerprint) { }
}
