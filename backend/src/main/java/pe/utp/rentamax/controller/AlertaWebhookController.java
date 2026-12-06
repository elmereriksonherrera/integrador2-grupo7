package pe.utp.rentamax.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import pe.utp.rentamax.dto.AlertmanagerPayload;
import pe.utp.rentamax.service.TicketService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Receptor del webhook de Alertmanager: convierte una alerta de Prometheus en un ticket de incidente
 * (evento -> incidente, Sesiones 29-30). No usa JWT porque quien llama es una maquina: se autentica con
 * un token compartido (ALERT_WEBHOOK_TOKEN) enviado como "Authorization: Bearer ...", comparado en tiempo
 * constante. Si la variable no esta definida, el endpoint queda deshabilitado (503).
 */
@RestController
@RequestMapping("/api/monitoreo/alertas")
public class AlertaWebhookController {

    private final TicketService ticketService;
    private final byte[] token;

    public AlertaWebhookController(TicketService ticketService,
                                   @Value("${app.alertas.token:}") String token) {
        this.ticketService = ticketService;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> recibir(@RequestHeader(value = "Authorization", required = false) String auth,
                                                       @RequestBody AlertmanagerPayload payload) {
        if (token.length == 0) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("status", 503, "error", "Webhook de alertas no configurado"));
        }
        byte[] recibido = (auth != null && auth.startsWith("Bearer ") ? auth.substring(7) : "")
                .getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(token, recibido)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("status", 401, "error", "Token de webhook invalido"));
        }
        int n = ticketService.procesarAlertas(payload);
        return ResponseEntity.ok(Map.of("procesadas", n));
    }
}
