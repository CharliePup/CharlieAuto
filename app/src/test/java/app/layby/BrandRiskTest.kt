package app.layby

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/** Which phones lead with another fix, and when "Try the fix again" stops being offered. */
class BrandRiskTest {
    @Test fun samsungKeepsFixNow() { assertThat(AaInstall.brandRiskOf("samsung", "samsung")).isEqualTo(0) }
    @Test fun pixelLeadsWithAnotherWay() { assertThat(AaInstall.brandRiskOf("Google", "google")).isEqualTo(2) }
    @Test fun oukitelLeadsWithAnotherWay() { assertThat(AaInstall.brandRiskOf("OUKITEL", "OUKITEL")).isEqualTo(2) }
    @Test fun brandAloneIsEnough() { assertThat(AaInstall.brandRiskOf("Xiaomi", "Redmi")).isEqualTo(2) }
    @Test fun honorLeadsWithAnotherWay() { assertThat(AaInstall.brandRiskOf("HONOR", "HONOR")).isEqualTo(2) }
    @Test fun wheatekLeadsWithAnotherWay() { assertThat(AaInstall.brandRiskOf("Wheatek", "Wheatek")).isEqualTo(2) }
    @Test fun vivoIsAWarningOnly() { assertThat(AaInstall.brandRiskOf("vivo", "vivo")).isEqualTo(1) }
    @Test fun unknownValuesAreSafe() { assertThat(AaInstall.brandRiskOf(null, null)).isEqualTo(0) }

    @Test fun twoFailuresInARowHideTheRetry() {
        var f = 0
        f = AaInstall.nextFails(f, ok = false); assertThat(AaInstall.retryAllowed(f)).isTrue()
        f = AaInstall.nextFails(f, ok = false); assertThat(AaInstall.retryAllowed(f)).isFalse()
    }

    @Test fun aSuccessResetsTheCount() {
        assertThat(AaInstall.nextFails(5, ok = true)).isEqualTo(0)
    }
}
