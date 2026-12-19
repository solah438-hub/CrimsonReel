package com.example.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@OptIn(UnstableApi::class)
class MediaCacheManager(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "media3_segment_cache")
    private val dbProvider = StandaloneDatabaseProvider(context)

    @Volatile
    private var cacheLimitBytes: Long = 512L * 1024L * 1024L

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var cachedRemoteFactory: DataSource.Factory? = null

    @Volatile
    private var cachedLocalFactory: DataSource.Factory? = null

    private val httpFactory: DefaultHttpDataSource.Factory by lazy {
        DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) CrimsonReel/1.0")
    }

    private val lock = Any()

    fun ensureCache(limitMb: Int): SimpleCache {
        val requestedBytes = limitMb.coerceIn(128, 4096).toLong() * 1024L * 1024L
        synchronized(lock) {
            val existing = simpleCache
            if (existing != null && cacheLimitBytes == requestedBytes) {
                return existing
            }
            if (existing != null) {
                runCatching { existing.release() }
                simpleCache = null
                cachedRemoteFactory = null
            }
            cacheLimitBytes = requestedBytes
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val evictor = LeastRecentlyUsedCacheEvictor(requestedBytes)
            return SimpleCache(cacheDir, evictor, dbProvider).also { simpleCache = it }
        }
    }

    fun buildDataSourceFactory(cacheLimitMb: Int, isRemote: Boolean): DataSource.Factory {
        if (!isRemote) {
            return cachedLocalFactory ?: synchronized(lock) {
                cachedLocalFactory ?: DefaultDataSource.Factory(context, httpFactory)
                    .also { cachedLocalFactory = it }
            }
        }

        val existingRemote = cachedRemoteFactory
        val requestedBytes = cacheLimitMb.coerceIn(128, 4096).toLong() * 1024L * 1024L
        if (existingRemote != null && cacheLimitBytes == requestedBytes && simpleCache != null) {
            return existingRemote
        }

        val cache = ensureCache(cacheLimitMb)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .also { cachedRemoteFactory = it }
    }

    fun getCacheSizeBytes(): Long {
        synchronized(lock) {
            val cache = simpleCache
            if (cache != null) return cache.cacheSpace
        }
        return directorySizeBytes(cacheDir)
    }

    fun clearCache() {
        synchronized(lock) {
            runCatching { simpleCache?.release() }
            simpleCache = null
            if (cacheDir.exists()) {
                cacheDir.deleteRecursively()
            }
            cacheDir.mkdirs()
        }
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }
}
