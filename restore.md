# Prueba de respaldo y restauración

| Métrica | Valor |
|---|---|
| Archivo | `rentamax-20261206-003517.sql.gz.enc` (gzip + AES-256, con SHA-256) |
| Duración del respaldo | 0.2 s |
| RTO de datos (descifrar + restaurar + verificar) | 0.3 s |
| RPO medido en la prueba | 5.1 s (datos registrados después del respaldo) |
| RPO de diseño | 6 h (frecuencia del respaldo automático) |

| Tabla | Producción | Restaurada | Resultado |
|---|---|---|---|
| usuario | 3 | 3 | OK |
| equipo | 12 | 12 | OK |
| cliente | 6 | 6 | OK |
| alquiler | 5 | 5 | OK |
| devolucion | 3 | 3 | OK |
| ticket | 9 | 9 | OK |
| ticket_historial | 27 | 26 | OK (falta solo el dato posterior: RPO) |

Errores de verificación: 0 (regla 3-2-1-1-**0**)
