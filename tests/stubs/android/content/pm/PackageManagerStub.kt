// TEST-ONLY Android stub — never ship in the app.
package android.content.pm
class PackageInfo
open class PackageManager {
    class NameNotFoundException : Exception()
    open fun getPackageInfo(name: String, flags: Int): PackageInfo = throw NameNotFoundException()
}
