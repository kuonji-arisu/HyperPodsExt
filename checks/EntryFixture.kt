package com.kuontech.hyperpodsext

import android.app.AppComponentFactory
import android.app.Service
import com.android.bluetooth.ble.app.fastconnect.MiuiFastConnectService
import com.android.bluetooth.ble.app.fastconnect.airpods.MiuiAirPodsFastConnectHelper
import com.android.bluetooth.ble.app.fastconnect.airpods.Item
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.*
import io.github.libxposed.api.XposedModuleInterface.*
import io.github.libxposed.api.error.HookFailedError
import java.lang.reflect.Method
import java.lang.reflect.Proxy

private const val HOST = "com.xiaomi.bluetooth"

private inline fun <reified T> proxy(crossinline act: (String, Array<out Any?>) -> Any?): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        act(method.name, args ?: emptyArray())
    } as T

/** Real libxposed 102 wrapper, synthetic dispatcher. No Android or ART execution. */
private class Dispatch(private val failAt: String? = null) {
    val hooks = mutableMapOf<String, Hooker>()
    private val entry = Entry()
    private val factory = AppComponentFactory()

    init {
        entry.attachFramework(proxy<XposedInterface> { method, args ->
            when (method) {
                "log" -> null
                "hook" -> {
                    val name = (args[0] as Method).name
                    proxy<HookBuilder> { op, params ->
                        check(op == "intercept")
                        if (name == failAt) throw HookFailedError("injected")
                        check(hooks.put(name, params[0] as Hooker) == null)
                        proxy<HookHandle> { action, _ ->
                            check(action == "unhook")
                            hooks.remove(name)
                            null
                        }
                    }
                }
                else -> error(method)
            }
        }, {})
    }

    fun start(process: String = HOST) {
        entry.onModuleLoaded(proxy<ModuleLoadedParam> { op, _ ->
            check(op == "getProcessName")
            process
        })
    }

    fun ready(pkg: String = HOST) {
        entry.onPackageReady(proxy<PackageReadyParam> { op, _ ->
            when (op) {
                "getPackageName" -> pkg
                "getAppComponentFactory" -> factory
                "getClassLoader" -> javaClass.classLoader
                else -> error(op)
            }
        })
    }

    private var argReads = 0

    fun call(name: String, owner: Any? = null, arg: String? = null, original: () -> Any?): Any? {
        var count = 0
        val chain = proxy<Chain> { op, _ ->
            when (op) {
                "getThisObject" -> owner
                "getArg" -> { argReads++; arg }
                "proceed" -> { count++; original() }
                else -> error(op)
            }
        }
        return try { hooks.getValue(name).intercept(chain) } finally { check(count == 1) }
    }

    fun verify(enabled: Boolean) {
        for (name in listOf("checkSupportAirPods", "isSupportConnectL2cap", "isSupportBasicNoise", "isSupportEarDetection")) {
            check(call(name, arg = "3620") { false } == enabled)
            val before = argReads
            check(call(name, arg = "1B20") { true } == true)
            check(call(name, arg = "2720") { true } == true)
            check(argReads == before)
            check(call(name, arg = "1B20") { false } == false)
            check(call(name, arg = null) { false } == false)
        }
    }
}

fun checkEntry() {
    Dispatch().apply { start("$HOST:ui"); ready(); check(hooks.isEmpty()) }
    for (name in listOf("checkSupportAirPods", "isSupportConnectL2cap", "instantiateService", "parseAirPodsJson")) {
        Dispatch(name).apply {
            start()
            ready()
            if (name == "parseAirPodsJson") call("instantiateService") { MiuiFastConnectService() }
            check(hooks.isEmpty())
        }
    }
    val controls = listOf("isSupportBasicNoise", "isSupportEarDetection")
    for (failed in controls) Dispatch(failed).apply {
        start()
        ready()
        check(failed !in hooks)
        call("instantiateService") { MiuiFastConnectService() }
        call("parseAirPodsJson", MiuiAirPodsFastConnectHelper()) { null }
        check(call("isSupportConnectL2cap", arg = "3620") { false } == true)
        check(call(controls.single { it != failed }, arg = "3620") { false } == true)
    }
    Dispatch().apply {
        start()
        ready("other")
        check(hooks.isEmpty())
        ready()
        ready()
        verify(false)
        call("instantiateService") { Service() }
        check(hooks.size == 5)
        repeat(2) { call("instantiateService") { MiuiFastConnectService() } }
        check(hooks.size == 6)
        verify(false)
        val helper = MiuiAirPodsFastConnectHelper()
        fun parse() = call("parseAirPodsJson", helper) { verify(false); null }
        parse()
        verify(true)
        check(helper.mSupportAirPodsAll!!.map { it.type } == listOf("1B20", "3620"))
        parse()
        check(helper.mSupportAirPodsModel.size == 2)
        helper.mSupportAirPodsProModel = listOf(Item("conflict", "3620"))
        parse()
        verify(false)
        helper.mSupportAirPodsProModel = emptyList()
        parse()
        verify(true)
        val fault = IllegalStateException("host")
        check(runCatching { call("parseAirPodsJson", helper) { throw fault } }.exceptionOrNull() === fault)
        verify(false)
    }
    println("PASS: Entry scope, four required failures, independent ANC/wear failures, binding, queries, reload and host exception")
}
