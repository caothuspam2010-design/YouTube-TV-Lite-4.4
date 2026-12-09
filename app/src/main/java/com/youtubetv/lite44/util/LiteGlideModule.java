package com.youtubetv.lite44.util;

import android.app.ActivityManager;
import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool;
import com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory;
import com.bumptech.glide.load.engine.cache.LruResourceCache;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.module.AppGlideModule;
import com.bumptech.glide.request.RequestOptions;
import com.youtubetv.lite44.network.YouTubeApi;

import java.io.InputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;

@GlideModule
public class LiteGlideModule extends AppGlideModule {

    @Override
    public void applyOptions(@NonNull Context context, @NonNull GlideBuilder builder) {
        // Specifically engineered for low-RAM Smart TVs (512MB - 1GB RAM on Android 4.4
        // KitKat)
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        int memoryClass = am != null ? am.getMemoryClass() : 48;
        boolean isLowRamDevice = (am != null && am.isLowRamDevice()) || memoryClass <= 64;

        boolean isUltraLite = DeviceUtils.isUltraLiteModeEnabled(context);

        int memoryCacheBytes;
        int bitmapPoolBytes;
        int diskCacheBytes;

        if (isUltraLite || isLowRamDevice) {
            // Ultra-Lite: 4MB memory cache & 3MB bitmap pool (Safe for 32MB/48MB Dalvik
            // heap on 512MB RAM TV Box)
            memoryCacheBytes = 4 * 1024 * 1024;
            bitmapPoolBytes = 3 * 1024 * 1024;
            diskCacheBytes = 50 * 1024 * 1024;
        } else {
            memoryCacheBytes = 10 * 1024 * 1024;
            bitmapPoolBytes = 8 * 1024 * 1024;
            diskCacheBytes = 80 * 1024 * 1024;
        }

        // 1. Decode in RGB_565 (2 bytes per pixel) cutting RAM usage by 50% vs
        // ARGB_8888
        builder.setDefaultRequestOptions(
                new RequestOptions()
                        .format(DecodeFormat.PREFER_RGB_565)
                        .disallowHardwareConfig());

        // 2. Ultra-calibrated memory cache and bitmap pool to eliminate Dalvik GC
        // pauses
        builder.setMemoryCache(new LruResourceCache(memoryCacheBytes));
        builder.setBitmapPool(new LruBitmapPool(bitmapPoolBytes));

        // 3. Persistent disk cache for instant offline thumbnail loading
        builder.setDiskCache(new InternalCacheDiskCacheFactory(context, diskCacheBytes));
    }

    @Override
    public void registerComponents(@NonNull Context context, @NonNull Glide glide, @NonNull Registry registry) {
        // Derive dedicated OkHttpClient for thumbnails so scrolling never saturates video/API connection pool
        Dispatcher imageDispatcher = new Dispatcher();
        imageDispatcher.setMaxRequests(12);
        imageDispatcher.setMaxRequestsPerHost(4);
        OkHttpClient imageClient = YouTubeApi.getInstance().getOkHttpClient().newBuilder()
                .dispatcher(imageDispatcher)
                .connectionPool(new ConnectionPool(4, 2, TimeUnit.MINUTES))
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build();
        registry.replace(
                GlideUrl.class,
                InputStream.class,
                new OkHttpUrlLoader.Factory(imageClient));
    }

    @Override
    public boolean isManifestParsingEnabled() {
        return false;
    }
}
