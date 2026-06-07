package com.mimingucci.api_gateway.utils;

import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;

import java.net.InetSocketAddress;
import java.util.List;

public final class ClientIpResolver {

    private static final List<String> FORWARDED_IP_HEADERS = List.of(
            "X-Forwarded-For",
            "X-Real-IP"
    );

    private ClientIpResolver() {
    }

    public static String resolve(ServerHttpRequest request, boolean trustForwardedHeaders) {
        if (trustForwardedHeaders) {
            String forwardedIp = resolveForwardedIp(request);
            if (StringUtils.hasText(forwardedIp)) {
                return forwardedIp;
            }
        }

        InetSocketAddress remoteAddress = request.getRemoteAddress();
        if (remoteAddress == null) {
            return "unknown";
        }

        if (remoteAddress.getAddress() != null) {
            return remoteAddress.getAddress().getHostAddress();
        }

        return remoteAddress.getHostString();
    }

    private static String resolveForwardedIp(ServerHttpRequest request) {
        for (String header : FORWARDED_IP_HEADERS) {
            String value = request.getHeaders().getFirst(header);
            if (StringUtils.hasText(value)) {
                return normalizeForwardedIp(value);
            }
        }

        return null;
    }

    private static String normalizeForwardedIp(String value) {
        String ip = value.split(",")[0].trim();

        if (ip.startsWith("[") && ip.contains("]")) {
            return ip.substring(1, ip.indexOf(']'));
        }

        int colonIndex = ip.indexOf(':');
        if (colonIndex > 0 && colonIndex == ip.lastIndexOf(':') && ip.contains(".")) {
            return ip.substring(0, colonIndex);
        }

        return ip;
    }
}
