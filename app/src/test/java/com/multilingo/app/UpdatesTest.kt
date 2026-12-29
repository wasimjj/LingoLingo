package com.multilingo.app

import com.google.android.play.core.install.model.UpdateAvailability
import com.multilingo.app.data.Updates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun onlyANewerVersionClosesTheApp() {
        assertTrue(Updates.isNewer(UpdateAvailability.UPDATE_AVAILABLE))
        assertTrue(Updates.isNewer(UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS))
        assertFalse(Updates.isNewer(UpdateAvailability.UPDATE_NOT_AVAILABLE))
        assertFalse(Updates.isNewer(UpdateAvailability.UNKNOWN))
    }

    @Test fun aShortAbsenceDoesNotInterruptALesson() {
        assertTrue(Updates.asksAgain(null, 5))
        assertFalse(Updates.asksAgain(1_000, 1_000 + 29 * 60_000L))
        assertTrue(Updates.asksAgain(1_000, 1_000 + 30 * 60_000L))
    }
}
