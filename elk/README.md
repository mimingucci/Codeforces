# Local ELK

This overlay runs a local-only Elastic Stack for development logs:

- Elasticsearch stores log data streams.
- Kibana provides Discover, dashboards, and index management.
- Logstash parses, redacts, and routes events.
- Filebeat tails Docker container logs from the host.

It is intentionally not production secure. Ports bind to `127.0.0.1` by default
and Elasticsearch security is disabled for local development.

## Run

Create a local env file:

```bash
cp elk/.env.example elk/.env
```

Start ELK:

```bash
docker compose --env-file elk/.env -f docker-compose.elk.yml up -d
```

Start the application stack separately when needed:

```bash
docker compose -f docker-compose.yml up -d
```

Kibana is available at http://localhost:5601.
Elasticsearch is available at http://localhost:9200.
Logstash Beats input is available at `localhost:5044`.

## Verify

Check container health:

```bash
docker compose --env-file elk/.env -f docker-compose.elk.yml ps
```

Check Elasticsearch:

```bash
curl http://localhost:9200/_cluster/health?pretty
curl http://localhost:9200/_data_stream/logs-codeforces.*-local?pretty
```

In Kibana, create a data view for:

```text
logs-codeforces.*-local
```

Useful Discover filters:

```text
service.name : "api-gateway"
log.level : "ERROR"
event.dataset : "codeforces.submission"
```

## How Logs Flow

Spring services use ECS JSON console logs in their Docker profile. Filebeat reads
Docker log files with the modern `filestream` input and `container` parser, then
sends events to Logstash. Logstash parses JSON messages, adds local project
metadata, redacts common secrets, and writes to Elasticsearch data streams.

Data stream names follow this pattern:

```text
logs-codeforces.<service_name>-local
```

Examples:

```text
logs-codeforces.api_gateway-local
logs-codeforces.submission-local
logs-codeforces.ranking-local
```

## Reset Local Data

Stop ELK and remove only ELK volumes:

```bash
docker compose --env-file elk/.env -f docker-compose.elk.yml down -v
```

## Notes

- Use the same `ELASTIC_VERSION` for Elasticsearch, Kibana, Logstash, and
  Filebeat.
- This setup assumes Docker stores container logs under
  `/var/lib/docker/containers`, which is normal on Linux and WSL Docker Engine.
- Keep sensitive payloads out of logs. The Logstash redaction catches common
  tokens/passwords, but application code should still avoid logging request
  bodies, submitted source code, JWTs, private keys, and email secrets.
- For production, enable Elastic security/TLS, move Logstash off the application
  host, configure ILM/data stream lifecycle policies, and run a resilient
  Elasticsearch deployment.
