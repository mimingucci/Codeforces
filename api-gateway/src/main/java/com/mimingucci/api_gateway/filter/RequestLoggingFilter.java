package com.mimingucci.api_gateway.filter;

import com.mimingucci.api_gateway.metrics.GatewayMetrics;
import com.mimingucci.api_gateway.utils.ClientIpResolver;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Component
@RequiredArgsConstructor
public class RequestLoggingFilter implements GlobalFilter, Ordered {

    private final MeterRegistry meterRegistry;
    private final GatewayMetrics gatewayMetrics;
    private final Tracer tracer;

    @Value("${api-gateway.ip-filter.trust-forwarded-headers:false}")
    private boolean trustForwardedHeaders;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();
        String method = request.getMethod().name();
        String clientIp = ClientIpResolver.resolve(request, trustForwardedHeaders);

        // Resolve the OTel trace ID; fall back to Spring's request ID when tracing is off.
        Span currentSpan = tracer.currentSpan();
        String traceId = (currentSpan != null) ? currentSpan.context().traceId() : request.getId();

        // Propagate trace ID as an explicit header so downstream services can log it
        // even before they have their own tracing instrumentation wired up.
        // The W3C traceparent header is also forwarded automatically by the OTel bridge.
        ServerHttpRequest mutatedRequest = request.mutate()
                .header("X-Trace-Id", traceId)
                .build();

        Instant start = Instant.now();
        gatewayMetrics.getActiveRequests().increment();

        log.atInfo()
                .addKeyValue("trace.id", traceId)
                .addKeyValue("client.address", clientIp)
                .addKeyValue("http.request.method", method)
                .addKeyValue("url.path", path)
                .log("Incoming gateway request");

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .doFinally(signalType -> {
                    gatewayMetrics.getActiveRequests().decrement();
                    Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
                    String routeId = route != null ? route.getId() : "unknown";

                    int statusCode = exchange.getResponse().getStatusCode() != null
                            ? exchange.getResponse().getStatusCode().value()
                            : 0;

                    Duration duration = Duration.between(start, Instant.now());
                    long durationMs = duration.toMillis();
                    String sanitizedPath = sanitizePath(path);

                    // Record in Micrometer — becomes a Prometheus histogram automatically
                    Timer.builder("gateway_request_duration_ms")
                            .tag("method", method)
                            .tag("path", sanitizedPath)   // don't put IDs in labels!
                            .tag("status", String.valueOf(statusCode))
                            .register(meterRegistry)
                            .record(duration);

                    log.atInfo()
                            .addKeyValue("trace.id", traceId)
                            .addKeyValue("client.address", clientIp)
                            .addKeyValue("http.request.method", method)
                            .addKeyValue("url.path", path)
                            .addKeyValue("url.path_template", sanitizedPath)
                            .addKeyValue("http.response.status_code", statusCode)
                            .addKeyValue("event.duration", duration.toNanos())
                            .addKeyValue("gateway.request.duration_ms", durationMs)
                            .addKeyValue("gateway.route.id", routeId)
                            .addKeyValue("reactor.signal", signalType.name())
                            .log("Completed gateway request");
                });
    }

    @Override
    public int getOrder() {
        return -1;  // Run first, before routing
    }

    // Sanitize: /api/v1/users/12345 → /api/v1/users/{id}
    // CRITICAL: never put dynamic values like IDs in Prometheus labels.
    // That causes "label cardinality explosion" — millions of unique time series.
    private String sanitizePath(String path) {
        return path.replaceAll("/[0-9a-f]{8}-[0-9a-f-]{27}", "/{uuid}")
                .replaceAll("/\\d+", "/{id}");
    }
}
