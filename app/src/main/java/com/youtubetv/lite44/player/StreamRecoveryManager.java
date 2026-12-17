package com.youtubetv.lite44.player;

import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.network.YouTubeApi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Modular stream error classification, HTTP 403 client rotation planning, and diagnostic formatter
 * extracted from {@code PlayerActivity} for cleaner maintainability and direct unit testing.
 */
public final class StreamRecoveryManager {

    private StreamRecoveryManager() {
    }

    public static boolean isPlaybackCodecError(
            PlaybackException error, int errorCode, boolean codecErrObserved) {
        if (errorCode >= 2000 && errorCode < 4000) {
            return false;
        }
        if (errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED
                || errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                || errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                || errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED) {
            return true;
        }
        if (KitKatRenderersFactory.isDecoderOrCodecException(error)) {
            return true;
        }
        return codecErrObserved;
    }

    public static int findHttpResponseStatusCode(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 12) {
            if (current instanceof HttpDataSource.InvalidResponseCodeException) {
                return ((HttpDataSource.InvalidResponseCodeException) current).responseCode;
            }
            current = current.getCause();
            depth++;
        }
        return -1;
    }

    public static boolean hasHttpResponseStatusError(Throwable throwable) {
        return findHttpResponseStatusCode(throwable) > 0;
    }

    public static String detectClientTagFromUrl(String url) {
        if (url == null) return "UNK";
        if (url.contains("c=TVHTML5") || url.contains("/c/TVHTML5/")) return "TV";
        if (url.contains("c=IOS_PRODUCER") || url.contains("/c/IOS_PRODUCER/")) return "IOSP";
        if (url.contains("c=ANDROID_VR") || url.contains("/c/ANDROID_VR/")) return "VR";
        if (url.contains("c=ANDROID") || url.contains("/c/ANDROID/")) return "AND";
        if (url.contains("c=IOS") || url.contains("/c/IOS/")) return "IOS";
        if (url.contains("c=VISIONOS") || url.contains("/c/VISIONOS/")) return "VIS";
        if (!url.contains("googlevideo.com")) return "PROXY";
        return "WEB";
    }

    public static String formatDiagnosticReason(
            String qualityLabel,
            int errorCode,
            boolean isCodecError,
            String failedCodec,
            Throwable cause,
            String streamUrl) {
        String safeQuality = (qualityLabel != null && !qualityLabel.isEmpty()) ? qualityLabel : "AUTO";
        if (isCodecError) {
            String codecShort = (failedCodec != null && !failedCodec.isEmpty()) ? failedCodec : "codec";
            return safeQuality + ":" + codecShort + "/" + errorCode;
        }
        int httpStatus = findHttpResponseStatusCode(cause);
        if (httpStatus > 0) {
            String clientSuffix = (streamUrl != null && !streamUrl.isEmpty())
                    ? "[" + detectClientTagFromUrl(streamUrl) + "]"
                    : "";
            return safeQuality + ":HTTP" + httpStatus + "/" + errorCode + clientSuffix;
        }
        return safeQuality + ":" + classifyNonCodecErrorTag(errorCode) + "/" + errorCode;
    }

    public static String classifyNonCodecErrorTag(int errorCode) {
        if (errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                || errorCode == PlaybackException.ERROR_CODE_TIMEOUT) {
            return "timeout";
        }
        if (errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED) {
            return "net";
        }
        if (errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE) {
            return "range";
        }
        if (errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
            return "http";
        }
        if (errorCode >= 3000 && errorCode < 4000) {
            return "parse";
        }
        return (errorCode >= 2000 && errorCode < 3000) ? "io" : "err";
    }

    public static List<String> buildRemaining403RecoveryClients(
            String failedClientRaw,
            Collection<String> alreadyTriedRaw) {
        Set<String> excluded = new HashSet<>();
        String failed = YouTubeApi.normalizeClientName(failedClientRaw);
        if (!failed.isEmpty()) {
            excluded.add(failed);
        }
        if (alreadyTriedRaw != null) {
            for (String item : alreadyTriedRaw) {
                String norm = YouTubeApi.normalizeClientName(item);
                if (!norm.isEmpty()) {
                    excluded.add(norm);
                }
            }
        }
        List<String> queue = new ArrayList<>();
        String[] candidates = {
                YouTubeApi.IOS_PRODUCER_CLIENT_NAME,
                YouTubeApi.VISIONOS_CLIENT_NAME,
                YouTubeApi.ANDROID_VR_CLIENT_NAME,
                YouTubeApi.IOS_CLIENT_NAME
        };
        for (String c : candidates) {
            if (!excluded.contains(c)) {
                queue.add(c);
            }
        }
        if (!excluded.contains("PIPED")) {
            queue.add("PIPED");
        }
        return queue;
    }

    public static boolean hasMatchingResolutionOption(
            List<StreamOption> options,
            String targetQualityLabel,
            boolean requireH264) {
        if (options == null || options.isEmpty()) {
            return false;
        }
        if (targetQualityLabel == null || targetQualityLabel.trim().isEmpty()
                || "AUTO".equalsIgnoreCase(targetQualityLabel.trim())) {
            return true;
        }
        int targetHeight = YouTubeApi.extractResolutionHeight(targetQualityLabel);
        if (targetHeight <= 0) {
            return true;
        }
        for (StreamOption opt : options) {
            if (opt == null || opt.isLive()) {
                continue;
            }
            if (requireH264 && !opt.isH264()) {
                continue;
            }
            int optHeight = opt.getHeight() > 0
                    ? opt.getHeight()
                    : YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
            if (optHeight == targetHeight) {
                return true;
            }
        }
        return false;
    }

    public static int getMaxStreamHeight(List<StreamOption> options) {
        int maxH = 0;
        if (options == null) {
            return 0;
        }
        for (StreamOption opt : options) {
            if (opt == null) continue;
            int h = opt.getHeight() > 0
                    ? opt.getHeight()
                    : YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
            if (h > maxH) {
                maxH = h;
            }
        }
        return maxH;
    }

    public static String detectEffectiveClientName(
            StreamOption opt,
            String fallbackHlsUrl,
            String apiSourceClient,
            boolean bypassHls) {
        if (opt != null) {
            if (!bypassHls && opt.getItag() != 18 && opt.getItag() != 36) {
                String hls = (opt.getHlsUrl() != null && !opt.getHlsUrl().trim().isEmpty())
                        ? opt.getHlsUrl() : fallbackHlsUrl;
                if (hls != null && !hls.trim().isEmpty()) {
                    String hlsTag = detectClientTagFromUrl(hls);
                    if (!"UNK".equals(hlsTag) && !"WEB".equals(hlsTag)) {
                        return YouTubeApi.normalizeClientName(hlsTag);
                    }
                }
            }
            String urlTag = detectClientTagFromUrl(opt.getVideoUrl());
            if (!"UNK".equals(urlTag) && !"WEB".equals(urlTag)) {
                return YouTubeApi.normalizeClientName(urlTag);
            }
        }
        String normSource = YouTubeApi.normalizeClientName(apiSourceClient);
        return !normSource.isEmpty() ? normSource : "UNKNOWN";
    }

    public static String joinDiagnosticsLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        return sb.toString();
    }
}
