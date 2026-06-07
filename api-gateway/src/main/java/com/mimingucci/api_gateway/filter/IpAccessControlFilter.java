package com.mimingucci.api_gateway.filter;

import com.mimingucci.api_gateway.configuration.IpFilterProperties;
import com.mimingucci.api_gateway.utils.ClientIpResolver;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IpAccessControlFilter implements GlobalFilter, Ordered {

    private final IpFilterProperties properties;
    private final Counter blocklistDeniedCounter;
    private final Counter allowlistDeniedCounter;

    public IpAccessControlFilter(IpFilterProperties properties, MeterRegistry meterRegistry) {
        this.properties = properties;
        this.blocklistDeniedCounter = Counter.builder("api.gateway.ip.access.denied")
                .description("Requests denied by the API gateway IP access control filter")
                .tag("reason", "blocklist")
                .register(meterRegistry);
        this.allowlistDeniedCounter = Counter.builder("api.gateway.ip.access.denied")
                .description("Requests denied by the API gateway IP access control filter")
                .tag("reason", "allowlist")
                .register(meterRegistry);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.isEnabled()) {
            return chain.filter(exchange);
        }

        String clientIp = ClientIpResolver.resolve(exchange.getRequest(), properties.isTrustForwardedHeaders());
        if (properties.isBlocked(clientIp)) {
            blocklistDeniedCounter.increment();
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            return exchange.getResponse().setComplete();
        }

        if (!properties.isAllowed(clientIp)) {
            allowlistDeniedCounter.increment();
            exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
            return exchange.getResponse().setComplete();
        }

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
