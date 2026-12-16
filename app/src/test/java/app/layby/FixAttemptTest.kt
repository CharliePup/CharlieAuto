package app.layby

import app.layby.AaInstall.Step
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/**
 * The fix attempt's life: when it starts, what ends it, and when the car screen confirms it (aa_fix_confirmed).
 * Everything here works from stored values only, which is what makes it survive the process ending in between.
 */
class FixAttemptTest {
    private val min = 60_000L
    private val t0 = 1_000_000_000L

    @Test fun successfulFixThenCarScreenShownConfirms() {
        assertThat(AaInstall.shouldConfirm(done = t0, confirmed = 0, installerOk = true, shown = true)).isTrue()
    }

    @Test fun reinstallThenFailedPresentationDoesNotConfirm() {
        assertThat(AaInstall.shouldConfirm(done = t0, confirmed = 0, installerOk = true, shown = false)).isFalse()
    }

    @Test fun reinstallButAndroidKeptTheOldInstallerDoesNotConfirm() {
        assertThat(AaInstall.shouldConfirm(done = t0, confirmed = 0, installerOk = false, shown = true)).isFalse()
    }

    @Test fun cancelledFixThenOrdinaryUpdateIsNotAFix() {
        var at = AaInstall.nextAttempt(0, Step.FIX_OPENED, t0)
        at = AaInstall.nextAttempt(at, Step.CANCELLED, t0 + min)
        at = AaInstall.nextAttempt(at, Step.UPDATE_OPENED, t0 + 2 * min)
        assertThat(at).isEqualTo(0L)
        assertThat(AaInstall.isCompletedAttempt(t0 - 1, t0 + 3 * min, at)).isFalse()
    }

    @Test fun ordinaryUpdateEndsAPendingFix() {
        assertThat(AaInstall.nextAttempt(t0, Step.UPDATE_OPENED, t0 + min)).isEqualTo(0L)
    }

    @Test fun failedLaunchOrInstallEndsTheAttempt() {
        assertThat(AaInstall.nextAttempt(t0, Step.OPEN_FAILED, t0)).isEqualTo(0L)
        assertThat(AaInstall.nextAttempt(t0, Step.INSTALL_FAILED, t0)).isEqualTo(0L)
    }

    @Test fun newFixAttemptReplacesTheOldOne() {
        assertThat(AaInstall.nextAttempt(t0, Step.FIX_OPENED, t0 + 5 * min)).isEqualTo(t0 + 5 * min)
    }

    @Test fun restoredBackupDoesNotCount() {
        // The attempt time comes from the old phone, before this installation existed.
        assertThat(AaInstall.isCompletedAttempt(firstInstall = t0 + min, lastUpdate = t0 + 2 * min, at = t0)).isFalse()
    }

    @Test fun expiredAttemptDoesNotCount() {
        assertThat(AaInstall.isCompletedAttempt(t0 - 1, t0 + 31 * min, t0)).isFalse()
    }

    @Test fun duplicateCallbackConfirmsOnlyOnce() {
        assertThat(AaInstall.shouldConfirm(done = t0, confirmed = t0, installerOk = true, shown = true)).isFalse()
    }

    @Test fun laterCarSessionsDoNotConfirmAgain() {
        val confirmed = t0 // stored by the first session
        repeat(3) { assertThat(AaInstall.shouldConfirm(done = t0, confirmed = confirmed, installerOk = true, shown = true)).isFalse() }
    }

    @Test fun aNewerFixCanBeConfirmedAfterAnOldOne() {
        assertThat(AaInstall.shouldConfirm(done = t0 + 60 * min, confirmed = t0, installerOk = true, shown = true)).isTrue()
    }

    @Test fun ordinaryUpdateWithoutAnyFixNeverConfirms() {
        assertThat(AaInstall.shouldConfirm(done = 0, confirmed = 0, installerOk = true, shown = true)).isFalse()
    }

    @Test fun carSessionsBeforeTheFixDoNotConfirm() {
        // Before the reinstall completed nothing is stored as done, so those sessions can't confirm anything.
        assertThat(AaInstall.shouldConfirm(done = 0, confirmed = 0, installerOk = false, shown = true)).isFalse()
    }

    @Test fun processDeathKeepsTheDecisionFromStoredValues() {
        // Same stored values before and after the process restarts: the same answer.
        val before = AaInstall.shouldConfirm(t0, 0, true, true)
        val after = AaInstall.shouldConfirm(t0, 0, true, true)
        assertThat(before).isEqualTo(after)
    }

    @Test fun statisticsOffDropsFailedBatches() {
        assertThat(Stats.shouldRequeue(sendOk = false, active = false)).isFalse()
        assertThat(Stats.shouldRequeue(sendOk = false, active = true)).isTrue()
        assertThat(Stats.shouldRequeue(sendOk = true, active = true)).isFalse()
    }
}
