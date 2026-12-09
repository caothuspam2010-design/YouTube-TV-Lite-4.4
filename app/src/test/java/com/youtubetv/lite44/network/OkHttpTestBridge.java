package com.youtubetv.lite44.network;

import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.HttpDataSource;

import java.io.IOException;

/** Package-local bridge allowing unit tests to exercise package-private DataSource entry points on JVM. */
public final class OkHttpTestBridge {
    private OkHttpTestBridge() {
    }

    public static long openWithUrl(OkHttpMediaDataSource dataSource, String url, DataSpec dataSpec)
            throws HttpDataSource.HttpDataSourceException {
        return dataSource.openWithUrl(url, dataSpec);
    }

    public static long openChunkedForTest(YouTubeChunkedDataSource dataSource, DataSpec dataSpec)
            throws IOException {
        return dataSource.openWithChunkingForTest(dataSpec);
    }
}

