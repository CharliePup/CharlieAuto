package app.layby

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isLessThanOrEqualTo
import org.junit.jupiter.api.Test

/** What leaves the phone in a crash report: nothing personal may survive the scrubber (see PRIVACY.md). */
class CrashLogScrubTest {
    private fun s(t: String) = CrashLog.scrub(t)

    @Test fun webAddressIsRemovedToTheEnd() {
        val out = s("Failed to load https://example.com/a b?token=SECRET")
        assertThat(out).doesNotContain("example.com"); assertThat(out).doesNotContain("SECRET"); assertThat(out).contains("<url>")
    }
    @Test fun emailIsRemoved() { assertThat(s("user mario.rossi+x@gmail.com not found")).doesNotContain("mario") }
    @Test fun filePathWithSpacesIsRemoved() { assertThat(s("open /storage/emulated/0/Movies/Mia Figlia.mp4 failed")).doesNotContain("Figlia") }
    @Test fun ipv4IsRemoved() { assertThat(s("connect to 192.168.1.20 refused")).doesNotContain("192.168") }
    @Test fun ipv6IsRemoved() { assertThat(s("host fe80:0:0:0:1:2:3:4 down")).doesNotContain("fe80") }
    @Test fun coordinatesAreRemoved() { assertThat(s("at 43.7384, 7.4246")).doesNotContain("7384") }
    @Test fun phoneNumberIsRemoved() { assertThat(s("call +39 333 123 4567 failed")).doesNotContain("4567") }
    @Test fun longNumberIsRemoved() { assertThat(s("account 1234567890")).doesNotContain("1234567890") }
    @Test fun bareHostNameIsRemoved() { assertThat(s("Unable to resolve host tv.myprovider.net")).doesNotContain("myprovider") }
    @Test fun lanServerWithPortIsRemoved() { assertThat(s("timeout nas-salotto:8096/emby")).doesNotContain("salotto") }
    @Test fun quotedTextIsRemoved() { assertThat(s("""bad title "Mia canzone" here""")).doesNotContain("Mia canzone") }
    @Test fun jsonBlobIsRemoved() { assertThat(s("""parse {"name":"Mario"} error""")).doesNotContain("Mario") }

    @Test fun codeNamesAreKept() {
        assertThat(s("at java.lang.String.length in app.layby.CarUi")).contains("java.lang.String")
        assertThat(s("at java.lang.String.length in app.layby.CarUi")).contains("app.layby.CarUi")
    }
    @Test fun quotedMethodSignatureIsKept() {
        val m = "Attempt to invoke virtual method 'void android.widget.TextView.setText(java.lang.CharSequence)' on a null object reference"
        assertThat(s(m)).contains("android.widget.TextView.setText")
    }
    @Test fun emptyStaysEmpty() { assertThat(s("")).isEqualTo("") }
    @Test fun outputIsCappedAt200() { assertThat(s("x".repeat(5000)).length).isLessThanOrEqualTo(200) }
    @Test fun neverThrowsOnOddInput() { s("\u0001\u0001 [[[ {{{ ''' \"\"\" ::::"); }

    @Test fun scrubLineKeepsTheTypeAndCleansTheMessage() {
        val l = CrashLog.scrubLine("java.io.FileNotFoundException: /data/user/0/app.layby/files/x.txt (No such file)")
        assertThat(l).contains("java.io.FileNotFoundException"); assertThat(l).doesNotContain("x.txt")
    }
    @Test fun scrubLineWithoutMessage() { assertThat(CrashLog.scrubLine("java.lang.IllegalStateException")).isEqualTo("java.lang.IllegalStateException") }

    @Test fun crashPropsSendsOnlyCodeLocationsAndCleanMessages() {
        val text = """Layby 3.2.4 · thread main
            |
            |java.lang.RuntimeException: boom at https://x.example/secret
            |	at app.layby.CarUi.build(CarUi.kt:47)
            |	some free text line with mario@example.com
            |	at android.app.Dialog.dispatchOnCreate(Dialog.java:887)
            |Caused by: java.lang.NullPointerException: name 'Mario'
            |Screens: MainActivity resumed › CarUi built""".trimMargin()
        val p = CrashLog.crashProps(text)
        assertThat(p["error"]).isEqualTo("java.lang.RuntimeException")
        assertThat(p["message"].toString()).doesNotContain("secret")
        assertThat(p["at"]).isEqualTo("at app.layby.CarUi.build(CarUi.kt:47)")
        assertThat(p["stack"].toString()).doesNotContain("mario")
        assertThat(p["cause"]).isEqualTo("java.lang.NullPointerException")
        assertThat(p["cause_message"].toString()).doesNotContain("Mario")
        assertThat(p["thread"]).isEqualTo("main")
    }
    @Test fun crashPropsDropsScreensWithOddCharacters() {
        val p = CrashLog.crashProps("Layby · thread main\n\nX: y\nScreens: http://evil")
        assertThat(p["screens"]).isNull()
    }

    @Test fun exceptionPropsUseOnlyTheCleanedDetails() {
        val text = """Layby 3.2.4 · thread main
            |
            |java.lang.RuntimeException: boom at https://x.example/secret
            |	at app.layby.CarUi.build(CarUi.kt:47)
            |	at android.app.Dialog.dispatchOnCreate(Dialog.java:887)
            |Caused by: java.lang.NullPointerException: name 'Mario'""".trimMargin()
        val e = CrashLog.exceptionProps(CrashLog.crashProps(text), handled = false)
        assertThat(e.toString()).doesNotContain("secret")
        assertThat(e.toString()).doesNotContain("Mario")
        assertThat(e["\$exception_level"]).isEqualTo("fatal")
        @Suppress("UNCHECKED_CAST") val list = e["\$exception_list"] as List<Map<String, Any?>>
        assertThat(list.size).isEqualTo(2)
        assertThat(list[0]["type"]).isEqualTo("java.lang.RuntimeException")
        assertThat(list[1]["type"]).isEqualTo("java.lang.NullPointerException")
        @Suppress("UNCHECKED_CAST") val frames = (list[0]["stacktrace"] as Map<String, Any?>)["frames"] as List<Map<String, Any?>>
        // Outermost call first, the frame that threw last.
        assertThat(frames.last()["module"]).isEqualTo("app.layby.CarUi")
        assertThat(frames.last()["function"]).isEqualTo("build")
        assertThat(frames.last()["lineno"]).isEqualTo(47)
        assertThat(frames.last()["in_app"]).isEqualTo(true)
        assertThat(frames.first()["in_app"]).isEqualTo(false)
    }
    @Test fun frameHandlesOddLines() {
        assertThat(CrashLog.frame("not a frame")).isNull()
        val f = CrashLog.frame("dalvik.system.VMStack.getThreadStackTrace(Native Method)")!!
        assertThat(f.containsKey("filename")).isEqualTo(false)
        assertThat(f.containsKey("lineno")).isEqualTo(false)
        assertThat(CrashLog.frame("app.layby.X.y(null:-1)")!!.containsKey("filename")).isEqualTo(false)
    }
}
