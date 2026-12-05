#!/bin/bash
# Kong as the edge API gateway in front of the website and the API (kong/).
#
#   ./scripts/kong.sh          # install or update (safe to re-run)
#
# Then the Mac's https://*.banking.localhost goes through Kong:
#   ingress-forward (scripts/ingress.sh) targets Kong's NodePorts 30080/30443
#   instead of ingress-nginx, and the banking and Kibana Ingresses use class
#   "kong" (ansible group_vars ingress_class; elk/elasticsearch-kibana.yaml).
# Per-environment API plugins (rate limits) come with each deploy.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NS=kong
CHART_VERSION=0.24.0

echo "=> Kong (kong/ingress $CHART_VERSION, DB-less)"
helm repo add kong https://charts.konghq.com --force-update >/dev/null
helm upgrade --install kong kong/ingress --version "$CHART_VERSION" -n "$NS" --create-namespace \
  -f "$REPO_DIR/kong/values.yaml" --wait --timeout 10m >/dev/null
kubectl -n "$NS" rollout status deploy/kong-gateway --timeout=300s >/dev/null
kubectl -n "$NS" rollout status deploy/kong-controller --timeout=300s >/dev/null
echo "   running: $(kubectl -n "$NS" get deploy --no-headers | awk '{print $1" "$2}' | tr '\n' ' ')"

echo "=> Global plugins (request id, security headers, 1 MB request limit)"
for _ in $(seq 1 30); do kubectl apply -f "$REPO_DIR/kong/global-plugins.yaml" >/dev/null 2>&1 && break; sleep 4; done
kubectl apply -f "$REPO_DIR/kong/global-plugins.yaml" >/dev/null

echo "=> Existing Ingresses to class kong (the next deploy keeps them there)"
for ref in $(kubectl get ingress -A -o jsonpath='{range .items[?(@.spec.ingressClassName=="nginx")]}{.metadata.namespace}/{.metadata.name}{"\n"}{end}'); do
  kubectl -n "${ref%%/*}" patch ingress "${ref##*/}" --type merge -p '{"spec":{"ingressClassName":"kong"}}' >/dev/null
  kubectl -n "${ref%%/*}" annotate ingress "${ref##*/}" --overwrite konghq.com/protocols=https konghq.com/https-redirect-status-code=308 >/dev/null
  echo "   $ref"
done

echo "=> Mac forwarder to Kong"
EDGE=kong "$REPO_DIR/scripts/ingress.sh" | tail -4
