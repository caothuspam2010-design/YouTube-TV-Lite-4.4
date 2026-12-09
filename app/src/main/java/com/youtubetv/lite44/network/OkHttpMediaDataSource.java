package com.youtubetv.lite44.network;

import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.upstream.BaseDataSource;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.upstream.TransferListener;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Custom OkHttpMediaDataSource for ExoPlayer on Android 4.4 KitKat (API 19).
 * Ensures all video and audio streaming (progressive MP4, fMP4 adaptive
 * streams,
 * HLS M3U8, TS segments) goes through the custom TLS 1.2 + TrustAllManager +
 * FallbackDns enabled OkHttpClient.
 * 
 * Features:
 * - Direct multiplexing of concurrent video and audio connections via OkHttp
 * ConnectionPool.
 * - Zero SSL handshaking collisions on Android 4.4 (eliminates
 * HttpURLConnection bugs).
 * - Full Range request support (bytes=X-Y).
 * - Implements HttpDataSource for 100% ExoPlayer 2.17.1 compatibility.
 */
public class OkHttpMediaDataSource extends BaseDataSource implements HttpDataSource {

    private final OkHttpClient okHttpClient;
    private final String userAgent;
    private final Map<String, String> defaultRequestProperties = new HashMap<>();
    private final Map<String, String> requestProperties = new HashMap<>();

    private static final int MAX_ERROR_BODY_BYTES = 16 * 1024;

    private DataSpec dataSpec;
    private volatile Call activeCall;
    private Response response;
    private InputStream responseByteStream;
    private boolean opened;
    private boolean hasKnownContentLength;
    private long bytesToRead;
    private long bytesRead;

    public static class Factory implements HttpDataSource.Factory {
        private final OkHttpClient okHttpClient;
        private volatile String userAgent;
        private final Map<String, String> defaultRequestProperties = new HashMap<>();
        private TransferListener transferListener;

        public Factory(OkHttpClient okHttpClient, String userAgent) {
            this(okHttpClient, userAgent, null);
        }

        public Factory(OkHttpClient okHttpClient, String userAgent, Map<String, String> defaultRequestProperties) {
            this.okHttpClient = okHttpClient;
            this.userAgent = userAgent;
            if (defaultRequestProperties != null) {
                this.defaultRequestProperties.putAll(defaultRequestProperties);
            }
        }

        public Factory setUserAgent(String userAgent) {
            if (userAgent != null && !userAgent.trim().isEmpty()) {
                this.userAgent = userAgent;
            }
            return this;
        }

        public String getUserAgent() {
            return this.userAgent;
        }

        public Factory setTransferListener(TransferListener transferListener) {
            this.transferListener = transferListener;
            return this;
        }

        @Override
        public HttpDataSource.Factory setDefaultRequestProperties(Map<String, String> defaultRequestProperties) {
            synchronized (this.defaultRequestProperties) {
                this.defaultRequestProperties.clear();
                if (defaultRequestProperties != null) {
                    this.defaultRequestProperties.putAll(defaultRequestProperties);
                }
            }
            return this;
        }

        @Override
        public OkHttpMediaDataSource createDataSource() {
            Map<String, String> snapshot;
            synchronized (this.defaultRequestProperties) {
                snapshot = new HashMap<>(this.defaultRequestProperties);
            }
            OkHttpMediaDataSource dataSource = new OkHttpMediaDataSource(okHttpClient, userAgent,
                    snapshot);
            if (transferListener != null) {
                dataSource.addTransferListener(transferListener);
            }
            return dataSource;
        }
    }

    public OkHttpMediaDataSource(OkHttpClient okHttpClient, String userAgent,
            Map<String, String> defaultRequestProperties) {
        super(true); // isNetwork = true
        this.okHttpClient = okHttpClient;
        this.userAgent = userAgent;
        if (defaultRequestProperties != null) {
            this.defaultRequestProperties.putAll(defaultRequestProperties);
        }
    }

    @Override
    public long open(DataSpec dataSpec) throws HttpDataSourceException {
        if (dataSpec == null || dataSpec.uri == null) {
            throw new HttpDataSourceException(
                    "Missing URI for DataSpec",
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSourceException.TYPE_OPEN);
        }
        return openWithUrl(dataSpec.uri.toString(), dataSpec);
    }

    private static final java.util.concurrent.atomic.AtomicInteger REQUEST_SEQ =
            new java.util.concurrent.atomic.AtomicInteger(1);

    private static String applyGoogleVideoRangeQuery(String urlStr, long position, long length) {
        String cleaned = urlStr.replaceAll("([?&])range=[^&]*&?", "$1");
        if (cleaned.endsWith("?") || cleaned.endsWith("&")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        String rangeVal = position + "-"
                + (length != C.LENGTH_UNSET ? String.valueOf(position + length - 1) : "");
        String sep = cleaned.contains("?") ? "&" : "?";
        String result = cleaned + sep + "range=" + rangeVal;
        if (!result.contains("rn=")) {
            result += "&rn=" + REQUEST_SEQ.getAndIncrement();
        }
        return result;
    }

    long openWithUrl(String urlStr, DataSpec dataSpec) throws HttpDataSourceException {
        if (opened || response != null || responseByteStream != null || activeCall != null) {
            close();
        }
        this.dataSpec = dataSpec;
        this.bytesRead = 0;
        this.bytesToRead = 0;
        this.hasKnownContentLength = false;

        if (urlStr == null || urlStr.trim().isEmpty()) {
            throw new HttpDataSourceException(
                    "Empty URL for DataSpec",
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSourceException.TYPE_OPEN);
        }

        transferInitializing(dataSpec);

        boolean isGoogleVideoPlayback = urlStr.contains("googlevideo.com")
                && urlStr.contains("videoplayback");

        String finalUrl = urlStr;
        boolean hasRange = (dataSpec.position != 0 || dataSpec.length != C.LENGTH_UNSET);
        if (isGoogleVideoPlayback && hasRange) {
            finalUrl = applyGoogleVideoRangeQuery(urlStr, dataSpec.position, dataSpec.length);
        }

        Request.Builder requestBuilder;
        try {
            requestBuilder = new Request.Builder().url(finalUrl);
        } catch (IllegalArgumentException e) {
            throw new HttpDataSourceException(
                    new IOException("Malformed URL: " + finalUrl, e),
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSourceException.TYPE_OPEN);
        }
        requestBuilder.header("Accept-Encoding", "identity");
        String effectiveUserAgent = YouTubeApi.resolvePlaybackUserAgent(finalUrl, userAgent);
        if (effectiveUserAgent != null && !effectiveUserAgent.isEmpty()) {
            requestBuilder.header("User-Agent", effectiveUserAgent);
        }
        boolean isTvHtml5Url = finalUrl != null
                && (finalUrl.contains("c=TVHTML5") || finalUrl.contains("/c/TVHTML5/"));
        boolean isNativeOrHlsUrl = finalUrl != null && (finalUrl.contains("c=ANDROID_VR") || finalUrl.contains("/c/ANDROID_VR/")
                || finalUrl.contains("c=ANDROID") || finalUrl.contains("/c/ANDROID/")
                || finalUrl.contains("c=VISIONOS") || finalUrl.contains("/c/VISIONOS/")
                || finalUrl.contains("c=IOS_PRODUCER") || finalUrl.contains("/c/IOS_PRODUCER/")
                || finalUrl.contains("c=IOS") || finalUrl.contains("/c/IOS/")
                || finalUrl.contains("/manifest/hls_")
                || finalUrl.contains("manifest.googlevideo.com")
                || finalUrl.contains("/seg.ts"));

        if (finalUrl != null && finalUrl.contains("googlevideo.com") && !isNativeOrHlsUrl) {
            requestBuilder.header("Origin", "https://www.youtube.com");
            requestBuilder.header("Referer", isTvHtml5Url ? "https://www.youtube.com/tv" : "https://www.youtube.com/");
        }

        synchronized (defaultRequestProperties) {
            for (Map.Entry<String, String> entry : defaultRequestProperties.entrySet()) {
                requestBuilder.header(entry.getKey(), entry.getValue());
            }
        }

        synchronized (requestProperties) {
            for (Map.Entry<String, String> entry : requestProperties.entrySet()) {
                requestBuilder.header(entry.getKey(), entry.getValue());
            }
        }

        if (!isGoogleVideoPlayback && hasRange) {
            String rangeRequest = "bytes=" + dataSpec.position + "-";
            if (dataSpec.length != C.LENGTH_UNSET) {
                rangeRequest += (dataSpec.position + dataSpec.length - 1);
            }
            requestBuilder.header("Range", rangeRequest);
        }

        Call call = okHttpClient.newCall(requestBuilder.build());
        this.activeCall = call;
        try {
            response = call.execute();
            int responseCode = response.code();

            if (!response.isSuccessful()) {
                Map<String, List<String>> headers = response.headers().toMultimap();
                String responseMessage = response.message();
                byte[] responseBody = readLimitedErrorBody(response.body());
                close();
                throw new HttpDataSource.InvalidResponseCodeException(
                        responseCode,
                        responseMessage,
                        null,
                        headers,
                        dataSpec,
                        responseBody);
            }

            ResponseBody body = response.body();
            if (body == null) {
                close();
                throw new HttpDataSourceException(
                        "Response body is null for " + dataSpec.uri,
                        dataSpec,
                        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                        HttpDataSourceException.TYPE_OPEN);
            }
            responseByteStream = body.byteStream();

            long contentLength = body.contentLength();
            if (!isGoogleVideoPlayback && responseCode == 200 && dataSpec.position > 0) {
                skipFully(responseByteStream, dataSpec.position, dataSpec);
                if (contentLength >= 0) {
                    contentLength = Math.max(0L, contentLength - dataSpec.position);
                }
            }
            hasKnownContentLength = (contentLength >= 0);
            if (dataSpec.length != C.LENGTH_UNSET) {
                bytesToRead = hasKnownContentLength
                        ? Math.min(dataSpec.length, contentLength)
                        : dataSpec.length;
            } else {
                bytesToRead = hasKnownContentLength ? contentLength : C.LENGTH_UNSET;
            }

            opened = true;
            transferStarted(dataSpec);

            return bytesToRead;
        } catch (HttpDataSourceException e) {
            close();
            throw e;
        } catch (IOException e) {
            close();
            throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
        }
    }

    private static byte[] readLimitedErrorBody(@Nullable ResponseBody body) {
        if (body == null) {
            return new byte[0];
        }
        try (InputStream is = body.byteStream();
             java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[2048];
            int remaining = MAX_ERROR_BODY_BYTES;
            int n;
            while (remaining > 0 && (n = is.read(buf, 0, Math.min(buf.length, remaining))) != -1) {
                bos.write(buf, 0, n);
                remaining -= n;
            }
            return bos.toByteArray();
        } catch (IOException ignored) {
            return new byte[0];
        }
    }

    private static void skipFully(InputStream stream, long bytesToSkip, DataSpec dataSpec)
            throws HttpDataSourceException {
        byte[] skipBuffer = new byte[4096];
        long remaining = bytesToSkip;
        try {
            while (remaining > 0) {
                int toRead = (int) Math.min(remaining, skipBuffer.length);
                int read = stream.read(skipBuffer, 0, toRead);
                if (read == -1) {
                    throw new HttpDataSourceException(
                            new EOFException("Premature EOF while skipping " + bytesToSkip + " bytes"),
                            dataSpec,
                            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                            HttpDataSourceException.TYPE_OPEN);
                }
                remaining -= read;
            }
        } catch (HttpDataSourceException e) {
            throw e;
        } catch (IOException e) {
            throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_OPEN);
        }
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws HttpDataSourceException {
        if (length == 0) {
            return 0;
        }
        if (!opened || responseByteStream == null) {
            throw new HttpDataSourceException(
                    "Stream not open for " + (dataSpec != null ? dataSpec.uri : "null"),
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSourceException.TYPE_READ);
        }
        if (bytesToRead != C.LENGTH_UNSET && bytesToRead == bytesRead) {
            return C.RESULT_END_OF_INPUT;
        }

        int bytesToReadNow = length;
        if (bytesToRead != C.LENGTH_UNSET) {
            bytesToReadNow = (int) Math.min(length, bytesToRead - bytesRead);
        }

        int read;
        try {
            read = responseByteStream.read(buffer, offset, bytesToReadNow);
        } catch (IOException e) {
            throw HttpDataSourceException.createForIOException(e, dataSpec, HttpDataSourceException.TYPE_READ);
        }

        if (read == -1) {
            if (hasKnownContentLength && dataSpec.length != C.LENGTH_UNSET
                    && bytesToRead != C.LENGTH_UNSET && bytesToRead != bytesRead) {
                throw new HttpDataSourceException(
                        new EOFException(),
                        dataSpec,
                        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                        HttpDataSourceException.TYPE_READ);
            }
            return C.RESULT_END_OF_INPUT;
        }

        bytesRead += read;
        bytesTransferred(read);
        return read;
    }

    @Nullable
    @Override
    public Uri getUri() {
        return response != null ? Uri.parse(response.request().url().toString())
                : (dataSpec != null ? dataSpec.uri : null);
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return response != null ? response.headers().toMultimap() : Collections.<String, List<String>>emptyMap();
    }

    @Override
    public void close() {
        Call callToCancel = activeCall;
        activeCall = null;
        if (callToCancel != null) {
            try {
                callToCancel.cancel();
            } catch (Throwable ignored) {
            }
        }
        if (opened) {
            opened = false;
            transferEnded();
        }
        if (responseByteStream != null) {
            try {
                responseByteStream.close();
            } catch (IOException ignored) {
            }
            responseByteStream = null;
        }
        if (response != null) {
            response.close();
            response = null;
        }
    }

    @Override
    public void setRequestProperty(String name, String value) {
        if (name != null && value != null) {
            synchronized (requestProperties) {
                requestProperties.put(name, value);
            }
        }
    }

    @Override
    public void clearRequestProperty(String name) {
        if (name != null) {
            synchronized (requestProperties) {
                requestProperties.remove(name);
            }
        }
    }

    @Override
    public void clearAllRequestProperties() {
        synchronized (requestProperties) {
            requestProperties.clear();
        }
    }

    @Override
    public int getResponseCode() {
        return response != null ? response.code() : -1;
    }
}
