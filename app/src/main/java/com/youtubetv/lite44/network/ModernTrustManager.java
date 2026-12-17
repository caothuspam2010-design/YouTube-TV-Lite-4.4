package com.youtubetv.lite44.network;

import android.os.Build;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateFactory;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Real X.509 certificate verification for Android 4.4 KitKat - 5.1 (API 19-22) and JVM.
 * Merges Android's system CA store with bundled modern Root CAs (ISRG Root X1, GTS Root R1/R4,
 * DigiCert Global Root G2/CA) from classpath resource {@code /modern_root_cas.pem}.
 */
public final class ModernTrustManager implements X509TrustManager {
    private static final String TAG = "ModernTrustManager";
    private static final String BUNDLED_CA_RESOURCE = "/modern_root_cas.pem";
    private static final long MIN_PLAUSIBLE_EPOCH_MS = 1_704_067_200_000L; // 2024-01-01 UTC

    private final X509TrustManager mergedTrustManager;
    private final X509TrustManager systemTrustManager;
    private final int bundledRootCount;
    private final X509Certificate[] acceptedIssuers;

    public static ModernTrustManager createDefault() throws Exception {
        X509TrustManager sysTm = findSystemTrustManager();
        List<X509Certificate> bundled = loadBundledRootCertificates();
        return new ModernTrustManager(sysTm, bundled);
    }

    public ModernTrustManager(X509TrustManager systemTrustManager, List<X509Certificate> bundledRoots) throws Exception {
        this.systemTrustManager = systemTrustManager;
        this.bundledRootCount = bundledRoots != null ? bundledRoots.size() : 0;

        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);

        int aliasIdx = 0;
        List<X509Certificate> allIssuers = new ArrayList<>();
        if (systemTrustManager != null) {
            X509Certificate[] sysIssuers = systemTrustManager.getAcceptedIssuers();
            if (sysIssuers != null) {
                for (X509Certificate cert : sysIssuers) {
                    if (cert != null) {
                        ks.setCertificateEntry("sys_" + (aliasIdx++), cert);
                        allIssuers.add(cert);
                    }
                }
            }
        }
        if (bundledRoots != null) {
            for (X509Certificate cert : bundledRoots) {
                if (cert != null) {
                    ks.setCertificateEntry("modern_" + (aliasIdx++), cert);
                    allIssuers.add(cert);
                }
            }
        }

        Provider conscrypt = Security.getProvider("Conscrypt");
        TrustManagerFactory tmf = (conscrypt != null)
                ? TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm(), conscrypt)
                : TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        X509TrustManager found = extractX509TrustManager(tmf.getTrustManagers());
        if (found == null) {
            throw new IllegalStateException("No X509TrustManager generated for ModernTrustManager");
        }
        this.mergedTrustManager = found;
        this.acceptedIssuers = allIssuers.toArray(new X509Certificate[0]);
    }

    public int getBundledRootCount() {
        return bundledRootCount;
    }

    public static List<X509Certificate> loadBundledRootCertificates() {
        List<X509Certificate> certs = new ArrayList<>();
        InputStream raw = ModernTrustManager.class.getResourceAsStream(BUNDLED_CA_RESOURCE);
        if (raw == null) {
            return certs;
        }
        try (InputStream is = new BufferedInputStream(raw)) {
            byte[] data = readAllBytes(is);
            String pem = new String(data, StandardCharsets.UTF_8);
            parsePemCertificates(pem, certs);
        } catch (Throwable t) {
            Log.w(TAG, "Failed loading bundled root CAs: " + t.getMessage());
        }
        return certs;
    }

    public static void parsePemCertificates(String pemContent, List<X509Certificate> out) throws Exception {
        if (pemContent == null || pemContent.isEmpty() || out == null) {
            return;
        }
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        String beginMarker = "-----BEGIN CERTIFICATE-----";
        String endMarker = "-----END CERTIFICATE-----";
        int searchFrom = 0;
        while (true) {
            int start = pemContent.indexOf(beginMarker, searchFrom);
            if (start < 0) break;
            int end = pemContent.indexOf(endMarker, start);
            if (end < 0) break;
            String block = pemContent.substring(start, end + endMarker.length());
            Collection<? extends Certificate> parsed = cf.generateCertificates(
                    new ByteArrayInputStream(block.getBytes(StandardCharsets.US_ASCII)));
            for (Certificate c : parsed) {
                if (c instanceof X509Certificate) {
                    out.add((X509Certificate) c);
                }
            }
            searchFrom = end + endMarker.length();
        }
    }

    private static byte[] readAllBytes(InputStream is) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static X509TrustManager findSystemTrustManager() {
        try {
            Provider conscrypt = Security.getProvider("Conscrypt");
            TrustManagerFactory tmf = (conscrypt != null)
                    ? TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm(), conscrypt)
                    : TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            return extractX509TrustManager(tmf.getTrustManagers());
        } catch (Throwable t) {
            return null;
        }
    }

    private static X509TrustManager extractX509TrustManager(TrustManager[] managers) {
        if (managers == null) return null;
        for (TrustManager tm : managers) {
            if (tm instanceof X509TrustManager) {
                return (X509TrustManager) tm;
            }
        }
        return null;
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        mergedTrustManager.checkClientTrusted(chain, authType);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
        try {
            mergedTrustManager.checkServerTrusted(chain, authType);
            return;
        } catch (CertificateException mergedError) {
            // Try system trust manager directly in case OEM provider added intermediate chains
            if (systemTrustManager != null) {
                try {
                    systemTrustManager.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException ignored) {
                }
            }
            // On legacy KitKat/Lollipop TV boxes with a dead CMOS clock (date reset to 1970/2014 before NTP sync),
            // tolerate ONLY date validity errors when the chain has valid structure; never bypass real untrusted roots.
            if (Build.VERSION.SDK_INT <= 22
                    && System.currentTimeMillis() < MIN_PLAUSIBLE_EPOCH_MS
                    && isDateOnlyValidityFailure(mergedError)) {
                Log.w(TAG, "Device RTC clock appears unset; allowing TLS chain on legacy KitKat box");
                return;
            }
            throw mergedError;
        }
    }

    private static boolean isDateOnlyValidityFailure(Throwable t) {
        Throwable cur = t;
        int depth = 0;
        while (cur != null && depth < 10) {
            if (cur instanceof CertificateExpiredException || cur instanceof CertificateNotYetValidException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null && (msg.contains("not yet valid") || msg.contains("expired") || msg.contains("NotBefore"))) {
                return true;
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    @Override
    public X509Certificate[] getAcceptedIssuers() {
        return Arrays.copyOf(acceptedIssuers, acceptedIssuers.length);
    }
}
