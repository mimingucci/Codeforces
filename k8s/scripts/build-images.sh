#!/usr/bin/env bash
# Builds all service Docker images and loads them into minikube's Docker daemon.
# Run from the repo root or pass REPO_ROOT as env var.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"

# Point shell to minikube's Docker daemon so images are available inside the cluster
eval "$(minikube docker-env)"

build_and_load() {
  local name="$1"
  local context="$2"
  echo "==> Building $name..."
  docker build -t "$name:latest" "$REPO_ROOT/$context"
}

# Infrastructure — only custom-built services
build_and_load eureka          eureka

# Application services
build_and_load auth            auth
build_and_load user            user
build_and_load blog            blog
build_and_load comment         comment
build_and_load contest         contest
build_and_load problem         problem
build_and_load submission      submission
build_and_load testcase        testcase
build_and_load ranking         ranking
build_and_load judger          judger

# Non-JVM services
build_and_load submission-evaluation-handler  submission-evaluation-handler
build_and_load notification    notification

# Frontends
build_and_load codeforces-frontend  codeforces
build_and_load polygon-frontend     polygon

# API Gateway
build_and_load api-gateway     api-gateway

echo ""
echo "==> All images built. Run 'docker images' to verify."
echo "    Remember to build JARs first: 'mvn clean package -DskipTests' in each service dir."
