#!/usr/bin/env bash
# Creates K8s secrets from local files. Run once before first deploy.
set -euo pipefail

NAMESPACE=codeforces
REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"

echo "==> Creating namespace..."
kubectl apply -f "$REPO_ROOT/k8s/namespace.yaml"

echo "==> Creating jwt-keys secret from RSA key files..."
kubectl create secret generic jwt-keys \
  --namespace="$NAMESPACE" \
  --from-file=public-key.pem="$REPO_ROOT/public-key.pem" \
  --from-file=private-key.pem="$REPO_ROOT/private-key.pem" \
  --dry-run=client -o yaml | kubectl apply -f -

echo "==> Creating mysql-init-sql ConfigMap..."
kubectl create configmap mysql-init-sql \
  --namespace="$NAMESPACE" \
  --from-file=init.sql="$REPO_ROOT/mysql/init.sql" \
  --dry-run=client -o yaml | kubectl apply -f -

echo "==> Applying mysql-secret..."
kubectl apply -f "$REPO_ROOT/k8s/infrastructure/mysql/secret.yaml"

echo "==> Done. Secrets and ConfigMaps created."
