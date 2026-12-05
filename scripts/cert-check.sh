#!/bin/bash
# Certificate validity check for the websites, per environment:
#   1. cert-manager: Certificate banking-tls is Ready (issued, not failing renewal)
#   2. live HTTPS:   what https://<env>.banking.localhost actually serves verifies
#                    against the local CA (chain, host name, dates)
#   3. expiry:       at least MIN_DAYS left (default 14)
#
#   ./scripts/cert-check.sh            # sit and oat (an environment that isn't deployed is skipped)
#   MIN_DAYS=30 ./scripts/cert-check.sh sit
#
# Exits 1 if any deployed environment fails a check. Run daily by the Jenkins
# job banking-cert-check (Jenkinsfile.certs) and usable by hand.
set -uo pipefail

MIN_DAYS="${MIN_DAYS:-14}"
CA="${CA:-$HOME/.config/banking-e2e/ca.crt}"
SECRET=banking-tls
ENVS=("$@"); [ ${#ENVS[@]} -gt 0 ] || ENVS=(sit oat)
[ -s "$CA" ] || { echo "No CA certificate at $CA" >&2; exit 2; }

failed=0
printf '%-5s %-24s %-6s %-26s %-6s %s\n' ENV HOST READY EXPIRES DAYS RESULT
for env in "${ENVS[@]}"; do
  host="$env.banking.localhost"
  cert=$(kubectl get certificate "$SECRET" -n "$env" -o json 2>/dev/null) \
    || { printf '%-5s %-24s %s\n' "$env" "$host" "(no certificate: not deployed)"; continue; }

  ready=$(jq -r '[.status.conditions[]? | select(.type=="Ready") | .status][0] // "False"' <<<"$cert")
  problems=()
  [ "$ready" = True ] || problems+=("cert-manager: $(jq -r '[.status.conditions[]? | select(.type=="Ready") | .message][0] // "not ready"' <<<"$cert")")

  # What the ingress really serves (via ingress-forward on 127.0.0.1:443),
  # verified the way a browser does.
  pem=$(openssl s_client -connect 127.0.0.1:443 -servername "$host" -CAfile "$CA" \
          -verify_hostname "$host" -verify_return_error </dev/null 2>/tmp/cert-check.$$ \
        | openssl x509 2>/dev/null)
  if [ -z "$pem" ]; then
    problems+=("HTTPS: $(grep -m1 -iE 'verify error|error|refused' /tmp/cert-check.$$ || echo 'no certificate served')")
    expires="-"; days="-"
  else
    end=$(openssl x509 -noout -enddate <<<"$pem" | cut -d= -f2)
    expires=$(date -u -j -f '%b %e %T %Y %Z' "$end" '+%Y-%m-%d %H:%M UTC' 2>/dev/null || echo "$end")
    days=$(( ( $(date -u -j -f '%b %e %T %Y %Z' "$end" +%s) - $(date -u +%s) ) / 86400 ))
    [ "$days" -ge "$MIN_DAYS" ] || problems+=("expires in $days days (minimum $MIN_DAYS)")
    # The served certificate must be the one cert-manager manages (not the
    # ingress's fallback "Kubernetes Ingress Controller Fake Certificate").
    want=$(kubectl get secret "$SECRET" -n "$env" -o jsonpath='{.data.tls\.crt}' | base64 -d \
           | openssl x509 -noout -fingerprint -sha256 2>/dev/null)
    [ "$want" = "$(openssl x509 -noout -fingerprint -sha256 <<<"$pem")" ] || problems+=("ingress serves a different certificate than $SECRET")
  fi
  rm -f /tmp/cert-check.$$

  if [ ${#problems[@]} -eq 0 ]; then result=OK; else result="FAIL: $(IFS='; '; echo "${problems[*]}")"; failed=1; fi
  printf '%-5s %-24s %-6s %-26s %-6s %s\n' "$env" "$host" "$ready" "$expires" "$days" "$result"
done
renew=$(kubectl get certificate -A -o json 2>/dev/null | jq -r '.items[] | select(.metadata.name=="banking-tls") | "  \(.metadata.namespace): renewal scheduled \(.status.renewalTime // "-")"')
[ -n "$renew" ] && echo "$renew"
exit $failed
