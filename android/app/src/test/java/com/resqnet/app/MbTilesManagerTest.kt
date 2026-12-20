package com.resqnet.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.resqnet.app.data.maps.MbTilesManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MbTilesManagerTest {

    @Test
    fun `xyz to tms conversion and slippy tile math match MBTiles spec`() {
        assertEquals(0, MbTilesManager.xyzToTmsRow(0, 0))
        assertEquals(8191, MbTilesManager.xyzToTmsRow(13, 0))
        val (x, y) = MbTilesManager.latLngToTile(24.8607, 67.0011, 13)
        assertTrue(x in 0 until 8192)
        assertTrue(y in 0 until 8192)
        assertEquals("karachi_sector_1", MbTilesManager.sanitizeId("Karachi Sector #1!"))
    }

    @Test
    fun `seedCoordinateGridPack writes valid SQLite MBTiles readable offline`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val mgr = MbTilesManager(ctx)
        val seeded = mgr.seedCoordinateGridPack(24.8607, 67.0011, "Karachi Offline Grid").getOrThrow()

        assertEquals("local_grid_seed", seeded.regionId)
        assertEquals(18, seeded.tileCount) // 3x3 at z13 + 3x3 at z14
        assertTrue(seeded.sizeBytes > 0)
        assertFalse(seeded.isStale)

        val regions = mgr.listRegions()
        assertTrue(regions.any { it.regionId == "local_grid_seed" })

        val (cx, cy) = MbTilesManager.latLngToTile(24.8607, 67.0011, 13)
        val tileBytes = mgr.readTile("local_grid_seed", 13, cx, cy)
        assertNotNull(tileBytes)
        assertTrue(tileBytes!!.size > 100)
        // PNG magic bytes: 89 50 4E 47
        assertEquals(0x89.toByte(), tileBytes[0])
        assertEquals(0x50.toByte(), tileBytes[1])
        assertEquals(0x4E.toByte(), tileBytes[2])
        assertEquals(0x47.toByte(), tileBytes[3])

        // Future timestamp beyond 30 days marks pack stale
        val staleList = mgr.listRegions(nowMs = seeded.updatedAtMs + (35L * 24 * 60 * 60 * 1000))
        assertTrue(staleList.first { it.regionId == "local_grid_seed" }.isStale)
    }
}
