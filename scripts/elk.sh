#!/bin/bash
# Central logging with ELK (Elasticsearch, Logstash, Kibana + Filebeat), run by
# the ECK operator. Manifests and settings in elk/.
#
#   ./scripts/elk.sh            # install or update (safe to re-run)
#
# Kibana: https://kibana.banking.localhost  user admin / admin
#   (KIBANA_ADMIN_PASSWORD to change it), or the built-in user elastic with the
#   password in ~/.config/banking-e2e/elastic-password (Vault secret/ci/elastic).
#   Discover → "Banking logs (service, level, trace)"; follow one request with
#   trace_id : "<X-Trace-Id of the response>".
# Needs scripts/certificates.sh (ClusterIssuer banking-ca) and scripts/ingress.sh.
# End-to-end check: scripts/log-check.sh.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ELK="$REPO_DIR/elk"
NS=logging
ECK_VERSION=3.5.0
SECRETS="$HOME/.config/banking-e2e"

echo "=> ECK operator $ECK_VERSION"
helm repo add elastic https://helm.elastic.co --force-update >/dev/null
helm upgrade --install elastic-operator elastic/eck-operator --version "$ECK_VERSION" \
  -n elastic-system --create-namespace --wait --timeout 5m >/dev/null
kubectl create namespace "$NS" --dry-run=client -o yaml | kubectl apply -f - >/dev/null

echo "=> Kibana login admin / admin (file realm, superuser)"
KIBANA_ADMIN_PASSWORD="${KIBANA_ADMIN_PASSWORD:-admin}"
HASH=$(htpasswd -nbBC 10 admin "$KIBANA_ADMIN_PASSWORD" | cut -d: -f2 | sed 's/^\$2y\$/$2a$/')
kubectl -n "$NS" create secret generic kibana-admin-user --from-literal=users="admin:$HASH" \
  --from-literal=users_roles="superuser:admin" --dry-run=client -o yaml | kubectl apply -f - >/dev/null

echo "=> Elasticsearch + Kibana"
for _ in $(seq 1 30); do kubectl apply -f "$ELK/elasticsearch-kibana.yaml" >/dev/null 2>&1 && break; sleep 5; done  # webhook warm-up
kubectl apply -f "$ELK/elasticsearch-kibana.yaml" >/dev/null
echo -n "   waiting for Elasticsearch"
for _ in $(seq 1 120); do
  [ "$(kubectl -n $NS get elasticsearch logs -o jsonpath='{.status.health}' 2>/dev/null)" = green ] && break
  echo -n "."; sleep 5
done; echo " $(kubectl -n $NS get elasticsearch logs -o jsonpath='{.status.health}')"

PW_FILE="$SECRETS/elastic-password"
( umask 077; kubectl -n $NS get secret logs-es-elastic-user -o jsonpath='{.data.elastic}' | base64 -d > "$PW_FILE" )
curl -sf -o /dev/null -H "X-Vault-Token: ${VAULT_TOKEN:-root}" -X POST \
  --data "$(jq -n --rawfile pw "$PW_FILE" '{data: {username: "elastic", password: $pw, kibana: "https://kibana.banking.localhost"}}')" \
  "${VAULT_ADDR:-http://localhost:8200}/v1/secret/data/ci/elastic" && echo "   elastic password stored in Vault secret/ci/elastic" \
  || echo "   (Vault not reachable: password only in $PW_FILE)"

# Port-forwards for the setup calls below.
ES_PORT=$((32000 + RANDOM % 500)); KB_PORT=$((32500 + RANDOM % 500))
kubectl -n $NS port-forward svc/logs-es-http "$ES_PORT:9200" >/dev/null 2>&1 & PF1=$!
trap 'kill $PF1 ${PF2:-} 2>/dev/null' EXIT
ES=(curl -sk -u "elastic:$(cat "$PW_FILE")" -H 'Content-Type: application/json')
for _ in $(seq 1 30); do "${ES[@]}" -f "https://127.0.0.1:$ES_PORT/" >/dev/null 2>&1 && break; sleep 1; done

echo "=> Retention (3 days) and index template logstash-banking-*"
"${ES[@]}" -f -o /dev/null -X PUT "https://127.0.0.1:$ES_PORT/_ilm/policy/banking-logs" \
  -d '{"policy":{"phases":{"hot":{"actions":{}},"delete":{"min_age":"3d","actions":{"delete":{}}}}}}'
"${ES[@]}" -f -o /dev/null -X PUT "https://127.0.0.1:$ES_PORT/_index_template/logstash-banking" -d @"$ELK/index-template.json"

echo "=> Logstash + Filebeat"
kubectl apply -f "$ELK/pipeline.yaml" >/dev/null
kubectl -n $NS rollout status statefulset/logs-ls --timeout=300s >/dev/null 2>&1 || true
kubectl -n $NS rollout status daemonset/filebeat-beat-filebeat --timeout=300s >/dev/null 2>&1 || true

echo "=> Kibana data view and saved search"
echo -n "   waiting for Kibana"
for _ in $(seq 1 90); do
  [ "$(kubectl -n $NS get kibana logs -o jsonpath='{.status.health}' 2>/dev/null)" = green ] && break
  echo -n "."; sleep 5
done; echo " $(kubectl -n $NS get kibana logs -o jsonpath='{.status.health}')"
kubectl -n $NS port-forward svc/logs-kb-http "$KB_PORT:5601" >/dev/null 2>&1 & PF2=$!
KB=(curl -s -u "elastic:$(cat "$PW_FILE")" -H 'kbn-xsrf: true')
for _ in $(seq 1 60); do "${KB[@]}" -f "http://127.0.0.1:$KB_PORT/api/status" >/dev/null 2>&1 && break; sleep 2; done
"${KB[@]}" -X POST "http://127.0.0.1:$KB_PORT/api/saved_objects/_import?overwrite=true" \
  -F file=@"$ELK/kibana-objects.ndjson" | jq -r '"   imported: \(.successCount) objects"'
"${KB[@]}" -o /dev/null -X POST "http://127.0.0.1:$KB_PORT/api/data_views/default" -H 'Content-Type: application/json' \
  -d '{"data_view_id":"banking-logs","force":true}'

# Kibana's Logs / Observability pages read only logs-* by default: add ours.
"${KB[@]}" -o /dev/null -X POST "http://127.0.0.1:$KB_PORT/api/kibana/settings" -H 'Content-Type: application/json' \
  -d '{"changes":{"observability:logSources":["logstash-banking-*","logs-*-*","logs-*","filebeat-*"],"defaultIndex":"banking-logs"}}'

kubectl -n $NS wait certificate kibana-tls --for=condition=Ready --timeout=120s >/dev/null
echo ""
kubectl -n $NS get elasticsearch,kibana,logstash,beat --no-headers 2>/dev/null | awk '{printf "   %-40s %s\n", $1, $2}'
code=$(curl -s -o /dev/null -m 10 --cacert "$SECRETS/ca.crt" -w '%{http_code}' https://kibana.banking.localhost/login || true)
echo "Kibana https://kibana.banking.localhost → $code   (admin / admin, or elastic / $PW_FILE)"
