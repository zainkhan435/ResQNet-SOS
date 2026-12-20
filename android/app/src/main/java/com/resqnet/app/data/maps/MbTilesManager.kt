package com.resqnet.app.data.maps

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

data class OfflineMapRegion(
    val regionId: String,
    val name: String,
    val bounds: String,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val updatedAtMs: Long,
    val isStale: Boolean
)

/**
 * Real MBTiles 1.3 SQLite offline regional map engine.
 * - Stores standard TMS-indexed PNG tiles inside filesDir/resqnet_maps/<regionId>.mbtiles
 * - Downloads bounded regional packs when online (capped at 250 tiles/pack)
 * - Serves offline tile bytes to Flutter's flutter_map custom TileProvider
 * - Flags missing or outdated (>30 days) packs transparently
 */
class MbTilesManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val mapsDir = File(context.applicationContext.filesDir, "resqnet_maps").apply { mkdirs() }

    fun listRegions(nowMs: Long = System.currentTimeMillis()): List<OfflineMapRegion> {
        val files = mapsDir.listFiles { f -> f.isFile && f.extension.equals("mbtiles", ignoreCase = true) }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { readRegionMeta(file, nowMs) }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }
    }

    fun readTile(regionId: String, z: Int, x: Int, yXyz: Int): ByteArray? {
        val safeId = sanitizeId(regionId)
        val file = File(mapsDir, "$safeId.mbtiles")
        if (!file.exists()) return null
        val tmsRow = xyzToTmsRow(z, yXyz)
        return runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ? LIMIT 1",
                    arrayOf(z.toString(), x.toString(), tmsRow.toString())
                ).use { c ->
                    if (c.moveToFirst()) c.getBlob(0) else null
                }
            }
        }.getOrNull()
    }

    fun readAnyTile(z: Int, x: Int, yXyz: Int): ByteArray? {
        val files = mapsDir.listFiles { f -> f.isFile && f.extension.equals("mbtiles", ignoreCase = true) }
            ?: return null
        val tmsRow = xyzToTmsRow(z, yXyz)
        for (file in files.sortedByDescending { it.lastModified() }) {
            val found = runCatching {
                SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery(
                        "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ? LIMIT 1",
                        arrayOf(z.toString(), x.toString(), tmsRow.toString())
                    ).use { c ->
                        if (c.moveToFirst()) c.getBlob(0) else null
                    }
                }
            }.getOrNull()
            if (found != null && found.isNotEmpty()) return found
        }
        return null
    }

    fun downloadRegionPack(
        regionName: String,
        minLat: Double,
        minLng: Double,
        maxLat: Double,
        maxLng: Double,
        minZoom: Int = 12,
        maxZoom: Int = 14,
        urlTemplate: String = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    ): Result<OfflineMapRegion> = runCatching {
        val zMin = minZoom.coerceIn(1, 16)
        val zMax = maxZoom.coerceIn(zMin, 16)
        val safeId = sanitizeId(regionName)
        val tmpFile = File(mapsDir, "$safeId.mbtiles.tmp")
        val finalFile = File(mapsDir, "$safeId.mbtiles")
        if (tmpFile.exists()) tmpFile.delete()

        val bounds = "$minLng,$minLat,$maxLng,$maxLat"
        val nowMs = System.currentTimeMillis()
        var downloaded = 0
        val db = SQLiteDatabase.openOrCreateDatabase(tmpFile, null)
        try {
            initSchema(db)
            putMeta(db, "name", regionName.trim().ifBlank { "Offline Region" })
            putMeta(db, "format", "png")
            putMeta(db, "bounds", bounds)
            putMeta(db, "minzoom", zMin.toString())
            putMeta(db, "maxzoom", zMax.toString())
            putMeta(db, "updated_at_ms", nowMs.toString())

            outer@ for (z in zMin..zMax) {
                val (x0, y0) = latLngToTile(maxLat, minLng, z)
                val (x1, y1) = latLngToTile(minLat, maxLng, z)
                for (x in minOf(x0, x1)..maxOf(x0, x1)) {
                    for (y in minOf(y0, y1)..maxOf(y0, y1)) {
                        if (downloaded >= MAX_TILES_PER_PACK) break@outer
                        val url = urlTemplate
                            .replace("{z}", z.toString())
                            .replace("{x}", x.toString())
                            .replace("{y}", y.toString())
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "ResQNet-DisasterApp/2.0 (offline-mbtiles-cache)")
                            .build()
                        val bytes = runCatching {
                            httpClient.newCall(req).execute().use { resp ->
                                if (resp.isSuccessful) resp.body?.bytes() else null
                            }
                        }.getOrNull()
                        if (bytes != null && bytes.isNotEmpty()) {
                            putTile(db, z, x, y, bytes)
                            downloaded++
                        }
                    }
                }
            }
        } finally {
            db.close()
        }

        if (downloaded == 0) {
            tmpFile.delete()
            throw IllegalStateException("No tiles could be downloaded (device offline or server unreachable)")
        }
        if (finalFile.exists()) finalFile.delete()
        if (!tmpFile.renameTo(finalFile)) {
            tmpFile.copyTo(finalFile, overwrite = true)
            tmpFile.delete()
        }
        readRegionMeta(finalFile, nowMs)
    }

    fun seedCoordinateGridPack(
        centerLat: Double,
        centerLng: Double,
        regionName: String = "Local Grid Fallback"
    ): Result<OfflineMapRegion> = runCatching {
        val safeId = "local_grid_seed"
        val finalFile = File(mapsDir, "$safeId.mbtiles")
        if (finalFile.exists()) finalFile.delete()
        val nowMs = System.currentTimeMillis()
        val db = SQLiteDatabase.openOrCreateDatabase(finalFile, null)
        try {
            initSchema(db)
            putMeta(db, "name", regionName)
            putMeta(db, "format", "png")
            putMeta(db, "bounds", "${centerLng - 0.05},${centerLat - 0.05},${centerLng + 0.05},${centerLat + 0.05}")
            putMeta(db, "minzoom", "13")
            putMeta(db, "maxzoom", "14")
            putMeta(db, "updated_at_ms", nowMs.toString())

            for (z in 13..14) {
                val (cx, cy) = latLngToTile(centerLat, centerLng, z)
                for (dx in -1..1) {
                    for (dy in -1..1) {
                        val png = renderTacticalGridTile(z, cx + dx, cy + dy)
                        putTile(db, z, cx + dx, cy + dy, png)
                    }
                }
            }
        } finally {
            db.close()
        }
        readRegionMeta(finalFile, nowMs)
    }

    private fun initSchema(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata (name TEXT PRIMARY KEY, value TEXT)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS tiles (" +
                "zoom_level INTEGER NOT NULL, " +
                "tile_column INTEGER NOT NULL, " +
                "tile_row INTEGER NOT NULL, " +
                "tile_data BLOB NOT NULL, " +
                "PRIMARY KEY (zoom_level, tile_column, tile_row))"
        )
    }

    private fun putMeta(db: SQLiteDatabase, name: String, value: String) {
        val cv = ContentValues().apply {
            put("name", name)
            put("value", value)
        }
        db.insertWithOnConflict("metadata", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun putTile(db: SQLiteDatabase, z: Int, x: Int, yXyz: Int, pngBytes: ByteArray) {
        val cv = ContentValues().apply {
            put("zoom_level", z)
            put("tile_column", x)
            put("tile_row", xyzToTmsRow(z, yXyz))
            put("tile_data", pngBytes)
        }
        db.insertWithOnConflict("tiles", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun readRegionMeta(file: File, nowMs: Long): OfflineMapRegion {
        SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val meta = mutableMapOf<String, String>()
            db.rawQuery("SELECT name, value FROM metadata", null).use { c ->
                while (c.moveToNext()) {
                    meta[c.getString(0)] = c.getString(1)
                }
            }
            val count = db.rawQuery("SELECT COUNT(*) FROM tiles", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            val updatedAt = meta["updated_at_ms"]?.toLongOrNull() ?: file.lastModified()
            return OfflineMapRegion(
                regionId = file.nameWithoutExtension,
                name = meta["name"] ?: file.nameWithoutExtension,
                bounds = meta["bounds"] ?: "",
                minZoom = meta["minzoom"]?.toIntOrNull() ?: 12,
                maxZoom = meta["maxzoom"]?.toIntOrNull() ?: 14,
                tileCount = count,
                sizeBytes = file.length(),
                updatedAtMs = updatedAt,
                isStale = (nowMs - updatedAt) > STALE_THRESHOLD_MS
            )
        }
    }

    private fun renderTacticalGridTile(z: Int, x: Int, y: Int): ByteArray {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#EEF2FF"))
        val grid = Paint().apply {
            color = Color.parseColor("#C7D2FE")
            strokeWidth = 1.5f
        }
        for (i in 0..256 step 64) {
            canvas.drawLine(i.toFloat(), 0f, i.toFloat(), 256f, grid)
            canvas.drawLine(0f, i.toFloat(), 256f, i.toFloat(), grid)
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4338CA")
            textSize = 18f
        }
        canvas.drawText("OFFLINE z$z ($x,$y)", 16f, 34f, text)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }

    companion object {
        private const val MAX_TILES_PER_PACK = 250
        private const val STALE_THRESHOLD_MS = 30L * 24L * 60L * 60L * 1000L

        fun xyzToTmsRow(z: Int, yXyz: Int): Int = (1 shl z) - 1 - yXyz

        fun latLngToTile(latDeg: Double, lngDeg: Double, zoom: Int): Pair<Int, Int> {
            val n = (1 shl zoom).toDouble()
            val clampedLat = latDeg.coerceIn(-85.0511, 85.0511)
            val rad = Math.toRadians(clampedLat)
            val x = floor((lngDeg + 180.0) / 360.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
            val y = floor((1.0 - asinh(tan(rad)) / Math.PI) / 2.0 * n).toInt().coerceIn(0, (1 shl zoom) - 1)
            return x to y
        }

        fun sanitizeId(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9-]+"), "_").trim('_').ifBlank { "region" }.take(40)
    }
}
