#!/bin/bash
# Set up (or repair) website access from the Mac through the minikube ingress.
#
#   https://sit.banking.localhost  → sit frontend   (after a deploy to sit)
#   https://oat.banking.localhost  → oat frontend   (after a deploy to oat)
#   http:// redirects to https:// (certificates: scripts/certificates.sh)
#
# macOS and browsers resolve every *.localhost name to 127.0.0.1, so no
# /etc/hosts entries are needed. The ingress-nginx controller listens on the
# node's ports 80 and 443 (hostPort); with the docker driver those aren't
# reachable from the Mac, so a socat container on the "minikube" Docker network
# forwards the Mac's localhost:80 and :443 to them (same approach as
# registry-forward). TLS passes through untouched (TCP), so browsers see the
# ingress's certificate. It has
# --restart unless-stopped, so it comes back with Docker Desktop.
#
# Safe to re-run, e.g. after a Docker Desktop restart or minikube recreate.
set -euo pipefail

DOCKER="docker --context desktop-linux"
NAME=ingress-forward

if ! minikube addons list -o json | jq -e '.ingress.Status == "enabled"' >/dev/null; then
  echo "=> Enabling minikube ingress addon"
  minikube addons enable ingress
fi
kubectl -n ingress-nginx rollout status deploy/ingress-nginx-controller --timeout=180s

# Edge: Kong when installed (scripts/kong.sh, NodePorts 30080/30443), else
# ingress-nginx on the node's ports 80/443.
if [ "${EDGE:-}" = kong ] || kubectl -n kong get svc kong-gateway-proxy >/dev/null 2>&1; then
  EDGE=kong; HTTP_TARGET=30080; HTTPS_TARGET=30443
else
  EDGE=ingress-nginx; HTTP_TARGET=80; HTTPS_TARGET=443
fi

echo "=> Mac forwarder on localhost:80 and :443 → $EDGE"
# Recreated if missing, from before HTTPS (port 80 only) or without its fixed
# IP 192.168.49.251 (a dynamic IP could take the minikube node's own address
# after a Docker Desktop restart: "Address already in use", node won't start).
FWD_IP=192.168.49.251
if ! $DOCKER port "$NAME" 443/tcp >/dev/null 2>&1 \
   || [ "$($DOCKER inspect "$NAME" --format '{{(index .NetworkSettings.Networks "minikube").IPAMConfig.IPv4Address}}' 2>/dev/null)" != "$FWD_IP" ] \
   || [ "$($DOCKER inspect "$NAME" --format '{{index .Config.Labels "edge"}}' 2>/dev/null)" != "$EDGE" ] \
   || ! $DOCKER ps --format '{{.Names}}' | grep -qx "$NAME"; then
  $DOCKER rm -f "$NAME" >/dev/null 2>&1 || true
  $DOCKER run -d --name "$NAME" --restart unless-stopped --label edge="$EDGE" \
    --network minikube --ip "$FWD_IP" -p 127.0.0.1:80:80 -p 127.0.0.1:443:443 \
    --entrypoint sh alpine/socat -c \
    "socat tcp-listen:80,fork,reuseaddr tcp-connect:minikube:$HTTP_TARGET &
     exec socat tcp-listen:443,fork,reuseaddr tcp-connect:minikube:$HTTPS_TARGET" >/dev/null
fi

# Any answer from nginx (404 for an unknown host is fine) means the path works.
for _ in $(seq 1 30); do
  code=$(curl -s -o /dev/null -m 5 -w '%{http_code}' "http://127.0.0.1:80/" || true)
  [ "$code" != 000 ] && break; sleep 1
done
echo "   ingress answered HTTP $code on localhost:80"

CA="$HOME/.config/banking-e2e/ca.crt"
for env in sit oat; do
  host="$env.banking.localhost"
  if kubectl get ingress -n "$env" -o jsonpath='{.items[*].spec.rules[*].host}' 2>/dev/null | grep -qw "$host"; then
    code=$(curl -s -o /dev/null -m 10 --cacert "$CA" -w '%{http_code}' "https://$host/" || true)
    [ "$code" = 000 ] && code="no verified HTTPS (redeploy, or ./scripts/cert-check.sh)"
    echo "   https://$host  → $code"
  else
    echo "   https://$host  (not deployed)"
  fi
done
