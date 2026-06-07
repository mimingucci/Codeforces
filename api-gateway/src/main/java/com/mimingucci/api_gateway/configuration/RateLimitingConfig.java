package com.mimingucci.api_gateway.configuration;

import com.mimingucci.api_gateway.utils.ClientIpResolver;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

@Configuration
public class RateLimitingConfig {

    @Value("${api-gateway.ip-filter.trust-forwarded-headers:false}")
    private boolean trustForwardedHeaders;

    @Bean
    public KeyResolver clientIpKeyResolver() {
        return exchange -> Mono.just("ip:" + ClientIpResolver.resolve(exchange.getRequest(), trustForwardedHeaders));
    }
}
