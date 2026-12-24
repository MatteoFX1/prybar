package app.prybar

import androidx.compose.ui.window.ComposeUIViewController
import app.prybar.core.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.cinterop.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.*
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController
import platform.WebKit.WKWebViewConfiguration
import platform.posix.uname
import platform.posix.utsname

/** Called from Swift. */
fun prybarScreen(): UIViewController {
    val phone = IosPhone()
    return ComposeUIViewController { App(phone) }
}

class IosPhone : Phone {
    override suspend fun read(grapheneosKeys: List<String>): Facts = withContext(Dispatchers.Main) {
        Facts(
            platform = Platform.IOS,
            model = modelCode(),
            maker = "Apple",
            os = UIDevice.currentDevice.systemVersion,
            secureChip = true,
            // iOS 27 has an official call for this, but it stops the app unless Apple grants a special permission.
            // A web view's default settings follow the phone's Lockdown Mode, and need no permission.
            shield = WKWebViewConfiguration().defaultWebpagePreferences.lockdownModeEnabled,
            passcode = if (LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)) null else Passcode.NONE,
        )
    }

    private fun modelCode(): String =
        NSProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] as? String ?: memScoped {
            val info = alloc<utsname>()
            uname(info.ptr)
            info.machine.toKString()
        }

    override suspend fun download(url: String): String = suspendCancellableCoroutine { waiting ->
        val request = NSMutableURLRequest(uRL = NSURL(string = url), cachePolicy = NSURLRequestReloadIgnoringLocalCacheData, timeoutInterval = 15.0)
        request.setValue("Prybar", forHTTPHeaderField = "User-Agent")
        val session = NSURLSession.sessionWithConfiguration(NSURLSessionConfiguration.ephemeralSessionConfiguration)
        val task = session.dataTaskWithRequest(request) { data, response, error ->
            val status = (response as? NSHTTPURLResponse)?.statusCode
            val text = data?.takeIf { it.length in 1uL..Lists.MAX_BYTES.toULong() }
                ?.bytes?.readBytes(data.length.toInt())?.decodeToString()
            if (error == null && status == 200L && text != null) waiting.resume(text)
            else waiting.resumeWithException(IllegalStateException("HTTP $status"))
        }
        waiting.invokeOnCancellation { task.cancel() }
        task.resume()
        session.finishTasksAndInvalidate()
    }

    override val calm get() = UIAccessibilityIsReduceMotionEnabled()

    private val listPath: String by lazy {
        val folder = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
        "$folder/known-risks.json"
    }

    override fun savedList(): String? = NSString.stringWithContentsOfFile(listPath, NSUTF8StringEncoding, null)

    override fun saveList(text: String) {
        check(NSString.create(string = text).writeToFile(listPath, true, NSUTF8StringEncoding, null))
    }
}
