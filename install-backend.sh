#!/bin/bash
set -e

NAMESPACE="backend"
HELM="/opt/homebrew/bin/helm"

echo "========================================="
echo "   Installing Backend Services"
echo "========================================="

# Create namespace if it doesn't exist
/opt/homebrew/bin/kubectl create namespace $NAMESPACE || true

echo "=> Deploying Individual Microservices..."
./deploy-all.sh

# Release name must stay "springbootapp-auth": the api-gateway routes
# /api/v1/auth/** to service springbootapp-auth-springbootapp-chart:8089.
echo "=> Deploying Auth Service..."
$HELM upgrade --install springbootapp-auth ./helm-charts/springbootapp-auth --namespace $NAMESPACE \
  --set "image.tag=${IMAGE_TAG:-latest}"

echo "=> Deploying Backend Umbrella Chart..."
$HELM upgrade --install springbootapp-backend ./helm-charts/springbootapp-backend --namespace $NAMESPACE

echo "Backend installation completed successfully!"
