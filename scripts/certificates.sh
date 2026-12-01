#!/bin/bash
# HTTPS for the websites: cert-manager in the cluster, issuing certificates
# from the local root CA (made by scripts/support-services.sh).
#
#   ./scripts/certificates.sh          # install/repair cert-manager + ClusterIssuer banking-ca
#   ./scripts/certificates.sh trust    # trust the CA on this Mac (login keychain; asks for
#                                      # your password once) so browsers show a padlock
#
# Certificates themselves are made per environment by ansible/deploy.yml
# (Certificate "banking-tls" for <env>.banking.localhost, Secret banking-tls),
# used by the frontend's ingress, and renewed by cert-manager before expiry.
# Validity is checked by every smoke test and daily by scripts/cert-check.sh
# (Jenkins job banking-cert-check).
#
# Safe to re-run.
set -euo pipefail

SECRETS="$HOME/.config/banking-e2e"
CA_CRT="$SECRETS/ca.crt"
CA_KEY="$SECRETS/ca.key"
CHART_VERSION=v1.21.2
ISSUER=banking-ca

[ -s "$CA_CRT" ] && [ -s "$CA_KEY" ] \
  || { echo "No local CA in $SECRETS: run ./scripts/support-services.sh first" >&2; exit 1; }

if [ "${1:-}" = trust ]; then
  KEYCHAIN="$HOME/Library/Keychains/login.keychain-db"
  fp=$(openssl x509 -in "$CA_CRT" -noout -fingerprint -sha1 | cut -d= -f2 | tr -d :)
  if security find-certificate -a -Z "$KEYCHAIN" 2>/dev/null | grep -q "$fp" \
     && security verify-cert -c "$CA_CRT" >/dev/null 2>&1; then
    echo "CA already trusted on this Mac"
  else
    echo "=> Trusting the local CA (macOS asks for your password)"
    security add-trusted-cert -r trustRoot -k "$KEYCHAIN" "$CA_CRT"
    echo "   done. Restart the browser if it was open."
  fi
  exit 0
fi

echo "=> cert-manager $CHART_VERSION"
helm repo add jetstack https://charts.jetstack.io --force-update >/dev/null
helm upgrade --install cert-manager jetstack/cert-manager --version "$CHART_VERSION" \
  --namespace cert-manager --create-namespace --set crds.enabled=true --wait --timeout 5m >/dev/null
kubectl -n cert-manager rollout status deploy/cert-manager-webhook --timeout=180s >/dev/null
echo "   running"

echo "=> ClusterIssuer $ISSUER (local CA)"
kubectl -n cert-manager create secret tls "$ISSUER" --cert="$CA_CRT" --key="$CA_KEY" \
  --dry-run=client -o yaml | kubectl apply -f - >/dev/null
# The webhook can need a few seconds after rollout before it accepts objects.
for _ in $(seq 1 30); do
  kubectl apply -f - >/dev/null 2>&1 <<EOF && break
apiVersion: cert-manager.io/v1
kind: ClusterIssuer
metadata:
  name: $ISSUER
spec:
  ca:
    secretName: $ISSUER
EOF
  sleep 2
done
kubectl wait clusterissuer "$ISSUER" --for=condition=Ready --timeout=60s >/dev/null
echo "   ready ($(openssl x509 -in "$CA_CRT" -noout -subject))"

echo "Done. Deploys now create https://<env>.banking.localhost certificates."
echo "Trust the CA in browsers: ./scripts/certificates.sh trust"
