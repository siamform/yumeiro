/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NT-02 (prompt 031): the cloud-alert file holds this device's push registration and an AniList id cache keyed by the
 * bookmarks of every profile, so it is neither exported nor restored (like "fcm_push" and "push_wake").
 */
class CloudAlertsDeviceOnlyTest {
    @Test fun theCloudAlertFileStaysOnTheDevice() {
        assertTrue(BackupRegistry.deviceOnly("cloud_alerts"))
        assertFalse("not in the exported list", "cloud_alerts" in BackupRegistry.PREFS)
        assertFalse("not exported", Backup.prefIncluded("cloud_alerts"))
        assertFalse("an older backup's copy is not restored", Backup.prefRestorable("cloud_alerts"))
    }

    @Test fun itSitsWithTheOtherPushState() {
        listOf("fcm_push", "push_wake", "cloud_alerts").forEach { assertTrue(it, BackupRegistry.deviceOnly(it)) }
    }
}
