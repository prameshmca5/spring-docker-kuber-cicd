#!/bin/bash
# Sign (and immediately verify) every image in a list file written by
# build-images.sh (IMAGES_FILE), one "localhost:5000/<image>@sha256:..." per line.
#
#   ./scripts/sign-images.sh images.txt
#
# Key source: Vault secret/ci/cosign when VAULT_TOKEN is set (CI),
# otherwise ~/.config/banking-e2e/cosign.{key,password} (local runs).
# Signatures are stored in the registry only: --tlog-upload=false keeps
# them off the public Sigstore transparency log (Rekor).
set -euo pipefail

LIST="${1:?usage: $0 <images-file>}"
REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CLUSTER_REGISTRY="${REGISTRY:-localhost:5000}"   # name used in the list / by pods
MAC_REGISTRY="${MAC_REGISTRY:-localhost:5001}"   # same registry as seen from the Mac
VAULT_ADDR="${VAULT_ADDR:-http://localhost:8200}"

[ -s "$LIST" ] || { echo "ERROR: $LIST is empty or missing" >&2; exit 1; }

WORK="$(mktemp -d)"; chmod 700 "$WORK"
trap 'rm -rf "$WORK"' EXIT

if [ -n "${VAULT_TOKEN:-}" ]; then
  if ! RESP="$(curl -sf -H "X-Vault-Token: $VAULT_TOKEN" "$VAULT_ADDR/v1/secret/data/ci/cosign")"; then
    echo "ERROR: cannot read secret/ci/cosign from Vault at $VAULT_ADDR." >&2
    echo "       Vault dev mode loses its data on restart: run ./scripts/support-services.sh" >&2
    exit 1
  fi
  ( umask 077; jq -r .data.data.private_key <<<"$RESP" > "$WORK/cosign.key" )
  COSIGN_PASSWORD="$(jq -r .data.data.password <<<"$RESP")"
else
  ( umask 077; cp "$HOME/.config/banking-e2e/cosign.key" "$WORK/cosign.key" )
  COSIGN_PASSWORD="$(cat "$HOME/.config/banking-e2e/cosign.password")"
fi
export COSIGN_PASSWORD

COUNT=0
while read -r REF; do
  [ -z "$REF" ] && continue
  case "$REF" in *@sha256:*) ;; *) echo "ERROR: not a digest reference: $REF" >&2; exit 1 ;; esac
  MAC_REF="$MAC_REGISTRY/${REF#"$CLUSTER_REGISTRY"/}"

  if ! OUT="$(cosign sign --yes --key "$WORK/cosign.key" \
      --tlog-upload=false --use-signing-config=false --allow-insecure-registry \
      "$MAC_REF" 2>&1)"; then
    echo "$OUT" >&2
    echo "ERROR: cosign sign failed for $MAC_REF" >&2
    exit 1
  fi

  cosign verify --key "$REPO_DIR/cosign.pub" \
    --insecure-ignore-tlog=true --allow-insecure-registry "$MAC_REF" >/dev/null 2>&1 \
    || { echo "ERROR: signature verification failed for $MAC_REF" >&2; exit 1; }

  echo "   ✔ signed + verified $REF"
  COUNT=$((COUNT + 1))
done < "$LIST"

echo "Signed $COUNT image(s)."
