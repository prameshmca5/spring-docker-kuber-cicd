#!/bin/bash
# Delete old images from the local registry, keeping the newest KEEP builds of
# each image (default 2: the current build plus one to roll back to).
#
# Never deleted: the "latest" tag, any image that a Deployment (sit, oat) is
# running, and anything sharing a digest with a kept tag. Each deleted image's
# cosign signature (tag sha256-<digest>) goes too. Then the registry's garbage
# collector frees the layers nothing uses any more, and copies of deleted
# builds are removed from minikube's Docker.
#
#   ./scripts/cleanup-images.sh             # keep the newest 2 builds
#   KEEP=3 ./scripts/cleanup-images.sh
#   DRY_RUN=1 ./scripts/cleanup-images.sh   # only show what would be deleted
#
# Runs as a pipeline stage (Jenkinsfile) under lock('registry'), so it never
# overlaps a push. Don't run it by hand while a build is pushing images.
#
# Never add --delete-untagged to the garbage collector: cosign v3 stores each
# signature as an untagged manifest under a tagged index (sha256-<digest>),
# and registry 2.8 deletes such manifests, which breaks every signature.
set -euo pipefail

KEEP="${KEEP:-2}"
DRY_RUN="${DRY_RUN:-0}"
REG=http://localhost:5001
ACCEPT='application/vnd.oci.image.index.v1+json,application/vnd.oci.image.manifest.v1+json,application/vnd.docker.distribution.manifest.v2+json,application/vnd.docker.distribution.manifest.list.v2+json'

digest_of() {   # <repo> <tag|digest> → content digest
  curl -sfI -H "Accept: $ACCEPT" "$REG/v2/$1/manifests/$2" | tr -d '\r' \
    | awk -F': ' 'tolower($1)=="docker-content-digest" {print $2}'
}
created_of() {  # <repo> <digest> → image creation time (sorts as text)
  local cfg
  cfg=$(curl -sf -H "Accept: $ACCEPT" "$REG/v2/$1/manifests/$2" | jq -r '.config.digest // empty')
  if [ -n "$cfg" ]; then curl -sfL "$REG/v2/$1/blobs/$cfg" | jq -r '.created // "0"'; else echo 0; fi
}
delete_manifest() {  # <repo> <digest> <label>
  if [ "$DRY_RUN" = 1 ]; then echo "   would delete $3"; return; fi
  if curl -sf -X DELETE "$REG/v2/$1/manifests/$2" >/dev/null; then echo "   deleted $3"
  else echo "   already gone: $3"; fi
}

echo "=> Registry cleanup: keep the newest $KEEP builds per image$([ "$DRY_RUN" = 1 ] && echo ' (dry run)')"
size_before=$(kubectl -n registry exec deploy/registry -- du -sh /var/lib/registry | cut -f1)

# Digests the cluster runs (Deployments are pinned to image@sha256:...).
in_use=$(kubectl get deploy -A -o jsonpath='{range .items[*]}{range .spec.template.spec.containers[*]}{.image}{"\n"}{end}{end}' \
  | grep -o 'sha256:[0-9a-f]*' | sort -u || true)

deleted_tags=()   # repo:tag, for the minikube Docker cleanup below
for repo in $(curl -sf "$REG/v2/_catalog?n=1000" | jq -r '.repositories[]'); do
  tags=$(curl -sf "$REG/v2/$repo/tags/list" | jq -r '.tags // [] | .[]')
  builds=$(grep -E '^[0-9a-f]{12}(-dirty)?$' <<<"$tags" || true)
  [ -n "$builds" ] || continue

  # "<created> <tag> <digest>", newest first
  sorted=$(for t in $builds; do d=$(digest_of "$repo" "$t"); echo "$(created_of "$repo" "$d") $t $d"; done | sort -r)
  keep=$( { head -n "$KEEP" <<<"$sorted" | awk '{print $3}'
            grep -qx latest <<<"$tags" && digest_of "$repo" latest
            echo "$in_use"; } | sort -u)

  gone=""
  while read -r _ tag dgst; do
    [ -n "$tag" ] || continue
    if grep -qx "$dgst" <<<"$keep"; then
      echo "   keep $repo:$tag (same image as a kept tag, or running)"; continue
    fi
    delete_manifest "$repo" "$dgst" "$repo:$tag"
    gone+="$dgst"$'\n'; deleted_tags+=("$repo:$tag")
  done < <(tail -n +"$((KEEP + 1))" <<<"$sorted")

  # Signatures whose image no longer exists (just deleted, or deleted earlier).
  remaining=$( { awk '{print $3}' <<<"$sorted"; echo "$keep"; } | sort -u)
  if [ -n "$gone" ]; then remaining=$(grep -vxF -f <(printf '%s' "$gone") <<<"$remaining" || true); fi
  for st in $(grep -E '^sha256-[0-9a-f]{64}' <<<"$tags" || true); do
    hex=${st#sha256-}; hex=${hex%%.*}
    grep -qx "sha256:$hex" <<<"$remaining" && continue
    sd=$(digest_of "$repo" "$st")
    children=$(curl -sf -H "Accept: $ACCEPT" "$REG/v2/$repo/manifests/$sd" | jq -r '.manifests[]?.digest')
    delete_manifest "$repo" "$sd" "$repo signature $st"
    for c in $children; do delete_manifest "$repo" "$c" "$repo signature bundle ${c:0:19}"; done
  done
done

if [ "$DRY_RUN" = 1 ]; then echo "Dry run: nothing deleted."; exit 0; fi

echo "=> Registry garbage collection (frees unused layers)"
kubectl -n registry exec deploy/registry -- registry garbage-collect /etc/docker/registry/config.yml 2>&1 \
  | grep -E 'blobs marked|eligible for deletion' || true
size_after=$(kubectl -n registry exec deploy/registry -- du -sh /var/lib/registry | cut -f1)

# minikube's Docker (where images are built) keeps its own copy of every
# build. Those copies are only a cache: the registry holds the kept builds,
# and a rollback pulls from it. Remove every springbootapps build that no
# container uses (the backup's copy included), then dangling layers.
echo "=> minikube Docker: removing local copies no container uses"
(
  eval "$(minikube docker-env --shell bash)"
  for ref in $(docker images --format '{{.Repository}}:{{.Tag}}' | grep -E '^localhost:5000/springbootapps-.*:[0-9a-f]{12}(-dirty)?$' || true); do
    id=$(docker image inspect -f '{{.Id}}' "$ref")
    [ -n "$(docker ps -aq --filter "ancestor=$id")" ] && continue
    docker rmi "$ref" >/dev/null 2>&1 && echo "   removed $ref" || echo "   could not remove $ref"
  done
  docker image prune -f >/dev/null
  docker system df --format '   {{.Type}}: {{.Size}} ({{.Reclaimable}} reclaimable)' | grep Images
)

echo "Registry size: $size_before → $size_after   (deleted ${#deleted_tags[@]} old builds)"
