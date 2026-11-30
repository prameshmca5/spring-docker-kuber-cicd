// CI/CD for the local end-to-end pipeline, run by the local Jenkins
// (http://localhost:9090, job "banking-cicd", set up by scripts/jenkins.sh).
// One stage per step, so Stage View and Pipeline Graph show the whole flow:
//
//   1 Checkout → 2 Maven build + tests → 3 Build + push images → 4 Sign images
//   → 5 Deploy SIT → 6 Smoke test SIT → 7 Clean up old images
//   → 8 Approve OAT (waits for you) → 9 Deploy OAT → 10 Smoke test OAT
//
// Images: localhost:5000/<image>:<12-char git SHA>, each digest cosign-signed.
// Stage 7 keeps the newest 2 distinct images of each service (current + one backup)
// and anything sit/oat runs; older builds and their signatures are deleted
// (scripts/cleanup-images.sh). It runs only after SIT passed its smoke test.
// Deploys: ansible/deploy.yml verifies every signature before touching the
// cluster and pins Deployments to the verified digests. The smoke test runs
// in the namespace and also loads the website through the ingress.
//
// Concurrency: each environment is locked while it is deployed or tested,
// and milestones make the newest build win. An older build still waiting
// for its turn, or for OAT approval, is aborted once a newer one gets past
// the same point. A deploy that has started is never interrupted.
//
// Triggered by polling GitHub every 2 minutes (GitHub can't reach this Mac
// for webhooks), or with "Build Now".
// OAT later: if stage 8 was aborted, open that build → "Restart from Stage"
// → 8 Approve OAT, to get the prompt again without rebuilding (its images
// stay in the registry while it is one of the newest 2 builds, or running).
// Roll back: restart the previous build from "5 Deploy SIT" or
// "8 Approve OAT", or run the playbook with its tag.

def deploy(String envName, String tagArgs) {
  // "Restart from Stage" (e.g. from 8 Approve OAT on an aborted build) skips
  // stage 1, so IMAGE_TAG isn't set. The restarted build keeps the original
  // commit, so check it out again and take the tag from it.
  if (!env.IMAGE_TAG) {
    checkout scm
    env.IMAGE_TAG = sh(returnStdout: true, script: 'git rev-parse --short=12 HEAD').trim()
    echo "Restarted build: using tag ${env.IMAGE_TAG} from its commit"
  }
  dir('ansible') {
    sh "ansible-playbook deploy.yml -e env=${envName} -e tag=${env.IMAGE_TAG} ${tagArgs}"
  }
}

pipeline {
  agent any

  options {
    timestamps()
    skipDefaultCheckout()
    buildDiscarder(logRotator(numToKeepStr: '30'))
  }

  triggers {
    pollSCM('H/2 * * * *')
  }

  environment {
    // Jenkins runs as a launchd agent; make the Homebrew and Docker tools visible.
    PATH = "/opt/homebrew/bin:/usr/local/bin:${env.PATH}"
    // Without a VAULT_TOKEN the playbook and sign-images.sh use the Vault dev
    // token / ~/.config/banking-e2e on this Mac.
  }

  stages {
    stage('1 Checkout') {
      steps {
        checkout scm
        script {
          env.IMAGE_TAG = sh(returnStdout: true, script: 'git rev-parse --short=12 HEAD').trim()
          currentBuild.displayName = "#${env.BUILD_NUMBER} ${env.IMAGE_TAG}"
          currentBuild.description = 'SIT: http://sit.banking.localhost'
        }
      }
    }

    stage('2 Maven build + tests') {
      steps {
        sh 'JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./mvnw -B -ntp verify'
      }
      post {
        always {
          junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
        }
      }
    }

    stage('3 Build + push images') {
      steps {
        // Docker's "credsStore": "desktop" needs the macOS keychain, which a
        // launchd job can't always open. Use a copy of the Docker config
        // without credential helpers; the one empty auth entry stops the CLI
        // from auto-detecting the keychain again.
        // lock('registry'): pushes never overlap stage 7's garbage collection.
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
            DOCKER_CONFIG="$D" PREBUILT=1 IMAGES_FILE="$T/images.txt" ./build-images.sh
            cp "$T/images.txt" images.txt
            cat images.txt
          '''
        }
        archiveArtifacts artifacts: 'images.txt', fingerprint: true
      }
    }

    stage('4 Sign images') {
      steps {
        lock('registry') {
          sh './scripts/sign-images.sh images.txt'
        }
      }
    }

    stage('5 Deploy SIT') {
      steps {
        lock(resource: 'deploy-sit', inversePrecedence: true) {
          milestone(1)
          deploy('sit', '--skip-tags smoke')
        }
      }
    }

    stage('6 Smoke test SIT') {
      steps {
        lock(resource: 'deploy-sit', inversePrecedence: true) {
          milestone(2)
          deploy('sit', '--tags smoke')
        }
      }
    }

    stage('7 Clean up old images') {
      steps {
        // Keep this build, one backup, and whatever sit/oat run. A cleanup
        // problem marks the stage unstable (yellow) but doesn't block OAT.
        catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
          lock('registry') {
            sh 'KEEP=2 ./scripts/cleanup-images.sh'
          }
        }
      }
    }

    stage('8 Approve OAT') {
      steps {
        timeout(time: 7, unit: 'DAYS') {
          input message: "Deploy ${env.IMAGE_TAG} to OAT?", ok: 'Deploy to OAT'
        }
        // Approving this build aborts older builds still waiting here.
        milestone(3)
      }
    }

    stage('9 Deploy OAT') {
      steps {
        lock(resource: 'deploy-oat', inversePrecedence: true) {
          milestone(4)
          deploy('oat', '--skip-tags smoke')
        }
        script {
          currentBuild.description = 'SIT: http://sit.banking.localhost  OAT: http://oat.banking.localhost'
        }
      }
    }

    stage('10 Smoke test OAT') {
      steps {
        lock(resource: 'deploy-oat', inversePrecedence: true) {
          milestone(5)
          deploy('oat', '--tags smoke')
        }
      }
    }
  }
}
