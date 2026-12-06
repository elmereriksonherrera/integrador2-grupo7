# Prueba de failover (alta disponibilidad)

| Métrica | Valor |
|---|---|
| Peticiones enviadas | 449 |
| Peticiones fallidas | 0 (0.00 %) |
| Disponibilidad durante la prueba | 100.00 % |
| RTO percibido por el usuario (mayor ventana de errores) | 0.0 s |
| Tiempo de reincorporación de api1 al pool tras reiniciarla | 13.9 s |
| Reparto antes de la caída | api1: 23, api2: 22, api3: 24 |
| Reparto con api1 caída | api2: 137, api3: 135 |
| Reparto tras la recuperación | api1: 14, api2: 15, api3: 16 |
| Alerta en Prometheus | [{"estado":"firing","instancia":"api1:9091"}] |
