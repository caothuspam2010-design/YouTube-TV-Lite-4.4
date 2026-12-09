package com.youtubetv.lite44.network;

import android.util.Log;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;

/**
 * Custom SSLSocketFactory to enable TLS 1.2 and SNI (Server Name Indication) on Android 4.4 KitKat (API 19).
 * Crucial for Google, Googlevideo CDN, and Cloudflare.
 */
public class TLSSocketFactory extends SSLSocketFactory {
    private static final String TAG = "TLSSocketFactory";
    private final SSLSocketFactory internalSSLSocketFactory;

    public TLSSocketFactory() throws KeyManagementException, NoSuchAlgorithmException {
        SSLContext context;
        try {
            context = SSLContext.getInstance("TLSv1.2");
        } catch (NoSuchAlgorithmException e) {
            context = SSLContext.getInstance("TLS");
        }
        TrustAllManager trustAll = new TrustAllManager();
        context.init(null, new TrustManager[]{trustAll}, new java.security.SecureRandom());
        internalSSLSocketFactory = context.getSocketFactory();
    }

    public TLSSocketFactory(TrustManager[] trustManagers) throws KeyManagementException, NoSuchAlgorithmException {
        SSLContext context;
        try {
            context = SSLContext.getInstance("TLSv1.2");
        } catch (NoSuchAlgorithmException e) {
            context = SSLContext.getInstance("TLS");
        }
        context.init(null, trustManagers, new java.security.SecureRandom());
        internalSSLSocketFactory = context.getSocketFactory();
    }

    public TLSSocketFactory(SSLContext context) {
        internalSSLSocketFactory = context.getSocketFactory();
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return filterCiphers(internalSSLSocketFactory.getDefaultCipherSuites());
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return filterCiphers(internalSSLSocketFactory.getSupportedCipherSuites());
    }

    @Override
    public Socket createSocket() throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(), null);
    }

    @Override
    public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(s, host, port, autoClose), host);
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException, UnknownHostException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port), host);
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException, UnknownHostException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port, localHost, localPort), host);
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(host, port), host != null ? host.getHostName() : null);
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
        return enableTLSOnSocket(internalSSLSocketFactory.createSocket(address, port, localAddress, localPort), address != null ? address.getHostName() : null);
    }

    private static String[] filterCiphers(String[] ciphers) {
        if (ciphers == null) return new String[0];
        List<String> list = new ArrayList<>();
        for (String c : ciphers) {
            if (c == null) continue;
            String upper = c.toUpperCase();
            if (upper.contains("FALLBACK")) continue;
            if (upper.contains("NULL")) continue;
            if (upper.contains("EXPORT")) continue;
            if (upper.contains("ANON")) continue;
            list.add(c);
        }
        return list.toArray(new String[0]);
    }

    private Socket enableTLSOnSocket(Socket socket, String host) {
        if (socket instanceof SSLSocket) {
            SSLSocket sslSocket = (SSLSocket) socket;

            try {
                String[] supported = sslSocket.getSupportedProtocols();
                if (supported != null && supported.length > 0) {
                    List<String> suppList = Arrays.asList(supported);
                    List<String> preferred = new ArrayList<>();
                    if (suppList.contains("TLSv1.3")) {
                        preferred.add("TLSv1.3");
                    }
                    if (suppList.contains("TLSv1.2")) {
                        preferred.add("TLSv1.2");
                    }
                    if (!preferred.isEmpty()) {
                        sslSocket.setEnabledProtocols(preferred.toArray(new String[0]));
                    } else {
                        List<String> fallbackProtocols = new ArrayList<>();
                        for (String p : supported) {
                            if (!"SSLv3".equalsIgnoreCase(p)) fallbackProtocols.add(p);
                        }
                        if (!fallbackProtocols.isEmpty()) {
                            sslSocket.setEnabledProtocols(fallbackProtocols.toArray(new String[0]));
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Error setting enabled protocols", e);
            }

            try {
                String[] supportedCiphers = sslSocket.getSupportedCipherSuites();
                String[] filtered = filterCiphers(supportedCiphers);
                if (filtered.length > 0) {
                    sslSocket.setEnabledCipherSuites(filtered);
                }
            } catch (Exception e) {
                Log.w(TAG, "Error filtering cipher suites", e);
            }

            try {
                Method setTlsFallbackScsv = sslSocket.getClass().getMethod("setTlsFallbackScsv", boolean.class);
                setTlsFallbackScsv.invoke(sslSocket, false);
            } catch (Exception ignored) {
            }

            if (host != null && !host.isEmpty()) {
                try {
                    Method setHostname = sslSocket.getClass().getMethod("setHostname", String.class);
                    setHostname.invoke(sslSocket, host);
                } catch (Exception ignored) {
                }
                try {
                    Method setUseSessionTickets = sslSocket.getClass().getMethod("setUseSessionTickets", boolean.class);
                    setUseSessionTickets.invoke(sslSocket, true);
                } catch (Exception ignored) {
                }
            }
        }
        return socket;
    }
}
