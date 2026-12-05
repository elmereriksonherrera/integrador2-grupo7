#!/bin/bash
# Carga el esquema v1 + migración v2 + datos en un MySQL de CI y fija contraseñas de prueba
# (aleatorias por ejecución) para los 3 usuarios del seed. Uso: MYSQL="mysql -h... -u..." ./preparar-bd-ci.sh
set -euo pipefail
cd "$(dirname "$0")/../.."
for f in schema_v1.sql seed_v1.sql migracion_v1_a_v2.sql seed_v2.sql; do
  echo "Cargando $f"; $MYSQL < "database/$f"
done
pip install -q bcrypt >/dev/null 2>&1 || pip install -q --break-system-packages bcrypt >/dev/null
hash() { python3 -c 'import bcrypt,sys;print(bcrypt.hashpw(sys.argv[1].encode(),bcrypt.gensalt(10)).decode())' "$1"; }
$MYSQL rentamax -e "
UPDATE usuario SET contrasena_hash='$(hash "$OPERADOR_PASS")' WHERE correo='$OPERADOR_EMAIL';
UPDATE usuario SET contrasena_hash='$(hash "$SUPERVISOR_PASS")' WHERE correo='$SUPERVISOR_EMAIL';
UPDATE usuario SET contrasena_hash='$(hash "$ADMIN_PASS")' WHERE correo='$ADMIN_EMAIL';"
$MYSQL --table rentamax < database/verificacion_conteos.sql
