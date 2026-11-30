#!/bin/bash
# Set up (or repair) website access from the Mac through the minikube ingress.
#
#   http://sit.banking.localhost   → sit frontend   (after a deploy to sit)
#   http://oat.banking.localhost   → oat frontend   (after a deploy to oat)
#
# macOS and browsers resolve every *.localhost name to 127.0.0.1, so no
# /etc/hosts entries are needed. The ingress-nginx controller listens on the
# node's port 80 (hostPort); with the docker driver that port isn't reachable
# from the Mac, so a socat container on the "minikube" Docker network forwards
# the Mac's localhost:80 to it (same approach as registry-forward). It has
# --restart unless-stopped, so it comes back with Docker Desktop.
#
# Safe to re-run, e.g. after a Docker Desktop restart or minikube recreate.
set -euo pipefail

DOCKER="docker --context desktop-linux"
NAME=ingress-forward
HOST_PORT=80

if ! minikube addons list -o json | jq -e '.ingress.Status == "enabled"' >/dev/null; then
  echo "=> Enabling minikube ingress addon"
  minikube addons enable ingress
fi
kubectl -n ingress-nginx rollout status deploy/ingress-nginx-controller --timeout=180s

echo "=> Mac forwarder on localhost:$HOST_PORT"
if ! $DOCKER ps --format '{{.Names}}' | grep -qx "$NAME"; then
  $DOCKER rm -f "$NAME" >/dev/null 2>&1 || true
  $DOCKER run -d --name "$NAME" --restart unless-stopped \
    --network minikube -p "127.0.0.1:$HOST_PORT:80" \
    alpine/socat tcp-listen:80,fork,reuseaddr tcp-connect:minikube:80 >/dev/null
fi

# Any answer from nginx (404 for an unknown host is fine) means the path works.
for _ in $(seq 1 30); do
  code=$(curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:$HOST_PORT/" || true)
  [ "$code" != 000 ] && break; sleep 1
done
echo "   ingress answered HTTP $code on localhost:$HOST_PORT"

for env in sit oat; do
  host="$env.banking.localhost"
  if kubectl get ingress -n "$env" -o jsonpath='{.items[*].spec.rules[*].host}' 2>/dev/null | grep -qw "$host"; then
    echo "   http://$host  → $(curl -s -o /dev/null -m 10 -w '%{http_code}' "http://$host/")"
  else
    echo "   http://$host  (not deployed)"
  fi
done
