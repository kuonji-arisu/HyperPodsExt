package android.app

open class Service
class AppComponentFactory {
    fun instantiateService(loader: ClassLoader, name: String, intent: android.content.Intent): Service =
        error("fixture must dispatch via the captured interceptor")
}
