@file:Suppress("UNUSED_PARAMETER")
package android.content

import android.content.res.Resources
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import com.multilingo.app.i18n.Texts
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import platform.Foundation.NSBundle
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import kotlin.reflect.KClass

/** What the shared code asks of Android's Context, answered by iOS. */
open class Context {
    val applicationContext: Context get() = this
    val packageName: String get() = NSBundle.mainBundle.bundleIdentifier.orEmpty()
    val packageManager = PackageManager
    val contentResolver = ContentResolver
    val resources = Resources
    val filesDir: File by lazy { File(NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String).apply { mkdirs() } }
    val assets = Assets

    fun getString(id: Int, vararg args: Any): String = Texts.string(id, args)
    fun getSharedPreferences(name: String, mode: Int) = SharedPreferences(name)
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getSystemService(type: KClass<T>): T? = if (type == AccessibilityManager::class) AccessibilityManager as T else null

    /** Only the app's own page in Settings can be opened from here. */
    fun startActivity(intent: Intent) {
        if (intent.action != android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) throw ActivityNotFoundException()
        NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }

    /** The interface language is applied by Main.kt; nothing to wrap here. */
    fun createConfigurationContext(c: android.content.res.Configuration): Context = this

    companion object { const val MODE_PRIVATE = 0 }
}

object ContentResolver
class ActivityNotFoundException : Exception()

/** Files shipped inside the app (ios/bundle, made by tools/ios/bundle.py). */
object Assets {
    fun path(name: String) = NSBundle.mainBundle.resourcePath + "/bundle/" + name
    fun open(name: String): InputStream = File(path(name)).let { if (it.exists()) it.inputStream() else throw FileNotFoundException(name) }
}

class Intent(val action: String, val data: android.net.Uri? = null) {
    fun putExtra(name: String, value: Any?) = this
    fun getStringArrayListExtra(name: String): List<String>? = null
    fun addFlags(flags: Int) = this
    fun resolveActivity(pm: PackageManager): Any? = null
    companion object { const val FLAG_ACTIVITY_NEW_TASK = 1; const val ACTION_VIEW = "view" }
}

class SharedPreferences internal constructor(name: String) {
    private val store = NSUserDefaults(suiteName = "speako.$name")
    fun getString(key: String, fallback: String): String = store.stringForKey(key) ?: fallback
    fun getString(key: String, fallback: String?): String? = store.stringForKey(key) ?: fallback
    fun getBoolean(key: String, fallback: Boolean) = if (store.objectForKey(key) == null) fallback else store.boolForKey(key)
    fun getInt(key: String, fallback: Int) = if (store.objectForKey(key) == null) fallback else store.integerForKey(key).toInt()
    fun getLong(key: String, fallback: Long) = if (store.objectForKey(key) == null) fallback else store.integerForKey(key)
    fun edit() = Editor()

    inner class Editor {
        fun putString(key: String, v: String?) = apply { if (v == null) store.removeObjectForKey(key) else store.setObject(v, key) }
        fun putBoolean(key: String, v: Boolean) = apply { store.setBool(v, key) }
        fun putInt(key: String, v: Int) = apply { store.setInteger(v.toLong(), key) }
        fun putLong(key: String, v: Long) = apply { store.setInteger(v, key) }
        fun remove(key: String) = apply { store.removeObjectForKey(key) }
        fun clear() = apply { store.dictionaryRepresentation().keys.forEach { store.removeObjectForKey(it as String) } }
        fun apply() {}
    }
}
