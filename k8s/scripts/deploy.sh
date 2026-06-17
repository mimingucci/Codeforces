#!/usr/bin/env bash
# Deploys the full Codeforces cluster to minikube in dependency order.
# Prerequisites: minikube running, secrets created (run create-secrets.sh first),
#                images loaded (run build-images.sh first).
set -euo pipefail

K8S="$(cd "$(dirname "$0")/.." && pwd)"

apply() {
  echo "==> Applying $1..."
  kubectl apply -f "$K8S/$1"
}

wait_for() {
  local resource="$1"
  local namespace="${2:-codeforces}"
  echo "--- Waiting for $resource to be ready..."
  kubectl rollout status "$resource" -n "$namespace" --timeout=300s
}

# Namespace and shared config
apply namespace.yaml
apply config/configmap.yaml

echo ""
echo "=== Infrastructure ==="

# MySQL
apply infrastructure/mysql/secret.yaml
apply infrastructure/mysql/service.yaml
apply infrastructure/mysql/statefulset.yaml
wait_for statefulset/mysql

# Redis
apply infrastructure/redis/service.yaml
apply infrastructure/redis/statefulset.yaml
wait_for statefulset/redis

# Zookeeper → Kafka
apply infrastructure/zookeeper/service.yaml
apply infrastructure/zookeeper/deployment.yaml
wait_for deployment/zookeeper

apply infrastructure/kafka/service.yaml
apply infrastructure/kafka/deployment.yaml
wait_for deployment/kafka

echo "--- Creating Kafka topics..."
apply infrastructure/kafka/topics-job.yaml
kubectl wait --for=condition=complete job/kafka-topics-setup -n codeforces --timeout=120s

# Jaeger (tracing)
apply infrastructure/jaeger/service.yaml
apply infrastructure/jaeger/deployment.yaml

# Eureka (service registry for Feign clients)
apply infrastructure/eureka/service.yaml
apply infrastructure/eureka/deployment.yaml
wait_for deployment/eureka

echo ""
echo "=== Application Services ==="

for svc in auth user blog comment contest problem submission testcase ranking \
            submission-evaluation-handler notification judger; do
  apply "services/$svc/service.yaml"
  apply "services/$svc/deployment.yaml"
done

echo ""
echo "=== API Gateway ==="
apply api-gateway/rbac.yaml
apply api-gateway/service.yaml
apply api-gateway/deployment.yaml
apply api-gateway/ingress.yaml
wait_for deployment/api-gateway

echo ""
echo "=== Frontends ==="
apply frontends/codeforces/service.yaml
apply frontends/codeforces/deployment.yaml
apply frontends/polygon/service.yaml
apply frontends/polygon/deployment.yaml

echo ""
echo "=== Deployment complete ==="
kubectl get pods -n codeforces
echo ""
echo "Access points (run 'minikube ip' to get the cluster IP):"
echo "  API Gateway : http://\$(minikube ip):30080"
echo "  Frontend    : http://\$(minikube ip):30300"
echo "  Polygon     : http://\$(minikube ip):30400"
echo "  Jaeger UI   : kubectl port-forward -n codeforces svc/jaeger 16686:16686"
echo "  Eureka UI   : kubectl port-forward -n codeforces svc/eureka 8761:8761"
