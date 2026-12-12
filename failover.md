# Prueba de failover (alta disponibilidad)

| Métrica | Valor |
|---|---|
| Peticiones enviadas | 481 |
| Peticiones fallidas | 0 (0.00 %) |
| Disponibilidad durante la prueba | 100.00 % |
| RTO percibido por el usuario (mayor ventana de errores) | 0.0 s |
| Tiempo de reincorporación de api1 al pool tras reiniciarla | 20.9 s |
| Reparto antes de la caída | api1: 24, api2: 21, api3: 23 |
| Reparto con api1 caída | api2: 136, api3: 138 |
| Reparto tras la recuperación | api1: 14, api2: 17, api3: 16 |
| Alerta en Prometheus | [{"estado":"firing","instancia":"api1:9091"}] |
