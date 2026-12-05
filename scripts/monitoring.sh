#!/bin/bash
# Prometheus + Grafana for the banking cluster.
#
#   ./scripts/monitoring.sh          # install or update
#
# Grafana: https://grafana.banking.localhost  admin / admin
# Prometheus: kubectl port-forward -n monitoring svc/monitoring-prometheus 9090:9090
set -euo pipefail
REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NS=monitoring
CHART_VERSION=65.1.1   # kube-prometheus-stack

echo "=> kube-prometheus-stack $CHART_VERSION"
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts --force-update >/dev/null
helm upgrade --install monitoring prometheus-community/kube-prometheus-stack \
  --version "$CHART_VERSION" -n "$NS" --create-namespace \
  -f "$REPO_DIR/monitoring/values.yaml" \
  --set grafana.sidecar.dashboards.enabled=true \
  --wait --timeout 10m 2>&1 | tail -3

echo "=> Banking dashboard ConfigMap"
kubectl create configmap banking-dashboard \
  -n "$NS" \
  --from-file=banking.json="$REPO_DIR/monitoring/banking-dashboard.json" \
  --dry-run=client -o yaml | \
  kubectl label -f - --dry-run=client -o yaml --local grafana_dashboard="1" | \
  kubectl apply -f -

echo "=> Hosts entry for grafana.banking.localhost"
if ! grep -q "grafana.banking.localhost" /etc/hosts 2>/dev/null; then
  echo "Add to /etc/hosts (127.0.0.1 is already there for *.banking.localhost):"
  echo "  grep -q grafana.banking.localhost /etc/hosts || echo '127.0.0.1 grafana.banking.localhost' | sudo tee -a /etc/hosts"
fi

echo ""
echo "Grafana:    https://grafana.banking.localhost  (admin / admin)"
echo "Prometheus: kubectl port-forward -n monitoring svc/monitoring-kube-prometheus-prometheus 9090:9090"
