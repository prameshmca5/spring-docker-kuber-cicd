# Local end-to-end pipeline plan

A scaled-down copy of the work pipeline (Azure DevOps → SKE) that runs free on this MacBook:
**GitHub Actions on a self-hosted runner → local registry → minikube (`sit`, `oat`), deployed by Helm through Ansible.**

The runner must live on the Mac: GitHub's cloud runners cannot reach a cluster on a laptop.

## Tool mapping

| Work (Azure DevOps)          | Local version                                              |
|------------------------------|------------------------------------------------------------|
| Azure Pipelines + sc-linux   | GitHub Actions + self-hosted runner (macOS, arm64)         |
| Maven build                  | `./mvnw verify`                                            |
| GitLeaks                     | `gitleaks`                                                 |
| SonarQube                    | SonarQube Community in Docker (`:9000`)                    |
| Nexus dependency scan        | `trivy fs` (fast) or OWASP Dependency-Check (thorough)     |
| Checkov                      | `checkov` on `helm-charts/` and Dockerfiles                |
| Aqua image scan              | `trivy image`                                              |
| JFrog (images + Helm)        | minikube `registry` addon (OCI images **and** Helm charts) |
| Vault                        | Vault dev mode in Docker (`:8200`)                         |
| Cosign signing               | `cosign` with a local key pair                             |
| SKE + SIT/OAT stages         | minikube with `sit` and `oat` namespaces                   |
| Deploy                       | Helm chart driven by Ansible (`kubernetes.core.helm`)      |
| Stage approvals              | GitHub Environments with required reviewers                |

## Where things stand (checked 2026-11-30)

- **Installed:** docker, minikube, kubectl, helm, ansible, trivy, gitleaks, cosign, checkov, gh, mvn, java.
  **Not installed:** the `vault` CLI. It's optional, because Vault itself runs in Docker.
- **Cluster:** minikube (docker driver, k8s v1.35.1) is running. The `sit` and `oat` namespaces already exist. metrics-server is enabled and ingress is not.

### Problems in the repo that the phases below fix

1. Charts use `pullPolicy: Never` with `:latest` tags. Cosign can't sign a tag that isn't in a registry, and `latest` breaks rollbacks. Move to `<registry>/<image>:<git-sha>`. *(Fixed for the banking-service, auth and frontend charts.)*
2. `auth-service` is in `pom.xml` and has its own chart (`helm-charts/springbootapp-auth`), but no script built its image or installed the chart. *(Fixed: it's now built and loaded, and `install-backend.sh` installs it as release `springbootapp-auth`, which is the service name the gateway routes to.)*
3. `deploy-all.sh` calls `$HELM`, which is never defined. *(Fixed.)*
4. Environment values exist only for `dev` (all services) and `sit`/`prod` (account-service only). There is no `oat` folder.
5. `Jenkinsfile` has an empty `tools {}` block, which is invalid. Delete it once Actions replaces Jenkins. *(Fixed: the Jenkins setup has been removed.)*
6. `.github/workflows/main.yml` triggers on `main`, but the default branch is `master`. `docker-image.yml` builds a throwaway tag. Replace both. *(Fixed: both removed.)*
7. Built jars are committed (`transaction-service-0.0.1-SNAPSHOT.jar` is 98 MB, plus `micro.jar`). Remove them and add `*.jar` to `.gitignore`, otherwise every gitleaks/trivy run scans them. *(Fixed.)*
8. Scripts hardcode `/opt/homebrew/bin/...`. That's fine on this Mac, but use `command -v` instead.

## Phases

Get each phase working before starting the next. The "Done when" line is the check for each one.

### Phase 1: Toolchain and cluster sizing

- Docker Desktop: **22 GB** RAM (`MemoryMiB` 22528). At 32 GB, which is all of the Mac's memory, the Mac stalled. At 16 GB, `sit` and `oat` don't fit together.
- minikube: **12 GB / 6 CPUs, Docker runtime**. `--container-runtime=docker` is required, because newer minikube versions default to containerd,
  and `build-images.sh` builds inside the node's Docker daemon. The script now refuses to run on any other runtime.
  `minikube start --driver=docker --container-runtime=docker --kubernetes-version=v1.35.1 --cpus=6 --memory=12g --addons=ingress,metrics-server`
  (v1.35.1's Docker-runtime image bundle is already cached on this Mac. v1.37's took minutes per 20 MB to download.)
- After creating the cluster, run `./scripts/registry.sh`. Don't enable the minikube `registry` add-on (see Phase 2).
- Optional: `brew install hashicorp/tap/vault`. The `kubernetes.core` collection and the Python `kubernetes` library are already installed.

**Memory budget:** each environment runs one shared MySQL, one Postgres and one Kafka, instead of 7 dedicated DBs, plus the 10 services at
256–512 Mi each with `-XX:MaxRAMPercentage=75`. That's about 5 GB per environment, so `sit` and `oat` run together in the 12 GB cluster.

**Done when:** `kubectl get pods -n kube-system` shows `registry-*` and `ingress-nginx-*` running.

### Phase 2: Local registry

The registry is a **`registry:2` Deployment inside minikube** (`k8s/registry.yaml`, set up by `scripts/registry.sh`). It stores images on a PVC, so they survive restarts, and it binds the node's hostPort 5000, so the cluster pulls from `localhost:5000` with no insecure-registry setup. Port 5000 on macOS is taken by the AirPlay Receiver, which is why the Mac uses 5001.
*(I first used the minikube `registry` add-on. It keeps images in the container filesystem, so every pushed image was lost when Docker Desktop restarted. `scripts/registry.sh` disables it.)*

- Inside the cluster, images are `localhost:5000/<image>:<sha>`.
- From the Mac (cosign, helm push, curl), use `localhost:5001`. The `registry-forward` socat container on the `minikube` Docker network forwards it to the node's port 5000. It restarts with Docker. `kubectl port-forward` hung, and minikube's own published port changes on every restart.
- Fix the problems listed above: images get the registry prefix and SHA tags, `pullPolicy: IfNotPresent`, and auth-service gets added.

**Done when:** one service is built, pushed, and pulled by a pod in `sit` from `localhost:5000`.

> **Status (2026-11-30): done.** Ingress is enabled and the persistent registry is running (images survive a registry restart). `./build-images.sh discovery-server` pushed
> `localhost:5000/springbootapps-discovery-server:4a0497f15585`, and a pod in `sit` pulled it from the registry and is running.
> To get this working in `sit`, the `global-infrastructure-config` ConfigMap was copied into `sit` by hand
> (`sed 's/namespace: backend/namespace: sit/' helm-charts/global-config.yaml | kubectl apply -f -`).
> Its URLs still point at the `backend`/`db` namespaces. Per-environment config belongs to Phase 6.
> `load-images.sh` is no longer needed now that images are pushed to the registry. *(It has been removed.)*

### Phase 3: Supporting services (Docker, outside the cluster)

- **SonarQube:** `docker run -d --name sonarqube -p 9000:9000 sonarqube:community`. Create a token and store it as the repo secret `SONAR_TOKEN`.
- **Vault (dev):** `docker run -d --name vault -p 8200:8200 -e VAULT_DEV_ROOT_TOKEN_ID=root hashicorp/vault`.
  Put the DB passwords at `secret/banking/sit/*` and `secret/banking/oat/*`. The pipeline reads them with `hashicorp/vault-action` and Ansible writes them as k8s Secrets. No passwords go in values files.
- **Cosign keys:** `cosign generate-key-pair`. Store `cosign.key` + password in Vault (or as repo secrets). Commit `cosign.pub`.

**Done when:** SonarQube opens at `localhost:9000` and `vault kv get secret/banking/sit/db` returns a value.

> **Status (2026-11-30): done.** `./scripts/support-services.sh` starts SonarQube (`:9000`) and Vault dev (`:8200`, token `root`) on Docker Desktop.
> It sets the Sonar admin password and creates a CI token, generates the cosign key pair, and seeds Vault with
> `secret/banking/{sit,oat}/{db,auth}`, `secret/ci/cosign` and `secret/ci/sonar`. Secrets live in `~/.config/banking-e2e/` (0700).
> Re-run the script after every Docker restart, because Vault dev mode keeps everything in memory.
> Sonar login: user `admin`, password from `pbcopy < ~/.config/banking-e2e/sonar-admin-password`.
> Docker Desktop memory is capped at 16 GB. At 32 GB (all of the Mac's memory), the Mac stalled.
> Cosign was tested on `discovery-server:ac412dc6ac28`: signed with `--tlog-upload=false` (nothing goes to the public Rekor log)
> and verified with `cosign verify --key cosign.pub --insecure-ignore-tlog=true --allow-insecure-registry localhost:5001/...@sha256:...`.

### Phase 4: Self-hosted runner

- Repo → Settings → Actions → Runners → New self-hosted runner (macOS, ARM64). Install it as a service: `./svc.sh install && ./svc.sh start`.
- Labels: `self-hosted, macOS, minikube`.
- **Security:** the repo is public. A self-hosted runner on a public repo can run code from fork PRs on your Mac. Set "Require approval for all outside collaborators" and run the deploy workflow only on `push` / `workflow_dispatch`, never on `pull_request` from forks.

**Done when:** a hello-world workflow on `runs-on: [self-hosted, minikube]` prints `kubectl get ns`.

> **Status (2026-11-30): done.** Runner `mac-minikube` (v2.338.2, labels `self-hosted, macOS, ARM64, minikube`) is installed in
> `~/actions-runner/spring-docker-kuber-cicd` and runs as a launchd service (`./svc.sh status|stop|start`).
> The fork requires approval for workflow runs from all outside contributors, and the default workflow token is read-only.
> `.github/workflows/runner-check.yml` checks the tools, cluster, registry, Vault and SonarQube from a job.
> Removed: `Jenkinsfile`, `Dockerfile.jenkins`, `docker-compose-jenkins.yml`, `jenkins-setup.md`, `load-images.sh`, and the old workflows.
> `.gitlab-ci.yml` is still in the repo, and nothing uses it.

### Phase 5: CI workflow (`.github/workflows/ci.yml`)

Runs on push to `local-e2e-pipeline` / `master`. Steps, in fail-fast order:

1. `gitleaks detect` (secrets)
2. `./mvnw -B verify` (build + tests)
3. `mvn sonar:sonar` → wait for the quality gate
4. `trivy fs --severity HIGH,CRITICAL .` (dependency scan)
5. `checkov -d helm-charts --framework helm,dockerfile`
6. `docker build` per service (matrix), tagged `${{ github.sha }}`
7. `trivy image --exit-code 1 --severity CRITICAL`
8. push to the registry, then `cosign sign --key ...` each image
9. `helm package` + `helm push oci://localhost:5001/charts`

Start with steps 2, 6 and 8 only, then add the scanners one at a time. Set each new scanner to soft-fail (`continue-on-error`) at first, and make it a hard gate once it's clean.

**Done when:** a push produces signed, SHA-tagged images in the registry and a green run.

> **Status (2026-11-30): build → push → sign in place** (`.github/workflows/ci.yml`). The scanners are not added yet.
> - Maven builds every jar once on the runner (Java 17 via `java_home -v 17`, because the Mac's default is 25). Then `PREBUILT=1 ./build-images.sh`
>   packages each jar with the module's own Dockerfile. That takes seconds per image, compared with 10+ minutes when Maven runs inside Docker.
> - `build-images.sh` writes `image@digest` lines (`IMAGES_FILE`). `scripts/sign-images.sh` signs and then verifies each one, and the list is uploaded
>   as the `images-<sha>` artifact for CD.
> - Signing key: read from Vault when the repo secret `VAULT_TOKEN` is set, otherwise from `~/.config/banking-e2e` on the runner.
> - employee-service's `contextLoads` test needed a live Postgres. It now uses H2 (test scope, `src/test/resources/application.yml`).
> - Added `react-frontend/.dockerignore`, so the Mac's `node_modules` no longer gets copied into the image.

### Phase 6: Ansible deploy

- `ansible/deploy.yml`, called with `-e env=sit|oat -e tag=<sha>`:
  1. `cosign verify` every image (stop if any image isn't signed)
  2. read secrets from Vault, then create/update k8s Secrets
  3. `kubernetes.core.helm` for the DB layer, then backend, then frontend, using `helm-charts/environments/<env>/*.yaml`
  4. wait for rollouts, then smoke-test through the gateway (`/actuator/health`, plus one call per service)
- Create `helm-charts/environments/oat/` and fill in `sit/` for every service.

**Done when:** `ansible-playbook ansible/deploy.yml -e env=sit -e tag=<sha>` deploys from the terminal with no pipeline.

### Phase 7: CD stages and approvals (`.github/workflows/cd.yml`)

- Create GitHub Environments `sit` (no reviewers) and `oat` (required reviewer: you). These are free on public repos.
- `deploy-sit` → runs the Ansible playbook → smoke tests.
- `deploy-oat` → `needs: deploy-sit` and `environment: oat` (waits for approval) → same playbook.
- Trigger: `workflow_run` after CI succeeds, or `workflow_dispatch` with a tag input for redeploys and rollbacks.

**Done when:** a commit flows CI → SIT automatically, stops for approval, and then reaches OAT.

### Phase 8 (optional): Extras

- An unsigned-image admission check: Kyverno or policy-controller with `cosign.pub`.
- Monitoring/ELK. The `cicd-docker-k8s-helm-argocd` branch already has this work, so cherry-pick it instead of rewriting.
- ArgoCD (also on that branch) as an alternative to the Ansible deploy step.

## Suggested order of work

| # | Task | Phase |
|---|------|-------|
| 1 | Remove committed jars, fix `.gitignore` | cleanup |
| 2 | Fix `deploy-all.sh` `$HELM`, add auth-service to scripts and charts | 2 |
| 3 | Enable registry and ingress addons, switch charts to registry + SHA tags | 1–2 |
| 4 | Start SonarQube and Vault, generate cosign keys | 3 |
| 5 | Register the self-hosted runner, delete the old workflows and Jenkinsfile | 4 |
| 6 | `ci.yml`: build → push → sign | 5 |
| 7 | Ansible playbook plus sit/oat values | 6 |
| 8 | `cd.yml` with environments and approval | 7 |
| 9 | Add the scanners to CI one by one | 5 |
