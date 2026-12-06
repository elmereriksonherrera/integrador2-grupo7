package pe.utp.rentamax.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Trazabilidad de cada peticion:
 *  - X-Request-Id: identificador unico (se respeta el que envie Nginx o el cliente si es valido) que se
 *    escribe en cada linea de log (MDC "requestId") y vuelve en la respuesta. Con el se encuentra en los logs
 *    la peticion exacta que reporto un usuario en su ticket.
 *  - X-Instancia: nombre de la replica que atendio (HOSTNAME del contenedor). En la demo de alta
 *    disponibilidad muestra como el balanceador reparte las peticiones entre replicas.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    private static final String INSTANCIA = System.getenv().getOrDefault("HOSTNAME", "local");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = request.getHeader("X-Request-Id");
        if (id == null || !id.matches("^[A-Za-z0-9-]{8,64}$")) {
            id = UUID.randomUUID().toString();
        }
        MDC.put("requestId", id);
        response.setHeader("X-Request-Id", id);
        response.setHeader("X-Instancia", INSTANCIA);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
        }
    }
}
