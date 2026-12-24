package app.prybar

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.security.advancedprotection.AdvancedProtectionManager
import app.prybar.core.*
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidPhone(context: Context, private val widget: ComponentName) : Phone {
    private val app = context.applicationContext
    private val listFile = File(app.filesDir, "known-risks.json")

    override val basics = Facts(Platform.ANDROID, Build.MODEL, Build.MANUFACTURER, Build.VERSION.RELEASE, shieldAvailable = Build.VERSION.SDK_INT >= 36)

    override val addWidget: (() -> Unit)? = AppWidgetManager.getInstance(app).takeIf { it.isRequestPinAppWidgetSupported }?.let { { it.requestPinAppWidget(widget, null, null) } }

    override suspend fun read(grapheneosKeys: List<String>): Facts = withContext(Dispatchers.IO) {
        basics.copy(
            patch = Build.VERSION.SECURITY_PATCH.ifBlank { null },
            secureChip = app.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE),
            shield = advancedProtection(),
            system = Attestation.systemState(grapheneosKeys),
            usbDebugging = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1 }.getOrNull(),
            chipMaker = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER else null,
            passcode = screenLock(),
        )
    }

    override val calm get() = Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun advancedProtection(): Boolean? = if (Build.VERSION.SDK_INT < 36) null else runCatching {
        app.getSystemService(AdvancedProtectionManager::class.java)?.isAdvancedProtectionEnabled
    }.getOrNull()

    /** Android only gives a strength band, never the code. Medium and strong lead to a question. */
    private fun screenLock(): Passcode? {
        if (!app.getSystemService(KeyguardManager::class.java).isDeviceSecure) return Passcode.NONE
        return runCatching {
            when (app.getSystemService(DevicePolicyManager::class.java).passwordComplexity) {
                DevicePolicyManager.PASSWORD_COMPLEXITY_LOW -> Passcode.DIGITS_4
                DevicePolicyManager.PASSWORD_COMPLEXITY_MEDIUM -> Passcode.DIGITS_6
                DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH -> Passcode.LONG_DIGITS
                else -> null
            }
        }.getOrNull()
    }

    override suspend fun download(url: String): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "Prybar")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16_384)
            connection.inputStream.use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    check(out.size() <= Lists.MAX_BYTES) { "too big" }
                }
            }
            out.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }

    override fun savedList(): String? = runCatching { listFile.readText() }.getOrNull()

    override fun saveList(text: String) {
        val temp = File(listFile.path + ".new")
        temp.writeText(text)
        check(temp.renameTo(listFile))
    }
}
