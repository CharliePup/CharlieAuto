package app.layby

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/** The "Fix for Android Auto" rules: when an attempt counts, and what the statistics may say about the installer. */
class InstallRulesTest {
    private val min = 60_000L
    private val at = 1_000_000_000L

    @Test fun reinstalledSoonAfterTheFixCounts() { assertThat(AaInstall.isCompletedAttempt(at - 1, at + 2 * min, at)).isTrue() }
    @Test fun noAttemptNeverCounts() { assertThat(AaInstall.isCompletedAttempt(0, at, 0)).isFalse() }
    @Test fun notReinstalledYetDoesNotCount() { assertThat(AaInstall.isCompletedAttempt(at - 1, at - 1, at)).isFalse() }
    @Test fun reinstallAtTheSameMomentDoesNotCount() { assertThat(AaInstall.isCompletedAttempt(at - 1, at, at)).isFalse() }
    @Test fun laterUpdateAfter30MinutesDoesNotCount() { assertThat(AaInstall.isCompletedAttempt(at - 1, at + 30 * min, at)).isFalse() }
    @Test fun justUnder30MinutesCounts() { assertThat(AaInstall.isCompletedAttempt(at - 1, at + 30 * min - 1, at)).isTrue() }
    @Test fun attemptFromABackupBeforeThisInstallDoesNotCount() { assertThat(AaInstall.isCompletedAttempt(at + 1, at + 2 * min, at)).isFalse() }

    @Test fun installerKindNeverSendsThePackageName() {
        assertThat(AaInstall.installerKindOf("com.android.vending")).isEqualTo("google_play")
        assertThat(AaInstall.installerKindOf("com.google.android.packageinstaller")).isEqualTo("phone_installer")
        assertThat(AaInstall.installerKindOf("com.miui.packageinstaller")).isEqualTo("phone_installer")
        assertThat(AaInstall.installerKindOf("com.acme.private.store")).isEqualTo("other")
        assertThat(AaInstall.installerKindOf(null)).isEqualTo("unknown")
    }

    @Test fun androidAutoAcceptsOnlyGoogleInstallers() {
        assertThat(Diagnostics.installerLooksOk("com.android.vending")).isTrue()
        assertThat(Diagnostics.installerLooksOk("com.google.android.feedback")).isTrue()
        assertThat(Diagnostics.installerLooksOk("com.google.android.packageinstaller")).isFalse()
        assertThat(Diagnostics.installerLooksOk("com.sec.android.app.samsungapps")).isFalse()
        assertThat(Diagnostics.installerLooksOk(null)).isFalse()
        assertThat(Diagnostics.installerLooksOk("")).isFalse()
    }
}
