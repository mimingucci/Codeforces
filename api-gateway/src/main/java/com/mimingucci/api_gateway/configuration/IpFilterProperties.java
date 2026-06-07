package com.mimingucci.api_gateway.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "api-gateway.ip-filter")
public class IpFilterProperties {

    private boolean enabled = true;
    private boolean trustForwardedHeaders = false;
    private List<String> allowlist = new ArrayList<>();
    private List<String> blocklist = new ArrayList<>();
    private List<IpRange> allowedRanges = List.of();
    private List<IpRange> blockedRanges = List.of();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isTrustForwardedHeaders() {
        return trustForwardedHeaders;
    }

    public void setTrustForwardedHeaders(boolean trustForwardedHeaders) {
        this.trustForwardedHeaders = trustForwardedHeaders;
    }

    public List<String> getAllowlist() {
        return allowlist;
    }

    public void setAllowlist(List<String> allowlist) {
        this.allowlist = allowlist == null ? new ArrayList<>() : allowlist;
        this.allowedRanges = compileRanges(this.allowlist);
    }

    public List<String> getBlocklist() {
        return blocklist;
    }

    public void setBlocklist(List<String> blocklist) {
        this.blocklist = blocklist == null ? new ArrayList<>() : blocklist;
        this.blockedRanges = compileRanges(this.blocklist);
    }

    public boolean isAllowed(String ip) {
        if (allowedRanges.isEmpty()) {
            return true;
        }

        InetAddress address = parseAddress(ip);
        return address != null && allowedRanges.stream().anyMatch(range -> range.matches(address));
    }

    public boolean isBlocked(String ip) {
        InetAddress address = parseAddress(ip);
        return address != null && blockedRanges.stream().anyMatch(range -> range.matches(address));
    }

    private static List<IpRange> compileRanges(List<String> values) {
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(IpRange::parse)
                .toList();
    }

    private static InetAddress parseAddress(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String ip = value.trim();
        try {
            if (ip.contains(":")) {
                return InetAddress.getByName(ip);
            }

            return parseIpv4Address(ip);
        } catch (UnknownHostException | IllegalArgumentException e) {
            return null;
        }
    }

    private static InetAddress parseIpv4Address(String value) throws UnknownHostException {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            throw new IllegalArgumentException("Invalid IPv4 address: " + value);
        }

        byte[] address = new byte[4];
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].matches("\\d{1,3}")) {
                throw new IllegalArgumentException("Invalid IPv4 address: " + value);
            }

            int octet = Integer.parseInt(parts[i]);
            if (octet < 0 || octet > 255) {
                throw new IllegalArgumentException("Invalid IPv4 address: " + value);
            }

            address[i] = (byte) octet;
        }

        return InetAddress.getByAddress(address);
    }

    private record IpRange(byte[] networkAddress, int prefixLength) {

        private static IpRange parse(String value) {
            String[] parts = value.trim().split("/", -1);
            if (parts.length > 2 || parts[0].isBlank()) {
                throw new IllegalArgumentException("Invalid IP filter entry: " + value);
            }

            InetAddress address = parseAddress(parts[0]);
            if (address == null) {
                throw new IllegalArgumentException("Invalid IP filter address: " + value);
            }

            byte[] bytes = address.getAddress();
            int maxPrefixLength = bytes.length * Byte.SIZE;
            int prefixLength = parts.length == 2 ? Integer.parseInt(parts[1]) : maxPrefixLength;

            if (prefixLength < 0 || prefixLength > maxPrefixLength) {
                throw new IllegalArgumentException("Invalid IP filter prefix length: " + value);
            }

            return new IpRange(mask(bytes, prefixLength), prefixLength);
        }

        private boolean matches(InetAddress address) {
            byte[] candidate = address.getAddress();
            if (candidate.length != networkAddress.length) {
                return false;
            }

            byte[] candidateNetwork = mask(candidate, prefixLength);
            for (int i = 0; i < networkAddress.length; i++) {
                if (networkAddress[i] != candidateNetwork[i]) {
                    return false;
                }
            }

            return true;
        }

        private static byte[] mask(byte[] address, int prefixLength) {
            byte[] masked = address.clone();
            int fullBytes = prefixLength / Byte.SIZE;
            int remainingBits = prefixLength % Byte.SIZE;

            if (fullBytes < masked.length) {
                int mask = remainingBits == 0 ? 0 : 0xFF << (Byte.SIZE - remainingBits);
                masked[fullBytes] = (byte) (masked[fullBytes] & mask);

                for (int i = fullBytes + 1; i < masked.length; i++) {
                    masked[i] = 0;
                }
            }

            return masked;
        }
    }
}
