#!/usr/bin/env bash
set -euo pipefail

# 1. Actualización base
apt-get update && apt-get upgrade -y
apt-get install -y curl ca-certificates ufw

# 2. Firewall básico (ajustar puertos de túnel según config)
ufw default deny incoming
ufw default allow outgoing
ufw allow 22/tcp
ufw allow 80/tcp
ufw allow 443/tcp
ufw --force enable

# 3. Docker oficial si no está instalado
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sh
fi

mkdir -p /opt/marzban /var/lib/marzban
echo "Base lista. Copiar docker-compose.yml y .env a /opt/marzban y ejecutar: docker compose up -d"
