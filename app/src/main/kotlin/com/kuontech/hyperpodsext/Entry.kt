package com.kuontech.hyperpodsext

import android.app.Service
import android.content.Intent
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.reflect.Method
import java.lang.reflect.Modifier

class Entry : XposedModule() {
    private var session: HookSession? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        if (param.processName == HOST) {
            session = HookSession { message -> log(Log.INFO, "HyperPodsExt", message) }
        }
    }

    override fun onPackageReady(param: PackageReadyParam) {
        val current = session ?: return
        if (param.packageName != HOST) return
        current.install {
            val loader = param.classLoader
            val provider = loader.loadClass(PROVIDER)
            val config = loader.loadClass(CONFIG)
            val create = param.appComponentFactory.javaClass.getMethod(
                "instantiateService",
                ClassLoader::class.java, String::class.java, Intent::class.java)
            require(create.returnType == Service::class.java && !Modifier.isStatic(create.modifiers))

            add(extend(current, provider, "checkSupportAirPods", static = false))
            add(extend(current, config, "isSupportConnectL2cap"))
            add(watchService(current, create))
            // Settings controls are optional. A ROM without them can still report battery.
            for (method in listOf("isSupportBasicNoise", "isSupportEarDetection")) {
                current.attempt(method) { add(extend(current, config, method)) }
            }
        }
    }

    private fun extend(current: HookSession, owner: Class<*>, name: String, static: Boolean = true): Detach {
        val method = owner.getDeclaredMethod(name, String::class.java)
        require(method.returnType == Boolean::class.javaPrimitiveType)
        require(Modifier.isStatic(method.modifiers) == static)
        val handle = hook(method).intercept { chain ->
            val supported = chain.proceed() as Boolean
            supported || current.supports(chain.getArg(0))
        }
        return handle::unhook
    }

    private fun watchService(current: HookSession, create: Method): Detach {
        val handle = hook(create).intercept { chain ->
            val service = chain.proceed()
            if (service != null && service.javaClass.name == SERVICE) {
                val resolved = current.attempt("resolve") {
                    val owner = FastConnect.resolve(checkNotNull(service.javaClass.classLoader))
                    current.bind(owner) { token -> hookParser(current, token) }
                }
                if (!resolved) current.stop()
            }
            service
        }
        return handle::unhook
    }

    private fun hookParser(current: HookSession, token: HookSession.Binding): Detach {
        val adapter = FastConnect(token.owner)
        val handle = hook(adapter.parse).intercept { chain ->
            current.parse(token, { chain.proceed() }) {
                adapter.extend(checkNotNull(chain.thisObject))
            }
        }
        return handle::unhook
    }

    private companion object {
        const val HOST = "com.xiaomi.bluetooth"
        const val CONFIG = "com.xiaomi.bluetooth.modules.airlibrary.utils.Config"
        const val PROVIDER =
            "com.android.bluetooth.ble.app.headset.miuibluetoothprovider.MiuiBluetoothContentProvider"
        const val SERVICE = "com.android.bluetooth.ble.app.fastconnect.MiuiFastConnectService"
    }
}
