# Monitoring

This Compose overlay runs Prometheus and Grafana for the API gateway.

Use Docker Compose, not individual `docker run` commands. Compose keeps the
Prometheus/Grafana network, volumes, healthchecks, mounted config, and Grafana
provisioning together.

## Run

Create a local env file for monitoring settings:

```bash
cp monitoring/.env.example monitoring/.env
```

Set a real `GRAFANA_ADMIN_PASSWORD` in `monitoring/.env` before exposing Grafana
outside your machine.

Recommended local command:

```bash
docker compose --env-file monitoring/.env \
  -f docker-compose.yml \
  -f docker-compose.monitoring.yml \
  up -d eureka-server redis api-gateway prometheus grafana
```

If the application stack is already running from this repo, start only
monitoring with the same Compose project name:

```bash
docker compose up -d eureka-server redis api-gateway

docker compose --env-file monitoring/.env \
  -f docker-compose.monitoring.yml \
  up -d
```

For the full application plus monitoring:

```bash
docker compose --env-file monitoring/.env \
  -f docker-compose.yml \
  -f docker-compose.monitoring.yml \
  up -d
```

Prometheus is available at http://localhost:9090.
Grafana is available at http://localhost:3001 with the credentials from
`monitoring/.env`.

Prometheus scrapes the gateway at `http://api-gateway:8080/actuator/prometheus`.

## Verify

```bash
docker compose --env-file monitoring/.env -f docker-compose.monitoring.yml ps
docker compose --env-file monitoring/.env -f docker-compose.monitoring.yml logs -f prometheus grafana
```

In Prometheus, check **Status -> Targets** and confirm the `api-gateway` target
is `UP`. In Grafana, open the **Codeforces / API Gateway Overview** dashboard.

## Production Notes

- Keep `PROMETHEUS_BIND_ADDRESS` and `GRAFANA_BIND_ADDRESS` as `127.0.0.1`
  unless they are behind a reverse proxy, VPN, or private network.
- Replace the example Grafana password with a strong secret.
- Prometheus retention defaults to `15d`; tune `PROMETHEUS_RETENTION_TIME` for
  the disk available to the `prometheus-data` volume.
- Alert rules are loaded from `monitoring/prometheus/rules`. Add Alertmanager
  when you want notification delivery.
