# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

A Codeforces-inspired online judge platform built on microservices. The system supports competitive programming contests, problem solving, code submission with automated judging, real-time leaderboards, blogs, and chat.

## Services

| Service | Language/Framework | Port | Description |
|---|---|---|---|
| `api-gateway` | Spring Boot (WebFlux, reactive) | 8080 | Entry point; JWT validation, rate limiting, circuit breakers, routing |
| `eureka` | Spring Boot (Eureka Server) | 8761 | Service discovery registry |
| `auth` | Spring Boot | — | Registration, login, JWT issuance (RS256) |
| `user` | Spring Boot | — | Profiles, WebSocket chat, notifications, Cloudinary avatar upload |
| `problem` | Spring Boot | — | Problem CRUD, Cloudinary file upload |
| `contest` | Spring Boot | — | Contests, virtual contests, invitations |
| `submission` | Spring Boot | 8087 | Submission lifecycle, MOSS plagiarism detection |
| `testcase` | Spring Boot | 8097 | Test case storage |
| `ranking` | Spring Boot | 8089 | Real-time leaderboard (Redis), rating calculation |
| `submission-evaluation-handler` | Python (FastAPI) | 8088 | Consumes judge events, runs code via judger, publishes results |
| `notification` | NestJS | 8095 | Kafka consumer, email dispatch |
| `judger` | C (sandbox) | — | Low-level code execution sandbox (QingdaoU judger) |
| `codeforces` | React (CRA) | 3000 | Main user-facing frontend |
| `polygon` | Next.js | 4000 | Problem-setter / admin frontend |

## Infrastructure

- **MySQL 8.0** — primary datastore for all Spring Boot services (single `codeforces` database, JPA/Hibernate)
- **Redis 7.2** — rate limiting (gateway) and leaderboard sorted sets (ranking)
- **Kafka** (Confluent 7.3, Zookeeper) — async event bus
- **Eureka** — service discovery; all services register with `lb://` load-balanced URIs
- **JWT (RS256)** — RSA key pair in `private-key.pem` / `public-key.pem` at repo root; gateway validates, downstream services read `X-User-Email` and `X-User-Roles` headers injected by the gateway

## Kafka Topics

| Topic | Producer | Consumer |
|---|---|---|
| `submission.judge` | submission | submission-evaluation-handler |
| `virtual.submission.judge` | submission | submission-evaluation-handler |
| `submission.result` | submission-evaluation-handler | ranking |
| `virtual.submission.result` | submission-evaluation-handler | ranking |
| `submission.update` | submission-evaluation-handler | submission |
| `contest.action` | contest | ranking |
| `virtual.contest.action` | contest | ranking |

## Service Architecture Pattern

All Spring Boot services follow the same layered structure:

```
presentation/
  api/            # Controller interface + @RestController impl
  dto/            # request/ and response/ DTOs
application/      # ApplicationService interface + impl/ (orchestration, assemblers)
domain/
  model/          # Domain objects
  repository/     # Repository interfaces
  service/        # Domain service interfaces + impl/
  client/         # Feign client interfaces for cross-service calls
infrastructure/
  repository/
    entity/       # JPA entities
    jpa/          # Spring Data JPA repositories
    converter/    # MapStruct converters (entity ↔ domain)
common/
  configuration/  # Spring configs (Kafka, Feign, Web, Security)
  constant/       # PathConstants, KafkaTopicConstants, ErrorMessageConstants
  interceptor/    # JwtAuthenticationInterceptor (parses X-User-Email/X-User-Roles headers)
  enums/
  exception/
```

Controllers are defined as interfaces; implementations are separate `@RestController` classes. `BaseResponse<T>` wraps all HTTP responses. JWT identity is read from HTTP headers populated by the gateway — downstream services do **not** validate the JWT themselves.

## Build Commands

Build an individual Spring Boot service (run from the service directory):
```bash
cd <service-name>
mvn clean package -DskipTests
```

Run a Spring Boot service locally:
```bash
mvn spring-boot:run
```

Run tests for a service:
```bash
mvn test
# Single test class:
mvn test -Dtest=MyServiceTest
```

Build and start all services with Docker Compose:
```bash
docker compose up --build
```

Start only infrastructure (Kafka, MySQL, Redis, Eureka):
```bash
docker compose up zookeeper kafka redis mysql eureka-server
```

Start monitoring stack (Prometheus + Grafana):
```bash
docker compose -f docker-compose.monitoring.yml up
```

Start ELK stack (Elasticsearch + Kibana + Logstash):
```bash
docker compose -f docker-compose.elk.yml up
```

Polygon frontend (Next.js, dev mode):
```bash
cd polygon && npm run dev   # port 4000
```

Codeforces frontend (React CRA, dev mode):
```bash
cd codeforces && npm start  # port 3000
```

Notification service (NestJS):
```bash
cd notification && npm run start:dev
```

submission-evaluation-handler (Python/FastAPI):
```bash
cd submission-evaluation-handler && pip install -r requirements.txt && uvicorn main:app --reload
```

## Key Configuration Notes

- **Local Spring Boot profiles**: default profile uses `localhost` for all infra. Docker profile (`SPRING_PROFILES_ACTIVE=docker`) switches to service-name DNS.
- **Keys**: RSA keys must exist at repo root (`private-key.pem`, `public-key.pem`) before running any service locally. The `api-gateway` config references them at `jwt.public-key-path`.
- **Feign clients** use Eureka service discovery (`lb://service-name`). All Spring Boot services register with Eureka, so Eureka must be running first.
- **MapStruct** is used for all object mapping. Mapper implementations are generated at compile time into `target/generated-sources/`.
- **Snowflake IDs**: Each service has its own `IdGenerator` utility using snowflake algorithm for distributed ID generation.

## Gateway Routing

The gateway routes `/api/v1/<service>/**` to the corresponding Eureka-registered service using circuit breakers (Resilience4j) with fallback at `/fallback/<service>`. WebSocket paths (`/ws/v1/chat/**`) proxy to the `user` service. Rate limiting uses Redis token bucket per client IP (20 req/s replenish, 40 burst).

Public endpoints bypassing JWT: `/api/v1/auth/register`, `/api/v1/auth/login`.
