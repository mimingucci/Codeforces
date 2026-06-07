package com.mimingucci.api_gateway.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
@Getter
public class GatewayMetrics {
    private static final String CIRCUIT_BREAKER_FALLBACKS_METRIC = "gateway_circuit_breaker_fallbacks_total";

    private final MeterRegistry registry;

    // Counts requests routed per downstream service
    private final Counter routedRequestsTotal;

    // Counts circuit breaker fallbacks triggered per service
    private final Counter circuitBreakerFallbacksTotal;

    // Tracks how many requests are in-flight right now
    private final AtomicLongGauge activeRequests;

    public GatewayMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.routedRequestsTotal = Counter.builder("gateway_routed_requests_total")
                .description("Total requests routed through the gateway")
                .tag("service", "unknown")   // overridden per-call with withTags()
                .register(registry);

        this.circuitBreakerFallbacksTotal = Counter.builder(CIRCUIT_BREAKER_FALLBACKS_METRIC)
                .description("Total circuit breaker fallbacks triggered")
                .tag("service", "unknown")
                .register(registry);

        // Gauge: use AtomicLong so we can inc/dec from any thread
        AtomicLong activeCount = registry.gauge(
                "gateway_active_requests",
                Tags.of("component", "gateway"),
                new java.util.concurrent.atomic.AtomicLong(0)
        );
        this.activeRequests = new AtomicLongGauge(activeCount);
    }

    public void recordCircuitBreakerFallback(String service) {
        Counter.builder(CIRCUIT_BREAKER_FALLBACKS_METRIC)
                .description("Total circuit breaker fallbacks triggered")
                .tag("service", service)
                .register(registry)
                .increment();
    }

    // Helper wrapper so callers get a clean API
    public record AtomicLongGauge(java.util.concurrent.atomic.AtomicLong ref) {
        public void increment() { ref.incrementAndGet(); }
        public void decrement() { ref.decrementAndGet(); }
    }
}
