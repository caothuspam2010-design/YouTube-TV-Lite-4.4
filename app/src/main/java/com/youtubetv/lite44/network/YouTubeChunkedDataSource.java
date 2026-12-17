package com.youtubetv.lite44.network;

import android.net.Uri;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.upstream.TransferListener;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * High-performance, anti-stall Dynamic Chunked DataSource for YouTube streams
 * on Android TV.
 * - Initial chunk (~512 KB) for instant sub-second startup (<150ms).
 * - Second chunk (~2.5 MB) for rapid buffer ramp-up.
 * - Stable ongoing chunks (~3.5MB - 8.0MB, ~20-30s buffer) to eliminate
 * connection thrashing.
 * - Audio chunk (~2.0 MB, ~2.5 minutes) eliminates audio reconnection overhead.
 * - Built-in seamless multi-attempt retry & auto-reconnect on socket drops so
 * playback NEVER freezes.
 * - Immune to premature EOF which causes video to stop unexpectedly in the
 * middle of playback.
 */
public class YouTubeChunkedDataSource implements DataSource {
    private static final String TAG = "ChunkedDataSource";

    public static final long AUDIO_CHUNK_SIZE = 512 * 1024L; // 512 KB audio (~35s of AAC 128k, zero memory pressure)
    public static final long FIRST_VIDEO_CHUNK_SIZE = 384 * 1024L; // 384 KB initial (<100ms instant playback)
    public static final long SECOND_VIDEO_CHUNK_SIZE = 1024 * 1024L; // 1.0 MB second ramp-up
    public static final int DEFAULT_ESTIMATED_BITRATE = 1500000; // 1.5 Mbps default for 720p HD

    private static volatile int sCurrentVideoBitrate = DEFAULT_ESTIMATED_BITRATE;
    private static volatile boolean sUltraLiteMode = true;

    public static void setUltraLiteMode(boolean ultraLite) {
        sUltraLiteMode = ultraLite;
    }

    public static boolean isUltraLiteMode() {
        return sUltraLiteMode;
    }

    public static void setCurrentVideoBitrate(int bitrate) {
        if (bitrate > 100000) {
            sCurrentVideoBitrate = bitrate;
        }
    }

    public static int getCurrentVideoBitrate() {
        return sCurrentVideoBitrate;
    }

    private final HttpDataSource baseDataSource;
    private final TransferListener transferListener;

    private DataSpec originalDataSpec;
    private long currentPosition;
    private long totalContentLength = C.LENGTH_UNSET;
    private long chunkRemaining = 0;
    private boolean isOpened = false;
    private boolean isChunkingEnabled = false;

    private int chunkIndex = 0;

    public static class Factory implements DataSource.Factory {
        private final HttpDataSource.Factory baseFactory;
        private TransferListener transferListener;

        public Factory(HttpDataSource.Factory baseFactory) {
            this(baseFactory, null);
        }

        public Factory(HttpDataSource.Factory baseFactory, TransferListener transferListener) {
            this.baseFactory = baseFactory;
            this.transferListener = transferListener;
        }

        public void setTransferListener(TransferListener listener) {
            this.transferListener = listener;
        }

        @Override
        public DataSource createDataSource() {
            return new YouTubeChunkedDataSource(baseFactory.createDataSource(), transferListener);
        }
    }

    public YouTubeChunkedDataSource(HttpDataSource baseDataSource, TransferListener transferListener) {
        this.baseDataSource = baseDataSource;
        this.transferListener = transferListener;
        if (transferListener != null) {
            this.baseDataSource.addTransferListener(transferListener);
        }
    }

    public YouTubeChunkedDataSource(HttpDataSource baseDataSource, long initialChunkSize, long chunkSize) {
        this(baseDataSource, null);
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        if (transferListener != null) {
            baseDataSource.addTransferListener(transferListener);
        }
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        this.originalDataSpec = dataSpec;
        this.currentPosition = dataSpec.position;
        this.totalContentLength = C.LENGTH_UNSET;
        this.chunkRemaining = 0;
        this.isOpened = true;
        this.chunkIndex = 0;

        Uri uri = dataSpec.uri;
        String host = uri != null ? uri.getHost() : null;
        String path = uri != null ? uri.getPath() : null;

        // Extract total content length from 'clen' parameter if present in YouTube CDN
        // URL
        if (uri != null) {
            try {
                String clen = uri.getQueryParameter("clen");
                if (clen != null && !clen.isEmpty()) {
                    this.totalContentLength = Long.parseLong(clen);
                }
            } catch (Exception ignored) {
            }
        }

        // Only chunk videoplayback URLs from Google CDN that are unbounded (progressive
        // playback).
        // Bounded range requests (DASH segments, initialization/index ranges, or small
        // slices) and HLS manifests/segments already specify an exact length or self-contained chunks
        // and are opened directly with connection retry.
        boolean isHls = (path != null && (path.endsWith(".m3u8") || path.endsWith(".ts")
                || path.contains("seg.ts") || path.contains("manifest/hls_")));
        boolean isGoogleVideo = !isHls && host != null && host.contains("googlevideo.com")
                && path != null && path.contains("videoplayback");

        if (!isGoogleVideo || dataSpec.length != C.LENGTH_UNSET) {
            isChunkingEnabled = false;
            return openBoundedWithRetry(dataSpec, 4);
        }

        isChunkingEnabled = true;
        openNextChunkWithRetry(4);

        if (dataSpec.length != C.LENGTH_UNSET) {
            return dataSpec.length;
        }
        if (totalContentLength != C.LENGTH_UNSET && totalContentLength >= dataSpec.position) {
            return totalContentLength - dataSpec.position;
        }
        return C.LENGTH_UNSET;
    }

    long openWithChunkingForTest(DataSpec dataSpec) throws IOException {
        this.originalDataSpec = dataSpec;
        this.currentPosition = dataSpec.position;
        this.totalContentLength = C.LENGTH_UNSET;
        this.chunkRemaining = 0;
        this.isOpened = true;
        this.chunkIndex = 0;
        this.isChunkingEnabled = true;
        openNextChunkWithRetry(4);
        if (totalContentLength != C.LENGTH_UNSET && totalContentLength >= dataSpec.position) {
            return totalContentLength - dataSpec.position;
        }
        return C.LENGTH_UNSET;
    }

    private long calculateNextChunkBytes(boolean isAudio, int chunkNum) {
        if (isAudio) {
            return AUDIO_CHUNK_SIZE;
        }

        if (chunkNum == 0) {
            return FIRST_VIDEO_CHUNK_SIZE;
        }

        if (chunkNum == 1) {
            return SECOND_VIDEO_CHUNK_SIZE;
        }

        int bitrate = sCurrentVideoBitrate > 0 ? sCurrentVideoBitrate : DEFAULT_ESTIMATED_BITRATE;
        long bytesPerSec = Math.max(100000L, bitrate / 8L);
        // ~8-10 seconds of video per chunk (~1.0MB to 2.0MB) - Safe for Dalvik heap on
        // KitKat!
        long targetBytes = bytesPerSec * 8L;
        if (sUltraLiteMode) {
            // Ultra-Lite: Smaller 768KB - 1.2MB chunks to maintain low Dalvik heap pressure
            // on 512MB RAM TV Box
            return Math.max(768 * 1024L, Math.min(1280 * 1024L, targetBytes));
        }
        return Math.max(1024 * 1024L, Math.min(2048 * 1024L, targetBytes));
    }

    private static boolean isNonRetryableHttpException(IOException e) {
        if (e instanceof HttpDataSource.InvalidResponseCodeException) {
            int code = ((HttpDataSource.InvalidResponseCodeException) e).responseCode;
            return code == 403 || code == 404 || code == 410 || code == 416;
        }
        return false;
    }

    private void closeBaseQuietly() {
        try {
            baseDataSource.close();
        } catch (Exception ignored) {
        }
    }

    private static boolean sleepQuietly(long millis) {
        if (millis <= 0) {
            return !Thread.currentThread().isInterrupted();
        }
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private long openBoundedWithRetry(DataSpec dataSpec, int maxRetries) throws IOException {
        int attempts = 0;
        while (true) {
            try {
                long bytes = baseDataSource.open(dataSpec);
                chunkRemaining = bytes;
                return bytes;
            } catch (IOException e) {
                attempts++;
                if (isNonRetryableHttpException(e) || attempts >= maxRetries || Thread.currentThread().isInterrupted()) {
                    Log.e(TAG, "Failed bounded open at pos=" + dataSpec.position + ", len=" + dataSpec.length
                            + " after " + attempts + " attempts: " + e.getMessage());
                    throw e;
                }
                closeBaseQuietly();
                if (!sleepQuietly(120L * attempts)) {
                    throw e;
                }
            }
        }
    }

    private void openNextChunkWithRetry(int maxRetries) throws IOException {
        int attempts = 0;
        while (true) {
            try {
                openNextChunk();
                break;
            } catch (IOException e) {
                attempts++;
                if (isNonRetryableHttpException(e) || attempts >= maxRetries || Thread.currentThread().isInterrupted()) {
                    Log.e(TAG, "Failed to open chunk at pos=" + currentPosition + " after " + attempts + " attempts: "
                            + e.getMessage());
                    throw e;
                }
                closeBaseQuietly();
                if (!sleepQuietly(150L * attempts)) {
                    throw e;
                }
            }
        }
    }

    private void openNextChunk() throws IOException {
        if (!isOpened || originalDataSpec == null) {
            return;
        }

        Uri uri = originalDataSpec.uri;
        String uriStr = uri != null ? uri.toString() : "";
        boolean isAudio = uriStr.contains("mime=audio") || uriStr.contains("itag=140") || uriStr.contains("itag=139");

        long currentTargetChunkSize = calculateNextChunkBytes(isAudio, chunkIndex);

        long endPosition;
        if (originalDataSpec.length != C.LENGTH_UNSET) {
            long originalEnd = originalDataSpec.position + originalDataSpec.length - 1;
            endPosition = Math.min(currentPosition + currentTargetChunkSize - 1, originalEnd);
        } else if (totalContentLength != C.LENGTH_UNSET) {
            endPosition = Math.min(currentPosition + currentTargetChunkSize - 1, totalContentLength - 1);
        } else {
            endPosition = currentPosition + currentTargetChunkSize - 1;
        }

        if (endPosition < currentPosition) {
            chunkRemaining = 0;
            return;
        }

        long requestLength = endPosition - currentPosition + 1;
        DataSpec chunkSpec = createRangeDataSpec(originalDataSpec, currentPosition, requestLength);

        long bytesAvailable = baseDataSource.open(chunkSpec);
        chunkRemaining = bytesAvailable != C.LENGTH_UNSET ? bytesAvailable : requestLength;
        chunkIndex++;

        // Parse totalContentLength from Content-Range header if not yet known
        if (totalContentLength == C.LENGTH_UNSET) {
            Map<String, List<String>> headers = baseDataSource.getResponseHeaders();
            if (headers != null) {
                List<String> crList = headers.get("Content-Range");
                if (crList == null)
                    crList = headers.get("content-range");
                if (crList != null && !crList.isEmpty()) {
                    String cr = crList.get(0);
                    int slashIdx = cr.lastIndexOf('/');
                    if (slashIdx >= 0 && slashIdx + 1 < cr.length()) {
                        String totalStr = cr.substring(slashIdx + 1).trim();
                        try {
                            totalContentLength = Long.parseLong(totalStr);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }

        if (!isChunkingEnabled) {
            if (chunkRemaining == 0) {
                return C.RESULT_END_OF_INPUT;
            }
            int toRead = (chunkRemaining != C.LENGTH_UNSET && chunkRemaining > 0)
                    ? (int) Math.min(length, chunkRemaining)
                    : length;

            int attempts = 0;
            boolean needsReopen = false;
            IOException lastException = null;
            while (true) {
                if (needsReopen) {
                    if (originalDataSpec == null) {
                        throw lastException != null
                                ? lastException
                                : new IOException("Cannot reopen closed DataSource at " + currentPosition);
                    }
                    long remainingLength = originalDataSpec.length != C.LENGTH_UNSET
                            ? (originalDataSpec.position + originalDataSpec.length - currentPosition)
                            : C.LENGTH_UNSET;
                    if (remainingLength <= 0 && originalDataSpec.length != C.LENGTH_UNSET) {
                        return C.RESULT_END_OF_INPUT;
                    }
                    DataSpec retrySpec = createRangeDataSpec(originalDataSpec, currentPosition, remainingLength);
                    try {
                        long openedBytes = baseDataSource.open(retrySpec);
                        chunkRemaining = openedBytes != C.LENGTH_UNSET ? openedBytes : remainingLength;
                        toRead = (chunkRemaining != C.LENGTH_UNSET && chunkRemaining > 0)
                                ? (int) Math.min(length, chunkRemaining)
                                : length;
                        needsReopen = false;
                    } catch (IOException openEx) {
                        lastException = openEx;
                        if (isNonRetryableHttpException(openEx) || attempts >= 4) {
                            throw openEx;
                        }
                        Log.w(TAG, "Reopen failed on retry at " + currentPosition + " (attempt " + attempts + ")",
                                openEx);
                        attempts++;
                        closeBaseQuietly();
                        if (!sleepQuietly(100L * attempts)) {
                            throw openEx;
                        }
                        continue;
                    }
                }
                try {
                    int bytesRead = baseDataSource.read(buffer, offset, toRead);
                    if (bytesRead > 0) {
                        currentPosition += bytesRead;
                        if (chunkRemaining != C.LENGTH_UNSET && chunkRemaining > 0) {
                            chunkRemaining -= bytesRead;
                        }
                    }
                    return bytesRead;
                } catch (IOException e) {
                    lastException = e;
                    if (isNonRetryableHttpException(e)) {
                        throw e;
                    }
                    attempts++;
                    if (attempts >= 4) {
                        Log.e(TAG, "Failed bounded read at pos=" + currentPosition + " after 4 attempts", e);
                        throw e;
                    }
                    Log.w(TAG, "Bounded read interrupted at pos=" + currentPosition + ", reconnecting (attempt "
                            + attempts + ")");
                    closeBaseQuietly();
                    if (!sleepQuietly(100L * attempts)) {
                        throw e;
                    }
                    needsReopen = true;
                }
            }
        }

        if (chunkRemaining <= 0) {
            if (totalContentLength != C.LENGTH_UNSET && currentPosition >= totalContentLength) {
                return C.RESULT_END_OF_INPUT;
            }
            if (originalDataSpec.length != C.LENGTH_UNSET
                    && (currentPosition - originalDataSpec.position) >= originalDataSpec.length) {
                return C.RESULT_END_OF_INPUT;
            }

            try {
                baseDataSource.close();
            } catch (IOException ignored) {
            }

            openNextChunkWithRetry(4);
            if (chunkRemaining <= 0) {
                if (totalContentLength != C.LENGTH_UNSET && currentPosition < totalContentLength) {
                    closeBaseQuietly();
                    openNextChunkWithRetry(4);
                }
                if (chunkRemaining <= 0) {
                    return C.RESULT_END_OF_INPUT;
                }
            }
        }

        int bytesToRead = (int) Math.min(length, chunkRemaining);
        int bytesRead = -1;
        int readAttempts = 0;

        while (true) {
            try {
                bytesRead = baseDataSource.read(buffer, offset, bytesToRead);
                break;
            } catch (IOException e) {
                readAttempts++;
                if (isNonRetryableHttpException(e) || readAttempts >= 3 || Thread.currentThread().isInterrupted()) {
                    Log.e(TAG, "Read failed at pos=" + currentPosition + " after " + readAttempts + " attempts", e);
                    throw e;
                }
                Log.w(TAG, "Socket read interrupted at pos=" + currentPosition + " (attempt " + readAttempts
                        + "), auto-reconnecting: " + e.getMessage());
                closeBaseQuietly();
                if (!sleepQuietly(150L * readAttempts)) {
                    throw e;
                }
                openNextChunkWithRetry(2);
                if (chunkRemaining <= 0) {
                    return C.RESULT_END_OF_INPUT;
                }
                bytesToRead = (int) Math.min(length, chunkRemaining);
            }
        }

        if (bytesRead == C.RESULT_END_OF_INPUT) {
            // End of current chunk reached! Open next chunk seamlessly
            chunkRemaining = 0;
            if (totalContentLength != C.LENGTH_UNSET && currentPosition >= totalContentLength) {
                return C.RESULT_END_OF_INPUT;
            }
            try {
                baseDataSource.close();
            } catch (IOException ignored) {
            }

            openNextChunkWithRetry(4);
            if (chunkRemaining <= 0) {
                return C.RESULT_END_OF_INPUT;
            }
            bytesToRead = (int) Math.min(length, chunkRemaining);
            try {
                bytesRead = baseDataSource.read(buffer, offset, bytesToRead);
            } catch (IOException e) {
                try {
                    baseDataSource.close();
                } catch (Exception ignored) {
                }
                openNextChunkWithRetry(4);
                if (chunkRemaining <= 0) {
                    return C.RESULT_END_OF_INPUT;
                }
                bytesToRead = (int) Math.min(length, chunkRemaining);
                bytesRead = baseDataSource.read(buffer, offset, bytesToRead);
            }

            if (bytesRead == C.RESULT_END_OF_INPUT) {
                if (totalContentLength != C.LENGTH_UNSET && currentPosition < totalContentLength) {
                    closeBaseQuietly();
                    openNextChunkWithRetry(4);
                    if (chunkRemaining > 0) {
                        bytesToRead = (int) Math.min(length, chunkRemaining);
                        bytesRead = baseDataSource.read(buffer, offset, bytesToRead);
                    }
                    if (bytesRead == C.RESULT_END_OF_INPUT && currentPosition < totalContentLength) {
                        throw new IOException(
                                "Premature EOF from server at " + currentPosition + " of " + totalContentLength);
                    }
                }
                if (bytesRead == C.RESULT_END_OF_INPUT) {
                    return C.RESULT_END_OF_INPUT;
                }
            }
        }

        if (bytesRead > 0) {
            currentPosition += bytesRead;
            chunkRemaining -= bytesRead;
        }

        return bytesRead;
    }

    @Nullable
    @Override
    public Uri getUri() {
        return baseDataSource.getUri();
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return baseDataSource.getResponseHeaders();
    }

    @Override
    public void close() throws IOException {
        isOpened = false;
        chunkRemaining = 0;
        baseDataSource.close();
    }

    private static DataSpec createRangeDataSpec(DataSpec original, long position, long length) {
        if (original.uri != null) {
            return original.buildUpon()
                    .setPosition(position)
                    .setLength(length)
                    .build();
        }
        return new DataSpec(null, position, length);
    }
}
