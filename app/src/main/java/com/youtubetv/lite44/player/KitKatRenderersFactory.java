package com.youtubetv.lite44.player;

import android.content.Context;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.Renderer;
import com.google.android.exoplayer2.RendererCapabilities;
import com.google.android.exoplayer2.decoder.DecoderReuseEvaluation;
import com.google.android.exoplayer2.mediacodec.DefaultMediaCodecAdapterFactory;
import com.google.android.exoplayer2.mediacodec.MediaCodecAdapter;
import com.google.android.exoplayer2.mediacodec.MediaCodecInfo;
import com.google.android.exoplayer2.mediacodec.MediaCodecSelector;
import com.google.android.exoplayer2.mediacodec.MediaCodecUtil;
import com.google.android.exoplayer2.util.MediaFormatUtil;
import com.google.android.exoplayer2.util.MimeTypes;
import com.google.android.exoplayer2.video.MediaCodecVideoRenderer;
import com.google.android.exoplayer2.video.VideoRendererEventListener;

import android.media.MediaCodec;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Custom RenderersFactory tuned for Android TV 4.4 KitKat (API 19-20) hardware MediaCodec.
 *
 * <p>Solves four KitKat 4.4 bottlenecks that cause 480p/720p/1080p streams to fail and drop to 360p:
 * <ol>
 *   <li>ExoPlayer API &lt; 21 {@code maxH264DecodableFrameSize()} falling back to 480x360 when OMX drivers
 *       omit full {@code CodecProfileLevel} arrays, triggering {@code legacyFrameSize} rejection.</li>
 *   <li>{@code getDecoderInfosSortedByFormatSupport()} demoting hardware {@code OMX.*} VPU decoders below
 *       CPU software {@code OMX.google.h264.decoder} when HW OMX under-reports Main@L3.1 / High@L4.0.</li>
 *   <li>Unconditional {@code max-width}, {@code max-height}, oversized {@code max-input-size}, and API 24+
 *       {@code color-*} / {@code hdr-static-info} keys crashing {@code MediaCodec.configure()} on KitKat OMX.</li>
 *   <li>Single-shot {@code MediaCodec.configure()} giving up on a hardware decoder before retrying with a
 *       strict minimal KitKat {@link MediaFormat}.</li>
 * </ol>
 */
public class KitKatRenderersFactory extends DefaultRenderersFactory {

    private static final String TAG = "KitKatRenderers";

    public static final int MAX_KITKAT_VIDEO_WIDTH = 1920;
    public static final int MAX_KITKAT_VIDEO_HEIGHT = 1088;
    public static final int MAX_KITKAT_INPUT_BUFFER_BYTES = 1024 * 1024;
    public static final int MAX_KITKAT_720P_INPUT_BUFFER_BYTES = 512 * 1024;
    private static final int RETRY_CONFIGURE_DELAY_MS = 40;

    private final MediaCodecAdapter.Factory safeCodecAdapterFactory;
    private final Set<String> blacklistedVideoCodecs = Collections.synchronizedSet(new HashSet<>());
    private volatile boolean minimalMediaFormatMode = false;
    private volatile boolean preferSoftwareVideoDecoder = false;
    private volatile String lastAttemptedVideoCodecName;
    private volatile String lastInitializedVideoCodecName;
    private volatile String lastCodecErrorSummary;
    private final AtomicBoolean videoCodecErrorObserved = new AtomicBoolean(false);

    public KitKatRenderersFactory(Context context) {
        super(context);
        this.safeCodecAdapterFactory = new KitKatSafeMediaCodecAdapterFactory(
                this, new DefaultMediaCodecAdapterFactory());
        setMediaCodecSelector(new KitKatMediaCodecSelector(this));
    }

    public void setMinimalMediaFormatMode(boolean minimalMediaFormatMode) {
        this.minimalMediaFormatMode = minimalMediaFormatMode;
    }

    public boolean isMinimalMediaFormatMode() {
        return minimalMediaFormatMode;
    }

    public void setPreferSoftwareVideoDecoder(boolean preferSoftwareVideoDecoder) {
        this.preferSoftwareVideoDecoder = preferSoftwareVideoDecoder;
    }

    public boolean isPreferSoftwareVideoDecoder() {
        return preferSoftwareVideoDecoder;
    }

    public void setBlacklistedVideoCodecs(Collection<String> codecNames) {
        synchronized (blacklistedVideoCodecs) {
            blacklistedVideoCodecs.clear();
            if (codecNames != null) {
                for (String name : codecNames) {
                    if (name != null && !name.trim().isEmpty()) {
                        blacklistedVideoCodecs.add(name.trim().toLowerCase(Locale.US));
                    }
                }
            }
        }
    }

    public Set<String> getBlacklistedVideoCodecs() {
        synchronized (blacklistedVideoCodecs) {
            return new HashSet<>(blacklistedVideoCodecs);
        }
    }

    public void resetAttemptDiagnostics() {
        lastAttemptedVideoCodecName = null;
        lastInitializedVideoCodecName = null;
        lastCodecErrorSummary = null;
        videoCodecErrorObserved.set(false);
    }

    public String getLastVideoCodecName() {
        String initialized = lastInitializedVideoCodecName;
        return (initialized != null && !initialized.isEmpty()) ? initialized : lastAttemptedVideoCodecName;
    }

    public boolean isLastAttemptSoftwareDecoder() {
        return isSoftwareDecoderName(getLastVideoCodecName());
    }

    public String getLastCodecErrorSummary() {
        return lastCodecErrorSummary;
    }

    public boolean consumeVideoCodecErrorObserved() {
        return videoCodecErrorObserved.getAndSet(false);
    }

    void recordVideoCodecAttempt(String codecName) {
        if (codecName != null && !codecName.isEmpty()) {
            this.lastAttemptedVideoCodecName = codecName;
        }
    }

    void recordVideoCodecInitialized(String codecName) {
        if (codecName != null && !codecName.isEmpty()) {
            this.lastInitializedVideoCodecName = codecName;
            this.lastAttemptedVideoCodecName = codecName;
        }
        this.videoCodecErrorObserved.set(false);
        this.lastCodecErrorSummary = null;
    }

    void recordVideoCodecError(String codecName, Throwable error) {
        this.videoCodecErrorObserved.set(true);
        String activeName = (codecName != null && !codecName.isEmpty()) ? codecName : getLastVideoCodecName();
        String errType = error != null ? error.getClass().getSimpleName() : "Error";
        String msg = (error != null && error.getMessage() != null) ? error.getMessage().trim() : "";
        if (msg.length() > 80) {
            msg = msg.substring(0, 80);
        }
        String summary = (activeName != null ? activeName : "unknown")
                + " [" + errType + (msg.isEmpty() ? "" : ": " + msg) + "]";
        this.lastCodecErrorSummary = summary;
    }

    /**
     * Identifies whether a playback failure originates from MediaCodec / OMX initialization or frame decoding
     * (including KitKat post-{@code start()} {@link IllegalStateException} failures reported under
     * {@code ERROR_CODE_UNSPECIFIED}).
     */
    public static boolean isDecoderOrCodecException(Throwable error) {
        Throwable cursor = error;
        int depth = 0;
        while (cursor != null && depth < 12) {
            if (cursor instanceof MediaCodec.CryptoException) {
                return true;
            }
            if (cursor instanceof IllegalStateException) {
                String msg = cursor.getMessage();
                if (msg != null) {
                    String lower = msg.toLowerCase(Locale.US);
                    if (lower.contains("mediacodec")
                            || lower.contains("omx.")
                            || lower.contains("codec")
                            || lower.contains("decoder")) {
                        return true;
                    }
                }
                StackTraceElement[] stack = cursor.getStackTrace();
                if (stack != null) {
                    for (StackTraceElement elem : stack) {
                        String cn = elem.getClassName();
                        if (cn.contains("MediaCodec")
                                || cn.contains("MediaCodecVideoRenderer")
                                || cn.contains("MediaCodecRenderer")) {
                            return true;
                        }
                    }
                }
            }
            String className = cursor.getClass().getName();
            if (className.contains("DecoderInitializationException")
                    || className.contains("MediaCodecDecoderException")
                    || className.contains("CodecException")
                    || className.contains("DecoderQueryException")) {
                return true;
            }
            String msg = cursor.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.US);
                if (lower.contains("mediacodec")
                        || lower.contains("omx.")
                        || lower.contains("decoder init failed")
                        || lower.contains("dequeueinputbuffer")
                        || lower.contains("dequeueoutputbuffer")
                        || lower.contains("queueinputbuffer")
                        || lower.contains("configure failed")) {
                    return true;
                }
            }
            cursor = cursor.getCause();
            depth++;
        }
        return false;
    }

    @Override
    protected MediaCodecAdapter.Factory getCodecAdapterFactory() {
        return safeCodecAdapterFactory;
    }

    @Override
    protected void buildVideoRenderers(
            Context context,
            int extensionRendererMode,
            MediaCodecSelector mediaCodecSelector,
            boolean enableDecoderFallback,
            Handler eventHandler,
            VideoRendererEventListener eventListener,
            long allowedVideoJoiningTimeMs,
            ArrayList<Renderer> out) {
        out.add(new KitKatMediaCodecVideoRenderer(
                this,
                context,
                getCodecAdapterFactory(),
                mediaCodecSelector,
                allowedVideoJoiningTimeMs,
                enableDecoderFallback,
                eventHandler,
                eventListener,
                MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY));
    }

    public static boolean isKitKatApi() {
        return isKitKatApi(Build.VERSION.SDK_INT);
    }

    public static boolean isKitKatApi(int sdkInt) {
        return sdkInt <= Build.VERSION_CODES.KITKAT_WATCH;
    }

    public static boolean isWithinKitKatTvBounds(int width, int height) {
        if (width <= 0 || height <= 0) {
            return true;
        }
        return width <= MAX_KITKAT_VIDEO_WIDTH && height <= MAX_KITKAT_VIDEO_HEIGHT;
    }

    public static boolean isSoftwareDecoderName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        String lower = name.toLowerCase(Locale.US);
        if (lower.startsWith("arc.")) {
            return false;
        }
        return lower.startsWith("omx.google.")
                || lower.startsWith("omx.ffmpeg.")
                || (lower.startsWith("omx.sec.") && lower.contains(".sw."))
                || lower.equals("omx.qcom.video.decoder.hevcswvdec")
                || lower.startsWith("c2.android.")
                || lower.startsWith("c2.google.")
                || (!lower.startsWith("omx.") && !lower.startsWith("c2."));
    }

    public static boolean isSecureCodecName(String name) {
        return name != null && name.toLowerCase(Locale.US).endsWith(".secure");
    }

    /**
     * Reorders H.264 decoders so hardware VPU OMX decoders are attempted before software decoders, while
     * preserving CPU software decoders ({@code OMX.google.h264.decoder}) as fallback for all resolutions
     * when hardware fails, is blacklisted, or {@code preferSoftware} is requested. Secure/tunneled codecs
     * are omitted on clear streams whenever clear hardware or software codecs exist.
     */
    public static List<MediaCodecInfo> selectKitKatH264Decoders(
            List<MediaCodecInfo> decoders, int videoHeight) {
        return selectKitKatH264Decoders(decoders, videoHeight, Collections.<String>emptySet(), false);
    }

    public static List<MediaCodecInfo> selectKitKatH264Decoders(
            List<MediaCodecInfo> decoders,
            int videoHeight,
            Set<String> blacklistedCodecNames,
            boolean preferSoftware) {
        if (decoders == null || decoders.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> normalizedBlacklist = normalizeCodecNames(blacklistedCodecNames);
        List<MediaCodecInfo> hardware = new ArrayList<>();
        List<MediaCodecInfo> otherNonSoftware = new ArrayList<>();
        List<MediaCodecInfo> software = new ArrayList<>();
        List<MediaCodecInfo> fallbackSoftware = new ArrayList<>();

        for (MediaCodecInfo info : decoders) {
            if (info == null) {
                continue;
            }
            boolean isSw = info.softwareOnly || isSoftwareDecoderName(info.name);
            String lowerName = info.name != null ? info.name.toLowerCase(Locale.US) : "";
            if (!normalizedBlacklist.isEmpty() && normalizedBlacklist.contains(lowerName)) {
                if (isSw) {
                    fallbackSoftware.add(info);
                }
                continue;
            }
            if (isSw) {
                software.add(info);
            } else if (!info.tunneling && !isSecureCodecName(info.name)) {
                hardware.add(info);
            } else {
                otherNonSoftware.add(info);
            }
        }

        List<MediaCodecInfo> ordered = new ArrayList<>(decoders.size());
        if (preferSoftware) {
            ordered.addAll(software);
            ordered.addAll(hardware);
        } else {
            ordered.addAll(hardware);
            ordered.addAll(software);
        }
        if (ordered.isEmpty()) {
            ordered.addAll(fallbackSoftware);
        }
        if (ordered.isEmpty()) {
            ordered.addAll(otherNonSoftware);
        }
        return ordered;
    }

    public static List<String> prioritizeHardwareDecoderNames(List<String> names, int videoHeight) {
        return prioritizeHardwareDecoderNames(names, videoHeight, Collections.<String>emptySet(), false);
    }

    public static List<String> prioritizeHardwareDecoderNames(
            List<String> names,
            int videoHeight,
            Set<String> blacklistedCodecNames,
            boolean preferSoftware) {
        if (names == null || names.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> normalizedBlacklist = normalizeCodecNames(blacklistedCodecNames);
        List<String> hardware = new ArrayList<>();
        List<String> software = new ArrayList<>();
        for (String name : names) {
            if (name == null) {
                continue;
            }
            if (!normalizedBlacklist.isEmpty() && normalizedBlacklist.contains(name.toLowerCase(Locale.US))) {
                continue;
            }
            if (isSoftwareDecoderName(name)) {
                software.add(name);
            } else if (!isSecureCodecName(name)) {
                hardware.add(name);
            }
        }
        List<String> result = new ArrayList<>(names.size());
        if (preferSoftware) {
            result.addAll(software);
            result.addAll(hardware);
        } else {
            result.addAll(hardware);
            result.addAll(software);
        }
        return result;
    }

    private static Set<String> normalizeCodecNames(Set<String> names) {
        if (names == null || names.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> normalized = new HashSet<>(names.size());
        for (String name : names) {
            if (name != null && !name.trim().isEmpty()) {
                normalized.add(name.trim().toLowerCase(Locale.US));
            }
        }
        return normalized;
    }

    public static int clampKitKatMaxInputSize(int width, int height, int computedInputSize) {
        int ceiling = (height > 0 && height <= 720)
                ? MAX_KITKAT_720P_INPUT_BUFFER_BYTES
                : MAX_KITKAT_INPUT_BUFFER_BYTES;
        if (computedInputSize <= 0) {
            if (width <= 0 || height <= 0) {
                return Format.NO_VALUE;
            }
            long paddedMacroblocks = ((long) ((width + 15) / 16)) * ((height + 15) / 16) * 256L;
            long estimated = (paddedMacroblocks * 3L) / 4L;
            return (int) Math.min(estimated, ceiling);
        }
        return Math.min(computedInputSize, ceiling);
    }

    /**
     * Constructs a clean {@link MediaFormat} without keys known to fail KitKat OMX {@code configure()}
     * or post-start {@code render()} ({@code max-width}, {@code max-height}, float {@code frame-rate},
     * oversized DMA {@code max-input-size}, and API 24+ {@code color-*} / {@code hdr-static-info}).
     */
    public static MediaFormat buildSanitizedKitKatMediaFormat(
            Format format, String codecMimeType, int maxInputSize, boolean includeOptionalHints) {
        String mime = (codecMimeType != null && !codecMimeType.isEmpty())
                ? codecMimeType
                : (format.sampleMimeType != null ? format.sampleMimeType : MimeTypes.VIDEO_H264);
        int width = Math.max(format.width, 0);
        int height = Math.max(format.height, 0);

        MediaFormat clean = (width > 0 && height > 0)
                ? MediaFormat.createVideoFormat(mime, width, height)
                : new MediaFormat();
        clean.setString(MediaFormat.KEY_MIME, mime);
        if (width > 0) {
            clean.setInteger(MediaFormat.KEY_WIDTH, width);
        }
        if (height > 0) {
            clean.setInteger(MediaFormat.KEY_HEIGHT, height);
        }

        if (format.initializationData != null && !format.initializationData.isEmpty()) {
            MediaFormatUtil.setCsdBuffers(clean, format.initializationData);
        }

        if (includeOptionalHints) {
            if (format.frameRate > 0f && format.frameRate <= 120f) {
                // KitKat API 19-20 ACodec expects integer KEY_FRAME_RATE rather than float.
                clean.setInteger(MediaFormat.KEY_FRAME_RATE, Math.max(1, Math.round(format.frameRate)));
            }
            int safeInputSize = clampKitKatMaxInputSize(width, height, maxInputSize);
            if (safeInputSize > 0) {
                clean.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, safeInputSize);
            }
        }
        return clean;
    }

    private static boolean hasHardwareDecoder(List<MediaCodecInfo> decoders) {
        if (decoders == null) {
            return false;
        }
        for (MediaCodecInfo info : decoders) {
            if (info != null && !info.softwareOnly && !isSoftwareDecoderName(info.name)) {
                return true;
            }
        }
        return false;
    }

    private static final class KitKatMediaCodecSelector implements MediaCodecSelector {
        private final KitKatRenderersFactory factory;

        KitKatMediaCodecSelector(KitKatRenderersFactory factory) {
            this.factory = factory;
        }

        @Override
        public List<MediaCodecInfo> getDecoderInfos(
                String mimeType, boolean requiresSecureDecoder, boolean requiresTunnelingDecoder)
                throws MediaCodecUtil.DecoderQueryException {
            if (isKitKatApi() && mimeType != null && !MimeTypes.VIDEO_H264.equals(mimeType) && MimeTypes.isVideo(mimeType)) {
                // KitKat (API 19) does not support VP9/AV1 hardware decoding, and querying VP9 capabilities
                // triggers a fatal NoSuchMethodError in ExoPlayer (CodecCapabilities.getVideoCapabilities).
                return Collections.emptyList();
            }
            List<MediaCodecInfo> defaults;
            try {
                defaults = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
            } catch (Throwable t) {
                Log.w(TAG, "KitKat MediaCodecSelector query error for " + mimeType, t);
                return Collections.emptyList();
            }
            if (isKitKatApi() && MimeTypes.VIDEO_H264.equals(mimeType) && !requiresSecureDecoder) {
                return selectKitKatH264Decoders(
                        defaults,
                        0,
                        factory.getBlacklistedVideoCodecs(),
                        factory.preferSoftwareVideoDecoder);
            }
            return defaults;
        }
    }

    private static final class KitKatMediaCodecVideoRenderer extends MediaCodecVideoRenderer {
        private final KitKatRenderersFactory factory;

        KitKatMediaCodecVideoRenderer(
                KitKatRenderersFactory factory,
                Context context,
                MediaCodecAdapter.Factory codecAdapterFactory,
                MediaCodecSelector mediaCodecSelector,
                long allowedJoiningTimeMs,
                boolean enableDecoderFallback,
                Handler eventHandler,
                VideoRendererEventListener eventListener,
                int maxDroppedFramesToNotify) {
            super(
                    context,
                    codecAdapterFactory,
                    mediaCodecSelector,
                    allowedJoiningTimeMs,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    maxDroppedFramesToNotify);
            this.factory = factory;
        }

        @Override
        protected int supportsFormat(MediaCodecSelector mediaCodecSelector, Format format)
                throws MediaCodecUtil.DecoderQueryException {
            if (isKitKatApi() && format != null && !MimeTypes.VIDEO_H264.equals(format.sampleMimeType)) {
                // KitKat (API 19) does not support VP9/AV1 hardware decoding. Reject immediately to prevent
                // ExoPlayer's estimateLegacyVp9ProfileLevels() calling nonexistent CodecCapabilities.getVideoCapabilities().
                return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
            }
            int superSupport;
            try {
                superSupport = super.supportsFormat(mediaCodecSelector, format);
            } catch (Throwable t) {
                Log.w(TAG, "KitKat supportsFormat trapped legacy method/capability query error for "
                        + (format != null ? format.sampleMimeType : "null"), t);
                return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE);
            }
            if (isKitKatApi()
                    && format != null
                    && MimeTypes.VIDEO_H264.equals(format.sampleMimeType)
                    && format.drmInitData == null) {
                int formatSupport = RendererCapabilities.getFormatSupport(superSupport);
                if ((formatSupport == C.FORMAT_EXCEEDS_CAPABILITIES
                        || formatSupport == C.FORMAT_UNSUPPORTED_SUBTYPE)
                        && isWithinKitKatTvBounds(format.width, format.height)) {
                    List<MediaCodecInfo> decoders = this.getDecoderInfos(mediaCodecSelector, format, false);
                    if (!decoders.isEmpty()) {
                        int hwFlag = hasHardwareDecoder(decoders)
                                ? RendererCapabilities.HARDWARE_ACCELERATION_SUPPORTED
                                : RendererCapabilities.HARDWARE_ACCELERATION_NOT_SUPPORTED;
                        return RendererCapabilities.create(
                                C.FORMAT_HANDLED,
                                RendererCapabilities.ADAPTIVE_NOT_SEAMLESS,
                                RendererCapabilities.TUNNELING_NOT_SUPPORTED,
                                hwFlag,
                                RendererCapabilities.DECODER_SUPPORT_PRIMARY);
                    }
                }
            }
            return superSupport;
        }

        @Override
        protected List<MediaCodecInfo> getDecoderInfos(
                MediaCodecSelector mediaCodecSelector, Format format, boolean requiresSecureDecoder)
                throws MediaCodecUtil.DecoderQueryException {
            if (isKitKatApi() && format != null && !MimeTypes.VIDEO_H264.equals(format.sampleMimeType)) {
                return Collections.emptyList();
            }
            List<MediaCodecInfo> infos;
            try {
                infos = super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder);
            } catch (Throwable t) {
                Log.w(TAG, "KitKat getDecoderInfos trapped error for "
                        + (format != null ? format.sampleMimeType : "null"), t);
                return Collections.emptyList();
            }
            if (isKitKatApi()
                    && format != null
                    && MimeTypes.VIDEO_H264.equals(format.sampleMimeType)
                    && !requiresSecureDecoder) {
                return selectKitKatH264Decoders(
                        infos,
                        format.height,
                        factory.getBlacklistedVideoCodecs(),
                        factory.preferSoftwareVideoDecoder);
            }
            return infos;
        }

        @Override
        protected DecoderReuseEvaluation canReuseCodec(
                MediaCodecInfo codecInfo, Format oldFormat, Format newFormat) {
            if (isKitKatApi() && oldFormat != null && newFormat != null) {
                if (oldFormat.width != newFormat.width || oldFormat.height != newFormat.height) {
                    return new DecoderReuseEvaluation(
                            codecInfo.name,
                            oldFormat,
                            newFormat,
                            DecoderReuseEvaluation.REUSE_RESULT_NO,
                            DecoderReuseEvaluation.DISCARD_REASON_VIDEO_RESOLUTION_CHANGED);
                }
            }
            return super.canReuseCodec(codecInfo, oldFormat, newFormat);
        }

        @Override
        protected CodecMaxValues getCodecMaxValues(
                MediaCodecInfo codecInfo, Format format, Format[] streamFormats) {
            CodecMaxValues maxValues = super.getCodecMaxValues(codecInfo, format, streamFormats);
            if (isKitKatApi() && format != null && format.width > 0 && format.height > 0) {
                int w = Math.max(maxValues.width, format.width);
                int h = Math.max(maxValues.height, format.height);
                int inputSize = clampKitKatMaxInputSize(w, h, maxValues.inputSize);
                return new CodecMaxValues(w, h, inputSize);
            }
            return maxValues;
        }

        @Override
        protected MediaFormat getMediaFormat(
                Format format,
                String codecMimeType,
                CodecMaxValues codecMaxValues,
                float codecOperatingRate,
                boolean deviceNeedsNoPostProcessWorkaround,
                int tunnelingAudioSessionId) {
            if (isKitKatApi() && format != null && MimeTypes.isVideo(format.sampleMimeType)) {
                int inputSize = codecMaxValues != null ? codecMaxValues.inputSize : Format.NO_VALUE;
                return buildSanitizedKitKatMediaFormat(
                        format, codecMimeType, inputSize, !factory.minimalMediaFormatMode);
            }
            return super.getMediaFormat(
                    format,
                    codecMimeType,
                    codecMaxValues,
                    codecOperatingRate,
                    deviceNeedsNoPostProcessWorkaround,
                    tunnelingAudioSessionId);
        }

        @Override
        protected void onCodecInitialized(
                String name,
                MediaCodecAdapter.Configuration configuration,
                long initializedTimestampMs,
                long initializationDurationMs) {
            factory.recordVideoCodecInitialized(name);
            super.onCodecInitialized(name, configuration, initializedTimestampMs, initializationDurationMs);
        }

        @Override
        protected void onCodecError(Exception codecError) {
            MediaCodecInfo info = getCodecInfo();
            factory.recordVideoCodecError(info != null ? info.name : null, codecError);
            super.onCodecError(codecError);
        }
    }

    private static final class KitKatSafeMediaCodecAdapterFactory implements MediaCodecAdapter.Factory {

        private final KitKatRenderersFactory factory;
        private final MediaCodecAdapter.Factory delegate;

        KitKatSafeMediaCodecAdapterFactory(
                KitKatRenderersFactory factory, MediaCodecAdapter.Factory delegate) {
            this.factory = factory;
            this.delegate = delegate;
        }

        @Override
        public MediaCodecAdapter createAdapter(MediaCodecAdapter.Configuration configuration)
                throws IOException {
            boolean isVideoConfig = configuration != null
                    && configuration.format != null
                    && MimeTypes.isVideo(configuration.format.sampleMimeType);
            String codecName = (configuration != null && configuration.codecInfo != null)
                    ? configuration.codecInfo.name
                    : "unknown";
            if (isVideoConfig) {
                factory.recordVideoCodecAttempt(codecName);
            }
            try {
                return delegate.createAdapter(configuration);
            } catch (IOException | RuntimeException primaryError) {
                if (!shouldRetryMinimalVideoConfig(configuration)) {
                    if (isVideoConfig) {
                        factory.recordVideoCodecError(codecName, primaryError);
                    }
                    throw primaryError;
                }
                int w = configuration.format.width;
                int h = configuration.format.height;
                Log.w(TAG, "KitKat configure retry without optional hints for "
                        + codecName + " (" + w + "x" + h + "): " + primaryError.getMessage());

                SystemClock.sleep(RETRY_CONFIGURE_DELAY_MS);
                MediaFormat minimalFormat = buildMinimalRetryMediaFormat(
                        configuration.mediaFormat, configuration.format);
                MediaCodecAdapter.Configuration retryConfig =
                        MediaCodecAdapter.Configuration.createForVideoDecoding(
                                configuration.codecInfo,
                                minimalFormat,
                                configuration.format,
                                configuration.surface,
                                configuration.crypto);
                try {
                    MediaCodecAdapter adapter = delegate.createAdapter(retryConfig);
                    if (isVideoConfig) {
                        factory.recordVideoCodecInitialized(codecName);
                    }
                    return adapter;
                } catch (IOException | RuntimeException retryError) {
                    if (isVideoConfig) {
                        factory.recordVideoCodecError(codecName, retryError);
                    }
                    throw retryError;
                }
            }
        }

        private boolean shouldRetryMinimalVideoConfig(MediaCodecAdapter.Configuration configuration) {
            return isKitKatApi()
                    && !factory.minimalMediaFormatMode
                    && configuration != null
                    && configuration.codecInfo != null
                    && configuration.format != null
                    && configuration.mediaFormat != null
                    && MimeTypes.isVideo(configuration.format.sampleMimeType);
        }

        private static MediaFormat buildMinimalRetryMediaFormat(MediaFormat original, Format format) {
            String mime = original.containsKey(MediaFormat.KEY_MIME)
                    ? original.getString(MediaFormat.KEY_MIME)
                    : (format.sampleMimeType != null ? format.sampleMimeType : MimeTypes.VIDEO_H264);
            int width = original.containsKey(MediaFormat.KEY_WIDTH)
                    ? original.getInteger(MediaFormat.KEY_WIDTH)
                    : format.width;
            int height = original.containsKey(MediaFormat.KEY_HEIGHT)
                    ? original.getInteger(MediaFormat.KEY_HEIGHT)
                    : format.height;

            Format effectiveFormat = (width == format.width && height == format.height)
                    ? format
                    : format.buildUpon().setWidth(width).setHeight(height).build();
            MediaFormat minimal = buildSanitizedKitKatMediaFormat(
                    effectiveFormat, mime, Format.NO_VALUE, false);

            if (format.initializationData == null || format.initializationData.isEmpty()) {
                copyCsdIfPresent(original, minimal, "csd-0");
                copyCsdIfPresent(original, minimal, "csd-1");
                copyCsdIfPresent(original, minimal, "csd-2");
            }
            return minimal;
        }

        private static void copyCsdIfPresent(MediaFormat src, MediaFormat dst, String key) {
            if (src.containsKey(key)) {
                ByteBuffer buf = src.getByteBuffer(key);
                if (buf != null) {
                    ByteBuffer dup = buf.duplicate();
                    dup.rewind();
                    dst.setByteBuffer(key, dup);
                }
            }
        }
    }
}

