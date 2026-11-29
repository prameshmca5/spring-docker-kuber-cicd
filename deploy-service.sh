#!/bin/bash
set -e

SERVICE=$1
NAMESPACE=${2:-"backend"}
CHART_DIR="./helm-charts/banking-service"
HELM=$(which helm || echo "helm")

if [ -z "$SERVICE" ]; then
  echo "Usage: ./deploy-service.sh <service-name> [namespace]"
  exit 1
fi

VALUES_FILE="$CHART_DIR/values-$SERVICE.yaml"
ENV_VALUES="./helm-charts/environments/dev/$SERVICE.yaml"

if [ ! -f "$VALUES_FILE" ]; then
  echo "Error: Service values file not found at $VALUES_FILE"
  exit 1
fi

ARGS=(-f "$VALUES_FILE")
[ -f "$ENV_VALUES" ] && ARGS+=(-f "$ENV_VALUES")
# IMAGE_TAG comes from build-images.sh (git SHA). Unset → chart default "latest".
[ -n "${IMAGE_TAG:-}" ] && ARGS+=(--set "image.tag=$IMAGE_TAG")

echo "=> Deploying $SERVICE to namespace: $NAMESPACE (tag: ${IMAGE_TAG:-latest})"

$HELM upgrade --install "$SERVICE" "$CHART_DIR" "${ARGS[@]}" --namespace "$NAMESPACE"

echo "$SERVICE deployed successfully!"
