package com.mimingucci.api_gateway.controller;

import com.mimingucci.api_gateway.metrics.GatewayMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/fallback")
public class GatewayFallbackController {

    private static final Pattern SERVICE_NAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");

    private final GatewayMetrics gatewayMetrics;

    @RequestMapping("/{service}")
    public Mono<ResponseEntity<Map<String, Object>>> fallback(
            @PathVariable String service,
            ServerWebExchange exchange
    ) {
        String serviceName = normalizeServiceName(service);
        Throwable throwable = exchange.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);

        gatewayMetrics.recordCircuitBreakerFallback(serviceName);

        LoggingEventBuilder event = log.atWarn()
                .addKeyValue("event.action", "circuit_breaker_fallback")
                .addKeyValue("gateway.fallback.service", serviceName)
                .addKeyValue("http.response.status_code", HttpStatus.SERVICE_UNAVAILABLE.value());

        if (throwable != null) {
            event.addKeyValue("error.type", throwable.getClass().getName())
                    .addKeyValue("error.message", throwable.getMessage());
        }

        event.log("Circuit breaker fallback triggered");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("error", "Service Unavailable");
        body.put("service", serviceName);
        body.put("message", "The " + serviceName + " service is temporarily unavailable");

        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body));
    }

    private String normalizeServiceName(String service) {
        if (service == null) {
            return "unknown";
        }

        String normalized = service.trim().toLowerCase();
        if (SERVICE_NAME_PATTERN.matcher(normalized).matches()) {
            return normalized;
        }

        return "unknown";
    }
}
