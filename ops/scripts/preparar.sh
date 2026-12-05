#!/bin/bash
# Genera ops/.env y ops/secrets/alert_token con secretos ALEATORIOS (no se suben a Git).
# Ejecutar una sola vez antes de "docker compose up". Requiere openssl.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -f .env ]; then echo ".env ya existe: no se sobrescribe."; else
  cat > .env <<ENV
MYSQL_PASSWORD=$(openssl rand -hex 16)
MYSQL_ROOT_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')
DATA_ENCRYPTION_KEY=$(openssl rand -base64 32 | tr -d '\n')
ALERT_WEBHOOK_TOKEN=$(openssl rand -hex 24)
BACKUP_PASSPHRASE=$(openssl rand -base64 32 | tr -d '\n')
GRAFANA_ADMIN_PASSWORD=$(openssl rand -hex 12)
CORS_ORIGINS=http://localhost:8080
ENV
  echo "Creado ops/.env"
fi
mkdir -p secrets
grep '^ALERT_WEBHOOK_TOKEN=' .env | cut -d= -f2- | tr -d '\n' > secrets/alert_token
chmod 600 .env
chmod 644 secrets/alert_token   # Alertmanager corre como usuario "nobody" y debe poder leerlo
echo "Listo. Ahora: docker compose up -d --build"
