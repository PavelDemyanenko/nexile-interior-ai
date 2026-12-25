#!/usr/bin/env bash
# Builds the application image and pushes it to the environment's Container Registry.
# The image tag is the git commit it was built from (12 chars). A dirty working tree is refused
# (ALLOW_DIRTY=1 builds anyway and tags <hash>-dirty).
#
#   ENV=test ./build.sh            -> prints the tag; also stored in .state/<env>.json (image_tag)
. "$(dirname "$0")/lib.sh"
require_yc
need docker mvn git

cd "$REPO_ROOT"
HASH="$(git rev-parse --short=12 HEAD)"; FULL="$(git rev-parse HEAD)"
TAG="$HASH"
if [ -n "$(git status --porcelain --untracked-files=no -- ':/' ':(exclude,top).idea')" ]; then
  [ "${ALLOW_DIRTY:-0}" = "1" ] || die "the working tree has uncommitted changes - commit first (or ALLOW_DIRTY=1 for a throwaway <hash>-dirty image)"
  TAG="$HASH-dirty"; warn "building from a dirty tree: tag $TAG"
fi
REGISTRY_ID="$(state_get registry_id)"; [ -n "$REGISTRY_ID" ] || die "no registry in state - run provision.sh first"
IMAGE="cr.yandex/$REGISTRY_ID/designgen:$TAG"

log "mvn package (all modules, tests are run separately by run-all-tests.sh / CI)"
env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY mvn -q -am -pl designgen-api package -DskipTests "-Dgit.commit=$FULL"

log "docker build $IMAGE"
docker build -t "$IMAGE" \
  --label "org.opencontainers.image.revision=$FULL" \
  --label "org.opencontainers.image.created=$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
  --label "org.opencontainers.image.title=designgen" .

log "docker push $IMAGE"
yc container registry configure-docker >/dev/null 2>&1 || true
docker push "$IMAGE" >/dev/null

# Caddy comes from our own registry too (Docker Hub is not a dependency of the VM)
CADDY="cr.yandex/$REGISTRY_ID/caddy:2.8"
if ! docker manifest inspect "$CADDY" >/dev/null 2>&1; then
  log "Mirroring caddy:2.8 to $CADDY"
  docker pull caddy:2.8 >/dev/null && docker tag caddy:2.8 "$CADDY" && docker push "$CADDY" >/dev/null
fi

state_set image_tag "$TAG"; state_set image "$IMAGE"; state_set image_commit "$FULL"
log "Pushed $IMAGE"
echo "$TAG"
