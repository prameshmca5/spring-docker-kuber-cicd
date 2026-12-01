#!/bin/bash
# Start the pipeline's supporting services on Docker Desktop (not minikube)
# and (re)seed Vault. Safe to re-run: Vault dev mode keeps everything in
# memory, so it must be re-seeded after every container restart.
#
#   ./scripts/support-services.sh          # start + seed
#   ./scripts/support-services.sh stop     # stop containers (Sonar data is kept)
#
# Local secrets live in ~/.config/banking-e2e (mode 700), never in the repo:
#   sonar-admin-password, sonar-token, cosign.key, cosign.password, jwt-<env>,
#   db-<env>-mysql, db-<env>-postgres, admin-<env> (website admin password,
#   user bankadmin), ca.key + ca.crt (local root CA)
#
# Endpoints:  SonarQube http://localhost:9000   Vault http://localhost:8200 (token: root)
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SECRETS="$HOME/.config/banking-e2e"
SONAR_URL="http://localhost:9000"
VAULT_ADDR="http://localhost:8200"
VAULT_TOKEN="root"                     # dev mode only
ENVS=(sit oat)

# Never talk to minikube's daemon here, even if docker-env was eval'd.
unset DOCKER_HOST DOCKER_TLS_VERIFY DOCKER_CERT_PATH MINIKUBE_ACTIVE_DOCKERD
export DOCKER_CONTEXT=desktop-linux

if [ "${1:-}" = "stop" ]; then
  docker stop sonarqube vault 2>/dev/null || true
  exit 0
fi

mkdir -p "$SECRETS" && chmod 700 "$SECRETS"
rand() { openssl rand -base64 32 | tr -d '/+=' | cut -c1-"${1:-24}"; }
secret_file() {  # secret_file <name> <generator...> → creates once, prints path
  local f="$SECRETS/$1"; shift
  [ -s "$f" ] || { ( umask 077; "$@" > "$f" ); }
  echo "$f"
}

start_container() {  # start_container <name> <docker run args...>
  local name="$1"; shift
  if docker ps --format '{{.Names}}' | grep -qx "$name"; then
    echo "   $name already running"
  elif docker ps -a --format '{{.Names}}' | grep -qx "$name"; then
    docker start "$name" >/dev/null && echo "   $name started"
  else
    docker run -d --name "$name" "$@" >/dev/null && echo "   $name created"
  fi
}

wait_for() {  # wait_for <label> <seconds> <command...>
  local label="$1" max="$2"; shift 2
  for _ in $(seq 1 "$max"); do "$@" >/dev/null 2>&1 && return 0; sleep 1; done
  echo "ERROR: $label not ready after ${max}s" >&2; return 1
}

echo "=> Containers"
start_container sonarqube -p 9000:9000 --restart unless-stopped \
  -v sonarqube_data:/opt/sonarqube/data \
  -v sonarqube_extensions:/opt/sonarqube/extensions \
  -v sonarqube_logs:/opt/sonarqube/logs \
  sonarqube:community
start_container vault -p 8200:8200 --cap-add=IPC_LOCK --restart unless-stopped \
  -e VAULT_DEV_ROOT_TOKEN_ID="$VAULT_TOKEN" \
  -e VAULT_DEV_LISTEN_ADDRESS=0.0.0.0:8200 \
  hashicorp/vault

# ── SonarQube: first-run admin password + CI token ───────────────────────────
echo "=> SonarQube (first start can take ~2 min)"
wait_for SonarQube 300 sh -c "curl -sf $SONAR_URL/api/system/status | grep -q '\"status\":\"UP\"'"

ADMIN_PW_FILE="$SECRETS/sonar-admin-password"
if [ ! -s "$ADMIN_PW_FILE" ]; then
  NEW_PW="$(rand 20)Aa1!"
  # Default admin/admin must be changed before the API is usable.
  curl -sf -u admin:admin -X POST "$SONAR_URL/api/users/change_password" \
    --data-urlencode login=admin --data-urlencode previousPassword=admin \
    --data-urlencode "password=$NEW_PW"
  ( umask 077; printf '%s' "$NEW_PW" > "$ADMIN_PW_FILE" )
  echo "   admin password changed (saved to $ADMIN_PW_FILE)"
fi
ADMIN_PW="$(cat "$ADMIN_PW_FILE")"

TOKEN_FILE="$SECRETS/sonar-token"
if [ ! -s "$TOKEN_FILE" ]; then
  curl -sf -u "admin:$ADMIN_PW" -X POST "$SONAR_URL/api/user_tokens/revoke" -d name=ci-runner || true
  ( umask 077; curl -sf -u "admin:$ADMIN_PW" -X POST "$SONAR_URL/api/user_tokens/generate" \
    -d name=ci-runner -d type=GLOBAL_ANALYSIS_TOKEN | jq -r .token > "$TOKEN_FILE.tmp" )
  [ -s "$TOKEN_FILE.tmp" ] && [ "$(cat "$TOKEN_FILE.tmp")" != null ] || { echo "ERROR: Sonar token generation failed" >&2; exit 1; }
  ( umask 077; mv "$TOKEN_FILE.tmp" "$TOKEN_FILE" )
  echo "   CI analysis token created"
fi

# ── Cosign key pair (private key stays outside the repo) ─────────────────────
echo "=> Cosign"
COSIGN_PW_FILE="$(secret_file cosign.password rand 32)"
if [ ! -s "$SECRETS/cosign.key" ]; then
  ( cd "$SECRETS" && COSIGN_PASSWORD="$(cat "$COSIGN_PW_FILE")" cosign generate-key-pair >/dev/null 2>&1 )
  chmod 600 "$SECRETS/cosign.key"
  echo "   key pair generated"
fi
cp "$SECRETS/cosign.pub" "$REPO_DIR/cosign.pub"   # public half is committed

# ── Local root CA for HTTPS (scripts/certificates.sh hands it to cert-manager) ─
# Made once, valid 10 years. ca.key never leaves ~/.config/banking-e2e and
# Vault; ca.crt is public (trust it on the Mac: scripts/certificates.sh trust).
echo "=> Local CA"
if [ ! -s "$SECRETS/ca.key" ] || [ ! -s "$SECRETS/ca.crt" ]; then
  ( umask 077
    openssl req -x509 -newkey rsa:4096 -sha256 -days 3650 -nodes \
      -keyout "$SECRETS/ca.key" -out "$SECRETS/ca.crt" \
      -subj "/O=Banking local dev/CN=Banking Local Root CA" \
      -addext "basicConstraints=critical,CA:TRUE,pathlen:0" \
      -addext "keyUsage=critical,keyCertSign,cRLSign" 2>/dev/null )
  chmod 644 "$SECRETS/ca.crt"
  echo "   CA generated"
fi
echo "   $(openssl x509 -in "$SECRETS/ca.crt" -noout -subject -enddate | tr '\n' ' ')"

# ── Vault: seed KV (secret/ is kv-v2 in dev mode) ────────────────────────────
echo "=> Vault"
wait_for Vault 60 curl -sf "$VAULT_ADDR/v1/sys/health"
vault_put() {  # vault_put <path>  (JSON object on stdin)
  jq -c '{data: .}' | curl -sf -o /dev/null -H "X-Vault-Token: $VAULT_TOKEN" \
    -X POST --data @- "$VAULT_ADDR/v1/secret/data/$1"
  echo "   secret/$1"
}

for ENV in "${ENVS[@]}"; do
  # Random per-environment DB passwords, generated once and kept in
  # ~/.config/banking-e2e so a re-seed after a Vault restart gives the same
  # values (MySQL/Postgres only read them when their volume is first created).
  MYSQL_PW_FILE="$(secret_file "db-$ENV-mysql" rand 24)"
  PG_PW_FILE="$(secret_file "db-$ENV-postgres" rand 24)"
  jq -n --rawfile my "$MYSQL_PW_FILE" --rawfile pg "$PG_PW_FILE" \
    '{mysql_username: "root",     mysql_password: ($my | rtrimstr("\n")),
      postgres_username: "postgres", postgres_password: ($pg | rtrimstr("\n"))}' | vault_put "banking/$ENV/db"
  JWT_FILE="$(secret_file "jwt-$ENV" sh -c 'openssl rand -hex 32')"
  # Bank admin login for the website (ROLE_ADMIN: Customers, Employees pages).
  ADMIN_PW_FILE_ENV="$(secret_file "admin-$ENV" rand 20)"
  jq -n --rawfile jwt "$JWT_FILE" --rawfile apw "$ADMIN_PW_FILE_ENV" \
    '{jwt_secret: ($jwt | rtrimstr("\n")), admin_username: "bankadmin", admin_password: ($apw | rtrimstr("\n"))}' \
    | vault_put "banking/$ENV/auth"
done

jq -n --rawfile key "$SECRETS/cosign.key" --rawfile pw "$COSIGN_PW_FILE" \
  '{private_key: $key, password: $pw}' | vault_put ci/cosign
jq -n --rawfile tok "$TOKEN_FILE" --arg url "$SONAR_URL" \
  '{token: ($tok | rtrimstr("\n")), url: $url}' | vault_put ci/sonar
jq -n --rawfile crt "$SECRETS/ca.crt" --rawfile key "$SECRETS/ca.key" \
  '{certificate: $crt, private_key: $key}' | vault_put ci/ca
# ELK's elastic password (made by ECK; saved by scripts/elk.sh): restored too.
if [ -s "$SECRETS/elastic-password" ]; then
  jq -n --rawfile pw "$SECRETS/elastic-password" \
    '{username: "elastic", password: $pw, kibana: "https://kibana.banking.localhost"}' | vault_put ci/elastic
fi

echo ""
echo "Ready.  SonarQube $SONAR_URL (admin / see $ADMIN_PW_FILE)   Vault $VAULT_ADDR (token root)"
