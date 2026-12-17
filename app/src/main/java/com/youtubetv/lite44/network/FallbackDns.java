package com.youtubetv.lite44.network;

import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import okhttp3.Dns;

/**
 * Resilient DNS resolver for KitKat TV Boxes & ISP routers:
 * 1. Serves cached results within TTL (5 minutes) for fast lookups.
 * 2. Tries system DNS ({@link Dns#SYSTEM}).
 * 3. On system DNS failure, falls back to DNS-over-HTTPS (Cloudflare 1.1.1.1 -> Google 8.8.8.8) JSON API.
 */
public class FallbackDns implements Dns {
    private static final String TAG = "FallbackDns";
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;
    private static final int MAX_CACHE_ENTRIES = 128;
    private static final int DOH_TIMEOUT_MS = 4000;
    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$");
    private static final String[] DOH_ENDPOINTS = {
            "https://1.1.1.1/dns-query?type=A&name=",
            "https://8.8.8.8/resolve?type=A&name="
    };

    private static final class CacheEntry {
        final List<InetAddress> addresses;
        final long expiresAtMs;

        CacheEntry(List<InetAddress> addresses, long expiresAtMs) {
            this.addresses = addresses;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        if (hostname == null || hostname.trim().isEmpty()) {
            throw new UnknownHostException("hostname == null");
        }
        String cleanHost = hostname.trim().toLowerCase(Locale.US);

        // Direct IP literals bypass DNS & DoH (prevents recursion on 1.1.1.1 / 8.8.8.8)
        if (isIpLiteral(cleanHost)) {
            return Collections.singletonList(InetAddress.getByName(cleanHost));
        }

        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(cleanHost);
        if (cached != null && now < cached.expiresAtMs && !cached.addresses.isEmpty()) {
            return cached.addresses;
        }

        UnknownHostException systemFailure = null;
        try {
            List<InetAddress> sysResult = Dns.SYSTEM.lookup(cleanHost);
            if (sysResult != null && !sysResult.isEmpty()) {
                putCache(cleanHost, sysResult, now);
                return sysResult;
            }
        } catch (UnknownHostException e) {
            systemFailure = e;
        } catch (Throwable t) {
            systemFailure = new UnknownHostException("System DNS error: " + t.getMessage());
        }

        // System DNS failed -> fallback to DoH (Cloudflare / Google)
        List<InetAddress> dohResult = lookupViaDoh(cleanHost);
        if (!dohResult.isEmpty()) {
            putCache(cleanHost, dohResult, now);
            return dohResult;
        }

        // Serve stale cache if network DNS temporarily blipped
        if (cached != null && !cached.addresses.isEmpty()) {
            return cached.addresses;
        }

        throw systemFailure != null ? systemFailure : new UnknownHostException("Unable to resolve host: " + cleanHost);
    }

    private void putCache(String host, List<InetAddress> addresses, long nowMs) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.clear();
        }
        cache.put(host, new CacheEntry(Collections.unmodifiableList(new ArrayList<>(addresses)), nowMs + CACHE_TTL_MS));
    }

    public static boolean isIpLiteral(String host) {
        if (host == null || host.isEmpty()) return false;
        return IPV4_PATTERN.matcher(host).matches() || host.contains(":");
    }

    private List<InetAddress> lookupViaDoh(String hostname) {
        for (String endpointPrefix : DOH_ENDPOINTS) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(endpointPrefix + URLEncoder.encode(hostname, "UTF-8"));
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(DOH_TIMEOUT_MS);
                conn.setReadTimeout(DOH_TIMEOUT_MS);
                conn.setRequestProperty("Accept", "application/dns-json");
                conn.setRequestProperty("User-Agent", "YouTubeTVLite/DoH");
                int code = conn.getResponseCode();
                if (code == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(line);
                        }
                    }
                    List<String> ips = parseDohJsonAddresses(sb.toString());
                    if (!ips.isEmpty()) {
                        List<InetAddress> addrs = new ArrayList<>(ips.size());
                        for (String ip : ips) {
                            addrs.add(InetAddress.getByName(ip));
                        }
                        Log.i(TAG, "DoH resolved " + hostname + " -> " + ips.get(0));
                        return addrs;
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "DoH lookup failed for " + hostname + ": " + t.getMessage());
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return Collections.emptyList();
    }

    /**
     * Pure JVM-testable parser for RFC 8484 / Cloudflare / Google DNS-over-HTTPS JSON responses.
     * Extracts valid A (type 1) IPv4 answers.
     */
    public static List<String> parseDohJsonAddresses(String json) {
        List<String> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return result;
        }
        try {
            JsonElement parsed = new JsonParser().parse(json.trim());
            if (parsed == null || !parsed.isJsonObject()) {
                return result;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("Status") && root.get("Status").getAsInt() != 0) {
                return result;
            }
            if (!root.has("Answer") || !root.get("Answer").isJsonArray()) {
                return result;
            }
            JsonArray answers = root.getAsJsonArray("Answer");
            for (int i = 0; i < answers.size(); i++) {
                JsonElement el = answers.get(i);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject ans = el.getAsJsonObject();
                int type = ans.has("type") ? ans.get("type").getAsInt() : 0;
                String data = ans.has("data") && !ans.get("data").isJsonNull()
                        ? ans.get("data").getAsString().trim()
                        : "";
                if (type == 1 && IPV4_PATTERN.matcher(data).matches() && !result.contains(data)) {
                    result.add(data);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }
}
