#!/bin/bash
# Cloud-init para la instancia EC2 de DigitalFix (Ubuntu 22.04).
# Instala Docker, clona el repo, crea el .env y levanta las pilas de compose.
# Los valores AZURE_* se insertan al lanzar la instancia; las contraseñas se generan en ella.

set -euo pipefail

AZURE_TENANT_ID='__AZURE_TENANT_ID__'
AZURE_API_CLIENT_ID='__AZURE_API_CLIENT_ID__'

export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y ca-certificates curl git
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo $VERSION_CODENAME) stable" \
  > /etc/apt/sources.list.d/docker.list
apt-get update -y
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin

# Swap de respaldo para absorber picos de memoria durante la compilación.
# Los límites de Docker y de la JVM controlan el consumo normal de RAM.
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

cd /opt
rm -rf CloudNative
git clone https://github.com/yasser-duoc/CloudNative.git
cd CloudNative

: "${AZURE_TENANT_ID:?AZURE_TENANT_ID must be configured}"
: "${AZURE_API_CLIENT_ID:?AZURE_API_CLIENT_ID must be configured}"
SECRETS_FILE=/etc/digitalfix-secrets.env
if [ -s "$SECRETS_FILE" ]; then
  . "$SECRETS_FILE"
fi
POSTGRES_USER="${POSTGRES_USER:-digitalfix}"
POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-$(openssl rand -hex 24)}"
RABBITMQ_PASSWORD="${RABBITMQ_PASSWORD:-$(openssl rand -hex 24)}"
RABBITMQ_ERLANG_COOKIE="${RABBITMQ_ERLANG_COOKIE:-$(openssl rand -hex 24)}"

umask 077
cat > "$SECRETS_FILE" <<EOF
POSTGRES_USER=${POSTGRES_USER}
POSTGRES_PASSWORD=${POSTGRES_PASSWORD}
RABBITMQ_PASSWORD=${RABBITMQ_PASSWORD}
RABBITMQ_ERLANG_COOKIE=${RABBITMQ_ERLANG_COOKIE}
EOF
chmod 600 "$SECRETS_FILE"

umask 077
cat > infrastructure/.env <<EOF
AZURE_TENANT_ID=${AZURE_TENANT_ID}
AZURE_API_CLIENT_ID=${AZURE_API_CLIENT_ID}
POSTGRES_USER=${POSTGRES_USER}
POSTGRES_PASSWORD=${POSTGRES_PASSWORD}
RABBITMQ_USER=digitalfix
RABBITMQ_PASSWORD=${RABBITMQ_PASSWORD}
RABBITMQ_ERLANG_COOKIE=${RABBITMQ_ERLANG_COOKIE}
KAFKA_BOOTSTRAP_SERVERS=kafka-1:29092,kafka-2:29092,kafka-3:29092
EOF
chmod 600 infrastructure/.env

docker network create digitalfix-net || true
docker compose -f infrastructure/compose.rabbitmq.yml --env-file infrastructure/.env up -d
docker compose -f infrastructure/compose.postgres.yml --env-file infrastructure/.env up -d
until docker inspect --format='{{.State.Health.Status}}' digitalfix-postgres 2>/dev/null | grep -q healthy; do
  sleep 5
done

docker compose -f infrastructure/compose.kafka.yml --env-file infrastructure/.env up -d
sleep 20
docker compose -f infrastructure/compose.kafka-ui.yml --env-file infrastructure/.env up -d

# Construir un servicio a la vez evita que Maven consuma toda la RAM disponible.
export COMPOSE_PARALLEL_LIMIT=1
docker compose -f infrastructure/compose.apps.yml --env-file infrastructure/.env build
docker compose -f infrastructure/compose.apps.yml --env-file infrastructure/.env up -d

echo "DigitalFix stack desplegado" > /var/log/digitalfix-deploy.done
