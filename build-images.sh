#!/bin/bash
# Build service images, tag them with the git SHA and push them to the
# minikube registry addon (localhost:5000 inside the cluster node).
#
#   ./build-images.sh                      # all services + frontend
#   ./build-images.sh api-gateway auth-service react-frontend
#
# Env overrides:
#   IMAGE_TAG    tag to use (default: short git SHA, "-dirty" if uncommitted changes)
#   REGISTRY     registry prefix (default: localhost:5000)
#   PREBUILT=1   package the jar already in <module>/target with the module's own
#                Dockerfile (run ./mvnw package first). Much faster: CI uses this.
#                Default: compile inside Docker with the root multi-stage Dockerfile.
#   IMAGES_FILE  write one "image@sha256:digest" line per pushed image (for signing)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REGISTRY="${REGISTRY:-localhost:5000}"

if [ -z "${IMAGE_TAG:-}" ]; then
  IMAGE_TAG="$(git -C "$SCRIPT_DIR" rev-parse --short=12 HEAD)"
  if [ -n "$(git -C "$SCRIPT_DIR" status --porcelain)" ]; then
    IMAGE_TAG="${IMAGE_TAG}-dirty"
  fi
fi

# Build with minikube's Docker daemon, so "localhost:5000" is the node's
# registry-proxy and no insecure-registry setup is needed.
if command -v minikube >/dev/null 2>&1; then
  # Images are built by the node's Docker daemon. With the containerd runtime
  # (minikube's default in newer versions) docker-env falls back to an
  # experimental buildkit path that fails, so stop early with a clear message.
  RUNTIME="$(kubectl get nodes -o jsonpath='{.items[0].status.nodeInfo.containerRuntimeVersion}' 2>/dev/null || true)"
  case "$RUNTIME" in
    docker://*) ;;
    *) echo "ERROR: minikube must use the Docker container runtime (found '${RUNTIME:-unknown}')." >&2
       echo "       Recreate it: minikube delete && minikube start --driver=docker --container-runtime=docker --kubernetes-version=v1.35.1 --cpus=6 --memory=12g --addons=ingress,metrics-server" >&2
       echo "       then ./scripts/registry.sh" >&2
       exit 1 ;;
  esac
  eval "$(minikube docker-env --shell bash)"
fi

# module:image-name (bash 3 compatible)
SERVICES=(
  "discovery-server:springbootapps-discovery-server"
  "api-gateway:springbootapps-api-gateway"
  "account-service:springbootapps-account-service"
  "customer-service:springbootapps-customer-service"
  "transaction-service:springbootapps-transaction-service"
  "notification-service:springbootapps-notification-service"
  "payment-service:springbootapps-payment-service"
  "common-service:springbootapps-common-service"
  "employee-service:springbootapps-employee-service"
  "auth-service:springbootapps-auth-service"
  "react-frontend:springbootapps-react-frontend"
)

wanted() {
  [ "$#" -eq 1 ] && return 0          # no filter given → build everything
  local m="$1"; shift
  for a in "$@"; do [ "$a" = "$m" ] && return 0; done
  return 1
}

echo "Registry: $REGISTRY   Tag: $IMAGE_TAG   Prebuilt jars: ${PREBUILT:-0}"
BUILT=()
[ -n "${IMAGES_FILE:-}" ] && : > "$IMAGES_FILE"

for ENTRY in "${SERVICES[@]}"; do
  MODULE="${ENTRY%%:*}"
  IMAGE="$REGISTRY/${ENTRY##*:}"
  wanted "$MODULE" "$@" || continue

  echo ""
  echo "=> Building $IMAGE:$IMAGE_TAG  (module: $MODULE)"
  if [ "$MODULE" = "react-frontend" ]; then
    docker build -t "$IMAGE:$IMAGE_TAG" "$SCRIPT_DIR/react-frontend"
  elif [ "${PREBUILT:-0}" = "1" ]; then
    JARS=$(ls "$SCRIPT_DIR/$MODULE"/target/*.jar 2>/dev/null | wc -l | tr -d ' ')
    if [ "$JARS" != "1" ]; then
      echo "ERROR: expected exactly 1 jar in $MODULE/target, found $JARS. Run ./mvnw package first." >&2
      exit 1
    fi
    docker build -t "$IMAGE:$IMAGE_TAG" "$SCRIPT_DIR/$MODULE"
  else
    docker build --build-arg MODULE_NAME="$MODULE" -t "$IMAGE:$IMAGE_TAG" "$SCRIPT_DIR"
  fi
  docker tag "$IMAGE:$IMAGE_TAG" "$IMAGE:latest"

  echo "=> Pushing $IMAGE:$IMAGE_TAG"
  docker push -q "$IMAGE:$IMAGE_TAG"
  docker push -q "$IMAGE:latest"
  BUILT+=("$IMAGE:$IMAGE_TAG")
  if [ -n "${IMAGES_FILE:-}" ]; then
    docker inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$IMAGE:$IMAGE_TAG" \
      | grep -m1 "^$IMAGE@sha256:" >> "$IMAGES_FILE"
  fi
done

if [ "${#BUILT[@]}" -eq 0 ]; then
  echo "No matching modules. Valid names:"; for E in "${SERVICES[@]}"; do echo "  ${E%%:*}"; done
  exit 1
fi

echo ""
echo "Pushed ${#BUILT[@]} image(s):"
printf '  %s\n' "${BUILT[@]}"
echo ""
echo "Deploy with: cd ansible && ansible-playbook deploy.yml -e env=sit -e tag=$IMAGE_TAG"
