package com.castrolabs.kbsupernova.core.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Actualizar la app no debe perder canales, favoritos ni historial (migración automática 1 → 2). */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KbDatabase::class.java)

    @Test
    fun migrate1To2KeepsDataAndAddsColumns() {
        helper.createDatabase("migration-test", 1).use { db ->
            db.execSQL(
                "INSERT INTO channels (`key`, tvgId, tvgBaseId, name, searchName, logoUrl, streamUrl, alternateUrls, countryCode, " +
                    "categories, inArgentinaList, quality, labels, httpReferrer, httpUserAgent, number, status, verification, " +
                    "lastCheckedAt, lastCheckDetail, active, firstSeenAt, updatedAt) VALUES ('id:a.ar', 'A.ar', 'a.ar', 'Canal A', " +
                    "'canal a', NULL, 'https://a.example/a.m3u8', '', 'ar', ',news,', 1, NULL, '', NULL, NULL, 1, 'PLAYABLE', " +
                    "'PLAYBACK', NULL, NULL, 1, 0, 0)",
            )
            db.execSQL("INSERT INTO favorites (channelKey, position, addedAt) VALUES ('id:a.ar', 0, 0)")
        }
        helper.runMigrationsAndValidate("migration-test", 2, true).use { db ->
            db.query("SELECT name, official, sourceList FROM channels").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("Canal A")
                assertThat(c.getInt(1)).isEqualTo(0)
                assertThat(c.isNull(2)).isTrue()
            }
            db.query("SELECT COUNT(*) FROM favorites").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
            db.query("SELECT COUNT(*) FROM user_playlists").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(0) }
        }
    }
}
