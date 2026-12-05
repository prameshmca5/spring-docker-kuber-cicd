// CI/CD for the local end-to-end pipeline, run by the local Jenkins
// (http://localhost:9090, set up by scripts/jenkins.sh). Three jobs share this
// file; the job name picks the group, and each job only reacts to its folders:
//
//   banking-backend   discovery-server, api-gateway, account-, customer-,
//                     transaction-, notification-, payment-, common-,
//                     employee-service, auth-service (each one on its own)
//   banking-frontend  react-frontend
//   banking-infra     env-infra (MySQL, Postgres, Kafka, shared config)
//
// A run builds, signs and deploys only the components that changed since the
// job's last successful build (stage 2). Untouched components keep running
// the image they have. One stage per step:
//
//   1 Checkout → 2 Detect changes → 3 Maven build + tests (backend) / Frontend tests → 4 SonarQube
//   quality gate → 5 Build + push images → 6 Sign images → 7 Deploy SIT
//   → 8 Smoke test SIT → 9 Central log check (ELK) → 10 Clean up old images
//
// This is the SIT level. OAT is a separate job, banking-oat (Jenkinsfile.oat),
// started by hand: it promotes exactly the images SIT runs, without rebuilding.
//
// Stages with nothing to do are skipped (grey), e.g. Maven for the frontend,
// or everything when a push only touched files outside the job's components.
// "Build with Parameters" → COMPONENTS: "all", or e.g. "api-gateway,payment-service".
//
// Images: localhost:5000/<image>:<12-char git SHA>, each digest cosign-signed.
// Deploys: ansible/deploy.yml -e components=..., which verifies signatures
// first, pins Deployments to the verified digests, adds any component the
// environment doesn't have yet (OAT gets the version SIT runs), and records
// what runs where in the ConfigMap release-record. The smoke test always
// checks the whole environment.
// Stage 9 keeps the newest 2 distinct images of each service (current + one
// backup) and anything sit/oat runs (scripts/cleanup-images.sh).
//
// Concurrency: the deploy-sit / deploy-oat / registry locks are shared by all
// three jobs, so only one deploy per environment runs at a time. Within a job,
// milestones make the newest build win; a deploy that started is never stopped.
//
// Roll back SIT: run the playbook with an older tag (while its images are kept).

List backendComponents() {
  return ['discovery-server', 'api-gateway', 'account-service', 'customer-service',
          'transaction-service', 'notification-service', 'payment-service',
          'common-service', 'employee-service', 'auth-service']
}

List groupComponents(String group) {
  if (group == 'backend') return backendComponents()
  if (group == 'frontend') return ['react-frontend']
  if (group == 'infra') return ['infra']
  error "Unknown job ${env.JOB_NAME}: use banking-backend, banking-frontend or banking-infra"
}

// Which of this group's components a set of changed files touches.
List changedComponents(String group, List files) {
  def backend = backendComponents()
  def hit = []
  for (f in files) {
    if (group == 'backend') {
      def top = f.contains('/') ? f.substring(0, f.indexOf('/')) : f
      if (backend.contains(top)) { hit.add(top) }
      else if (f == 'pom.xml' || f == 'mvnw' || f.startsWith('.mvn/') || f.startsWith('banking-platform/')) { hit.addAll(backend) }   // shared library: every service
      else if (f.startsWith('helm-charts/banking-service/')) { hit.addAll(backend); hit.remove('auth-service') }
      else if (f.startsWith('helm-charts/springbootapp-auth/')) { hit.add('auth-service') }
    } else if (group == 'frontend') {
      if (f.startsWith('react-frontend/') || f.startsWith('helm-charts/springbootapp-frontend/')) { hit.add('react-frontend') }
    } else if (group == 'infra') {
      if (f.startsWith('helm-charts/env-infra/')) { hit.add('infra') }
    }
  }
  def ordered = []
  for (c in groupComponents(group)) { if (hit.contains(c)) { ordered.add(c) } }
  return ordered
}

// "Restart from Stage" skips stages 1-2, so the plan isn't in env. Restore it
// from the stash stage 2 saved (options: preserveStashes).
def loadPlan() {
  if (env.DEPLOY_COMPONENTS) { return }
  node {
    unstash 'plan'
    for (line in readFile('deploy-plan.txt').trim().tokenize('\n')) {
      int i = line.indexOf('=')
      env."${line.substring(0, i)}" = line.substring(i + 1)
    }
  }
  echo "Restarted build: ${env.DEPLOY_COMPONENTS} @ ${env.IMAGE_TAG}"
}

boolean has(String name) {
  loadPlan()
  return env."${name}" != 'none'
}

def deploy(String envName, String tagArgs) {
  loadPlan()
  // Safety net for a fresh workspace: check out the build's own commit
  // (scm is pinned to it).
  if (!fileExists('ansible/deploy.yml')) { checkout scm }
  dir('ansible') {
    sh "ansible-playbook deploy.yml -e env=${envName} -e tag=${env.IMAGE_TAG} -e components=${env.DEPLOY_COMPONENTS} ${tagArgs}"
  }
}

pipeline {
  // The stages run inside "Build and SIT" (one workspace, one executor).
  agent none

  options {
    timestamps()
    skipDefaultCheckout()
    buildDiscarder(logRotator(numToKeepStr: '30'))
    preserveStashes(buildCount: 10)
  }

  parameters {
    string(name: 'COMPONENTS', defaultValue: '', trim: true,
           description: 'Blank: what changed since the last successful build. "all": every component of this job. Or a comma list, e.g. api-gateway,payment-service.')
  }

  triggers {
    pollSCM('H/2 * * * *')
  }

  environment {
    // Jenkins runs as a launchd agent; make the Homebrew and Docker tools visible.
    // Full PATH, written out: "...:${env.PATH}" is empty before a node is
    // assigned (agent none), which dropped /bin ("sh: command not found"), and
    // PATH+EXTRA isn't allowed in a declarative environment block.
    PATH = "/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
    // warn: a failed quality gate only marks stage 4 unstable. block: fails the build.
    SONAR_GATE = 'warn'
    // Without a VAULT_TOKEN the playbook and sign-images.sh use the Vault dev
    // token / ~/.config/banking-e2e on this Mac.
  }

  stages {
   stage('Build and SIT') {
    agent any
    stages {
    stage('1 Checkout') {
      steps {
        script {
          def scmVars = checkout scm
          env.IMAGE_TAG = sh(returnStdout: true, script: 'git rev-parse --short=12 HEAD').trim()
          env.BASE_COMMIT = scmVars.GIT_PREVIOUS_SUCCESSFUL_COMMIT ?: ''
        }
      }
    }

    stage('2 Detect changes') {
      steps {
        script {
          def group = env.JOB_NAME.replaceFirst(/^banking-/, '')
          def all = groupComponents(group)
          def comps
          def why
          def requested = (params.COMPONENTS ?: '').trim()
          if (requested == 'all') {
            comps = all; why = 'requested: all'
          } else if (requested) {
            comps = requested.tokenize(',').collect { it.trim() }.findAll { it }
            def wrong = comps.findAll { !all.contains(it) }
            if (wrong) { error "Not part of ${env.JOB_NAME}: ${wrong.join(', ')}. Valid: ${all.join(', ')}" }
            why = 'requested'
          } else if (!env.BASE_COMMIT) {
            comps = all; why = 'first build of this job'
          } else {
            def diff = sh(returnStatus: true, script: "git diff --name-only ${env.BASE_COMMIT} HEAD > changed-files.txt")
            if (diff != 0) {
              comps = all; why = "no diff against ${env.BASE_COMMIT.substring(0, 12)}"
            } else {
              def files = readFile('changed-files.txt').trim()
              comps = changedComponents(group, files ? files.tokenize('\n') : [])
              why = "changed since ${env.BASE_COMMIT.substring(0, 12)}"
            }
          }
          def images = comps.findAll { it != 'infra' }
          def modules = images.findAll { it != 'react-frontend' }
          env.DEPLOY_COMPONENTS = comps ? comps.join(',') : 'none'
          env.IMAGE_COMPONENTS = images ? images.join(',') : 'none'
          env.MAVEN_MODULES = modules ? modules.join(',') : 'none'
          writeFile file: 'deploy-plan.txt', text: """IMAGE_TAG=${env.IMAGE_TAG}
DEPLOY_COMPONENTS=${env.DEPLOY_COMPONENTS}
IMAGE_COMPONENTS=${env.IMAGE_COMPONENTS}
MAVEN_MODULES=${env.MAVEN_MODULES}
"""
          stash name: 'plan', includes: 'deploy-plan.txt'
          echo "Components (${why}): ${env.DEPLOY_COMPONENTS}"
          currentBuild.displayName = "#${env.BUILD_NUMBER} ${env.IMAGE_TAG}"
          currentBuild.description = comps ? "${comps.join(', ')} → SIT (http://sit.banking.localhost)" : "No ${group} changes: nothing deployed"
        }
      }
    }

    stage('3 Maven build + tests') {
      when { expression { has('MAVEN_MODULES') } }
      steps {
        sh 'JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./mvnw -B -ntp -pl "$MAVEN_MODULES" -am install'   // install: Sonar analyses a module on its own and needs banking-platform in ~/.m2
      }
      post {
        always {
          junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
        }
      }
    }

    // Vitest unit tests with coverage (react-frontend/coverage/lcov.info, read
    // by the SonarQube stage). A failing test fails the build, like Maven's.
    stage('3 Frontend tests') {
      when { expression { has('IMAGE_COMPONENTS') && env.IMAGE_COMPONENTS.split(',').contains('react-frontend') } }
      steps {
        dir('react-frontend') {
          sh 'npm ci --no-audit --no-fund && npm run test:coverage'
        }
      }
      post {
        always {
          junit allowEmptyResults: true, testResults: 'react-frontend/test-results/junit.xml'
        }
      }
    }

    // Quality gate on the changed components (one Sonar project each,
    // banking-<component>; scripts/sonar-scan.sh). SONAR_GATE=warn: a failed
    // gate marks this stage unstable (yellow) and SIT still deploys.
    // Set SONAR_GATE=block (environment below) to stop the build instead.
    stage('4 SonarQube quality gate') {
      when { expression { has('IMAGE_COMPONENTS') } }
      steps {
        script {
          def scan = { sh './scripts/sonar-scan.sh $(echo "$IMAGE_COMPONENTS" | tr "," " ")' }
          if (env.SONAR_GATE == 'block') {
            scan()
          } else {
            catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE', message: 'SonarQube quality gate failed (warning only)') { scan() }
          }
        }
      }
    }

    stage('5 Build + push images') {
      when { expression { has('IMAGE_COMPONENTS') } }
      steps {
        // Docker's "credsStore": "desktop" needs the macOS keychain, which a
        // launchd job can't always open. Use a copy of the Docker config
        // without credential helpers; the one empty auth entry stops the CLI
        // from auto-detecting the keychain again.
        // lock('registry'): pushes never overlap stage 9's garbage collection.
        lock('registry') {
          sh '''
            T="${WORKSPACE_TMP:-$WORKSPACE@tmp}"
            D="$T/docker-config"
            mkdir -p "$D"
            jq 'del(.credsStore, .credHelpers) | .auths = {"localhost:5000": {}}' \
              ~/.docker/config.json > "$D/config.json"
            for sub in contexts cli-plugins; do
              [ -e ~/.docker/$sub ] && ln -sfn ~/.docker/$sub "$D/$sub"
            done
            DOCKER_CONFIG="$D" PREBUILT=1 IMAGES_FILE="$T/images.txt" ./build-images.sh $(echo "$IMAGE_COMPONENTS" | tr ',' ' ')
            cp "$T/images.txt" images.txt
            cat images.txt
          '''
        }
        archiveArtifacts artifacts: 'images.txt', fingerprint: true
      }
    }

    stage('6 Sign images') {
      when { expression { has('IMAGE_COMPONENTS') } }
      steps {
        lock('registry') {
          sh './scripts/sign-images.sh images.txt'
        }
      }
    }

    stage('7 Deploy SIT') {
      when { expression { has('DEPLOY_COMPONENTS') } }
      steps {
        lock(resource: 'deploy-sit', inversePrecedence: true) {
          milestone(1)
          deploy('sit', '--skip-tags smoke')
        }
      }
    }

    stage('8 Smoke test SIT') {
      when { expression { has('DEPLOY_COMPONENTS') } }
      steps {
        lock(resource: 'deploy-sit', inversePrecedence: true) {
          milestone(2)
          deploy('sit', '--tags smoke')
        }
      }
    }

    // Central logging end to end (ELK): a real transfer's trace_id must reach
    // Elasticsearch from every service on its path, and every Deployment must
    // be shipping logs (scripts/log-check.sh). Warning only: a logging problem
    // marks the stage unstable, it doesn't undo the deploy. Skipped when ELK
    // isn't installed (scripts/elk.sh).
    stage('9 Central log check') {
      when { expression { has('DEPLOY_COMPONENTS') } }
      steps {
        catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE', message: 'Central log check failed (warning only)') {
          sh '''
            if kubectl get elasticsearch logs -n logging >/dev/null 2>&1; then
              ./scripts/log-check.sh sit
            else
              echo "ELK not installed (./scripts/elk.sh): skipped"
            fi
          '''
        }
      }
    }

    stage('10 Clean up old images') {
      when { expression { has('IMAGE_COMPONENTS') } }
      steps {
        // A cleanup problem marks the stage unstable (yellow) but doesn't fail the build.
        catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
          lock('registry') {
            sh 'KEEP=2 ./scripts/cleanup-images.sh'
          }
        }
      }
    }

    }
   }

  }
}
