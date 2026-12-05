#!/bin/bash
# Set up (or repair) the persistent local registry.
#
#   In the cluster:  localhost:5000/<image>   (node hostPort; used by pods and build-images.sh)
#   On the Mac:      localhost:5001/<image>   (cosign, helm push, curl)
#
# Safe to re-run, e.g. after a Docker Desktop restart.
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOST_PORT=5001

# The minikube addon stores images in the container filesystem (lost on
# restart) and its registry-proxy also binds hostPort 5000, so remove it.
if minikube addons list -o json | jq -e '.registry.Status == "enabled"' >/dev/null; then
  echo "=> Disabling minikube registry addon"
  minikube addons disable registry
fi

echo "=> Applying k8s/registry.yaml"
kubectl apply -f "$REPO_DIR/k8s/registry.yaml"
kubectl rollout status deploy/registry -n registry --timeout=180s

# Fixed Mac port: a socat container on the "minikube" Docker network that
# forwards localhost:5001 to the node's port 5000. minikube's own published
# port for 5000 changes on every restart, so it isn't usable in scripts.
echo "=> Mac forwarder on localhost:$HOST_PORT"
# Fixed IP 192.168.49.250: with a dynamic one, after a Docker Desktop restart
# the forwarder could start first and take the minikube node's own address
# (192.168.49.2), so the node failed with "Address already in use".
FWD_IP=192.168.49.250
if [ "$(docker --context desktop-linux inspect registry-forward --format '{{(index .NetworkSettings.Networks "minikube").IPAMConfig.IPv4Address}}' 2>/dev/null)" != "$FWD_IP" ] \
   || ! docker --context desktop-linux ps --format '{{.Names}}' | grep -qx registry-forward; then
  docker --context desktop-linux rm -f registry-forward >/dev/null 2>&1 || true
  docker --context desktop-linux run -d --name registry-forward --restart unless-stopped \
    --network minikube --ip "$FWD_IP" -p "127.0.0.1:$HOST_PORT:5000" \
    alpine/socat tcp-listen:5000,fork,reuseaddr tcp-connect:minikube:5000 >/dev/null
fi

for _ in $(seq 1 30); do
  curl -sf "http://localhost:$HOST_PORT/v2/" >/dev/null && break; sleep 1
done
echo "   catalog: $(curl -sf "http://localhost:$HOST_PORT/v2/_catalog")"
