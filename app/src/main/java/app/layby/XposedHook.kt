package app.layby

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.Collections
import java.util.WeakHashMap

/**
 * For rooted phones with LSPosed or Vector: Layby as a module, so Android Auto lists it without an installer app.
 *
 * Inside Android Auto's process only, when Android Auto asks who installed **Layby**, the answer becomes Google Play.
 * Every other app keeps its real answer, and nothing changes outside Android Auto and Layby. In Layby's own process
 * the only change is [XposedState.active] answering true, so the phone app can say the module is on.
 *
 * Only runs when the user turns the module on in LSPosed/Vector (scope: Android Auto and Layby, from
 * res/values/xposed.xml). The Xposed API is compile-only: on every other phone this class is never loaded.
 */
class XposedHook : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        when (lpparam.packageName) {
            AA -> hookAndroidAuto(lpparam.classLoader)
            ME -> try {
                XposedHelpers.findAndHookMethod(XposedState::class.java.name, lpparam.classLoader, "active",
                    XC_MethodReplacement.returnConstant(true))
            } catch (t: Throwable) { XposedBridge.log("[Layby] state hook: $t") }
        }
    }

    private fun hookAndroidAuto(cl: ClassLoader) {
        val me = ME
        // InstallSourceInfo objects that describe Layby (Android 11+); others are left alone.
        val ours: MutableSet<Any> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

        val markOurs = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.args.firstOrNull() == me) param.result?.let { ours += it }
            }
        }
        val playForUs = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.args.firstOrNull() == me && param.throwable == null) param.result = PLAY
            }
        }
        val playIfOurs = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.thisObject in ours) param.result = PLAY
            }
        }

        var hooked = 0
        // Both the app-side PackageManager and the binder proxy under it: Android Auto versions differ in which they use.
        for (cls in listOf("android.app.ApplicationPackageManager", "android.content.pm.IPackageManager\$Stub\$Proxy")) {
            val c = try { XposedHelpers.findClass(cls, cl) } catch (_: Throwable) { continue }
            hooked += XposedBridge.hookAllMethods(c, "getInstallSourceInfo", markOurs).size
            hooked += XposedBridge.hookAllMethods(c, "getInstallerPackageName", playForUs).size
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) try {
            val isi = android.content.pm.InstallSourceInfo::class.java
            hooked += XposedBridge.hookAllMethods(isi, "getInstallingPackageName", playIfOurs).size
            hooked += XposedBridge.hookAllMethods(isi, "getInitiatingPackageName", playIfOurs).size
        } catch (t: Throwable) { XposedBridge.log("[Layby] InstallSourceInfo hook: $t") }
        XposedBridge.log("[Layby] Android Auto: $hooked hooks for $me")
    }

    private companion object {
        const val AA = "com.google.android.projection.gearhead"
        val ME: String = BuildConfig.APPLICATION_ID // the applicationId in app/build.gradle.kts
        const val PLAY = "com.android.vending"
    }
}

/** True when the LSPosed/Vector module is on for Layby (the hook above replaces [active] in Layby's own process). */
object XposedState {
    // Not a constant on purpose: a method that only returns false can be inlined before the hook gets a chance.
    @JvmStatic fun active(): Boolean = java.lang.Boolean.getBoolean("layby.xposed.never.set")
}
