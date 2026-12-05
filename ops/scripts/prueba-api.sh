#!/bin/bash
# =====================================================================================
# Prueba de INTEGRACIÓN de las 3 capas (API -> servicio -> MySQL) contra un backend real.
# Cada caso imprime OK/FALLA y el script termina con código 1 si alguno falla.
# Variables: API (por defecto http://localhost:8088), OPERADOR_EMAIL/OPERADOR_PASS,
#            SUPERVISOR_EMAIL/SUPERVISOR_PASS, ADMIN_EMAIL/ADMIN_PASS, ALERT_WEBHOOK_TOKEN
# =====================================================================================
set -uo pipefail
API=${API:-http://localhost:8088}
OK=0; FALLA=0
REPORTE=${REPORTE:-/dev/null}
caso() { # caso "descripcion" esperado obtenido
  if [ "$2" == "$3" ]; then OK=$((OK+1)); echo "OK     $1 (HTTP $3)" | tee -a "$REPORTE";
  else FALLA=$((FALLA+1)); echo "FALLA  $1 (esperado $2, obtenido $3)" | tee -a "$REPORTE"; fi
}
pedir() { # pedir METODO RUTA TOKEN [JSON] -> deja el cuerpo en /tmp/r.json e imprime el código
  local extra=()
  [ -n "${3:-}" ] && extra+=(-H "Authorization: Bearer $3")
  [ -n "${4:-}" ] && extra+=(--data "$4")
  curl -s -o /tmp/r.json -w '%{http_code}' -X "$1" "$API$2" -H 'Content-Type: application/json' "${extra[@]}"
}
login() { pedir POST /api/auth/login "" "{\"email\":\"$1\",\"password\":\"$2\"}" >/dev/null; jq -r .token /tmp/r.json; }

HOY=$(TZ=America/Lima date +%F); FIN=$(TZ=America/Lima date -d '+3 day' +%F)
TOP=$(login "$OPERADOR_EMAIL" "$OPERADOR_PASS")
TSUP=$(login "$SUPERVISOR_EMAIL" "$SUPERVISOR_PASS")
TADM=$(login "$ADMIN_EMAIL" "$ADMIN_PASS")
caso "Login de los 3 roles devuelve JWT" "3" "$(for t in $TOP $TSUP $TADM; do [ ${#t} -gt 40 ] && echo x; done | wc -l | tr -d ' ')"

echo "--- Seguridad" | tee -a "$REPORTE"
caso "Sin token -> 401" 401 "$(pedir GET /api/alquileres)"
caso "Token alterado -> 401" 401 "$(pedir GET /api/alquileres "${TOP}x")"
caso "Operador crea equipo -> 403 (RBAC)" 403 "$(pedir POST /api/equipos "$TOP" '{"nombre":"Prueba","categoriaId":1,"tarifaDia":10}')"
caso "Operador entra a /api/admin -> 403" 403 "$(pedir GET /api/admin/usuarios "$TOP")"
caso "XSS en nombre de equipo -> 400" 400 "$(pedir POST /api/equipos "$TSUP" '{"nombre":"<script>alert(1)</script>","categoriaId":1,"tarifaDia":10}')"
caso "Webhook sin token -> 401" 401 "$(pedir POST /api/monitoreo/alertas "" '{"alerts":[]}')"

echo "--- Inventario (Front -> API -> MySQL)" | tee -a "$REPORTE"
caso "Supervisora registra equipo (codigo generado)" 201 "$(pedir POST /api/equipos "$TSUP" '{"nombre":"Cortadora de concreto 14 pulgadas","categoriaId":1,"tarifaDia":110.50}')"
EQ=$(jq -r .id /tmp/r.json); EQCOD=$(jq -r .codigo /tmp/r.json)
caso "El codigo sigue el patron EQ-NNN" "1" "$(echo "$EQCOD" | grep -cE '^EQ-[0-9]{3,}$')"
caso "El equipo aparece al listar" 200 "$(pedir GET /api/equipos "$TOP")"
caso "Listado contiene el nuevo equipo" "1" "$(jq "[.[]|select(.id==$EQ)]|length" /tmp/r.json)"

echo "--- Alquiler y devolución" | tee -a "$REPORTE"
caso "Operador registra alquiler" 201 "$(pedir POST /api/alquileres "$TOP" "{\"equipoId\":$EQ,\"clienteNombre\":\"Rosa Quispe\",\"clienteDni\":\"40123456\",\"inicio\":\"$HOY\",\"fin\":\"$FIN\"}")"
AL=$(jq -r .id /tmp/r.json)
caso "Total calculado por el servidor (3 x 110.50 = 331.50)" "true" "$(jq '.total == 331.5' /tmp/r.json)"
caso "Operador recibe DNI enmascarado" "40****56" "$(jq -r .clienteDni /tmp/r.json)"
caso "Mismo equipo otra vez -> 409 (ya no esta disponible)" 409 "$(pedir POST /api/alquileres "$TOP" "{\"equipoId\":$EQ,\"clienteNombre\":\"Otro Cliente\",\"clienteDni\":\"40999999\",\"inicio\":\"$HOY\",\"fin\":\"$FIN\"}")"
caso "DNI de 7 digitos -> 400" 400 "$(pedir POST /api/alquileres "$TOP" "{\"equipoId\":$EQ,\"clienteNombre\":\"Otro\",\"clienteDni\":\"4012345\",\"inicio\":\"$HOY\",\"fin\":\"$FIN\"}")"
caso "Supervisora ve el DNI completo (descifrado AES-GCM)" "40123456" "$(pedir GET /api/alquileres/$AL "$TSUP" >/dev/null; jq -r .clienteDni /tmp/r.json)"
caso "Equipo queda ALQUILADO" "ALQUILADO" "$(pedir GET /api/equipos/$EQ "$TOP" >/dev/null; jq -r .estado /tmp/r.json)"
caso "Devolucion danado sin observaciones -> 400" 400 "$(pedir POST /api/alquileres/$AL/devolucion "$TOP" '{"condicion":"DANADO","observaciones":""}')"
caso "Devolucion danado con observaciones" 200 "$(pedir POST /api/alquileres/$AL/devolucion "$TOP" '{"condicion":"DANADO","observaciones":"Disco de corte roto"}')"
caso "Equipo pasa a MANTENIMIENTO" "MANTENIMIENTO" "$(pedir GET /api/equipos/$EQ "$TOP" >/dev/null; jq -r .estado /tmp/r.json)"
caso "Devolver dos veces -> 409" 409 "$(pedir POST /api/alquileres/$AL/devolucion "$TOP" '{"condicion":"BUENO","observaciones":""}')"

echo "--- Gestión de incidentes" | tee -a "$REPORTE"
caso "Operador reporta incidente" 201 "$(pedir POST /api/incidentes "$TOP" '{"titulo":"Error 500 al registrar alquiler","descripcion":"Desde las 9:00 nadie puede registrar alquileres, sale Error 500.","modulo":"Alquileres","impacto":"ALTO","urgencia":"ALTA"}')"
TK=$(jq -r .id /tmp/r.json)
caso "Prioridad calculada en el servidor = P1" "P1" "$(jq -r .prioridad /tmp/r.json)"
caso "Solicitud de bajo impacto = P4" 201 "$(pedir POST /api/incidentes "$TOP" '{"titulo":"Logo desalineado","descripcion":"El logo se ve movido a la izquierda en el login.","modulo":"Login","impacto":"BAJO","urgencia":"BAJA"}')"
caso "  ...prioridad P4" "P4" "$(jq -r .prioridad /tmp/r.json)"
caso "Operador no puede asignar -> 403" 403 "$(pedir PUT /api/incidentes/$TK "$TOP" '{"estado":"EN_PROGRESO"}')"
caso "Operador no ve tickets ajenos (seed INC-0002) -> 404" 404 "$(pedir GET /api/incidentes/2 "$TOP")"
SUPID=$(pedir GET /api/incidentes/soporte "$TSUP" >/dev/null; jq -r '[.[]|select(.rol=="SUPERVISOR")][0].id' /tmp/r.json)
caso "Supervisora asigna y toma el ticket" 200 "$(pedir PUT /api/incidentes/$TK "$TSUP" "{\"asignadoAId\":$SUPID,\"estado\":\"EN_PROGRESO\"}")"
caso "Resolver sin solucion -> 400" 400 "$(pedir PUT /api/incidentes/$TK "$TSUP" '{"estado":"RESUELTO"}')"
caso "Resolver con solucion" 200 "$(pedir PUT /api/incidentes/$TK "$TSUP" '{"estado":"RESUELTO","solucion":"Rollback a la version anterior y correccion del indice"}')"
caso "SLA de respuesta cumplido" "true" "$(jq -r .slaRespuestaCumplido /tmp/r.json)"
caso "Solicitante confirma y cierra" 200 "$(pedir PUT /api/incidentes/$TK "$TOP" '{"estado":"CERRADO"}')"
caso "Historial con 5 eventos (creado, asignado, en progreso, resuelto, cerrado)" "5" "$(jq '.historial|length' /tmp/r.json)"

if [ -n "${ALERT_WEBHOOK_TOKEN:-}" ]; then
  echo "--- Evento -> incidente (webhook de Alertmanager)" | tee -a "$REPORTE"
  A='{"status":"firing","alerts":[{"status":"firing","labels":{"alertname":"PruebaIntegracion","instance":"api9:9091","severity":"critical"},"annotations":{"summary":"Alerta de prueba","description":"Generada por prueba-api.sh"}}]}'
  caso "Alerta critica crea ticket" 200 "$(pedir POST /api/monitoreo/alertas "$ALERT_WEBHOOK_TOKEN" "$A")"
  caso "Alerta repetida se deduplica" 200 "$(pedir POST /api/monitoreo/alertas "$ALERT_WEBHOOK_TOKEN" "$A")"
  pedir GET /api/incidentes "$TADM" >/dev/null
  caso "Un solo ticket MONITOREO P1 para la alerta" "1" "$(jq '[.[]|select(.titulo=="[Alerta] Alerta de prueba" and .prioridad=="P1" and .origen=="MONITOREO")]|length' /tmp/r.json)"
  R='{"status":"resolved","alerts":[{"status":"resolved","labels":{"alertname":"PruebaIntegracion","instance":"api9:9091","severity":"critical"},"annotations":{"summary":"Alerta de prueba"}}]}'
  caso "Alerta resuelta" 200 "$(pedir POST /api/monitoreo/alertas "$ALERT_WEBHOOK_TOKEN" "$R")"
  pedir GET /api/incidentes "$TADM" >/dev/null
  caso "  ...ticket pasa a RESUELTO" "RESUELTO" "$(jq -r '[.[]|select(.titulo=="[Alerta] Alerta de prueba")][0].estado' /tmp/r.json)"
fi

echo "=== Resultado: $OK OK, $FALLA FALLA" | tee -a "$REPORTE"
[ "$FALLA" -eq 0 ]
