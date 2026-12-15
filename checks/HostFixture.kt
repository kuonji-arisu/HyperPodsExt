package com.android.bluetooth.ble.app.fastconnect.airpods

import com.kuontech.hyperpodsext.Outcome
import com.kuontech.hyperpodsext.checkSessions
import com.kuontech.hyperpodsext.FastConnect

class AirpodsConstants {
    class AirPodsItem(val name: String, val type: String)
}
typealias Item = AirpodsConstants.AirPodsItem
class MiuiAirPodsFastConnectHelper {
    @JvmField var mSupportAirPodsAll: List<Item>? = listOf(Item("ANC", "1B20"))
    @JvmField var mSupportAirPodsModel: List<Item> = mSupportAirPodsAll!!
    @JvmField var mSupportAirPodsProModel: List<Item> = listOf(Item("Pro 3", "2720"))
    @JvmField var mSupportAirPodsMaxModel: List<Item> = emptyList()
    fun parseAirPodsJson() {}
}

fun main() {
    val h = MiuiAirPodsFastConnectHelper()
    checkSessions()
    com.kuontech.hyperpodsext.checkEntry()
    checkRollback()
    val owner = FastConnect.resolve(h.javaClass.classLoader)
    check(FastConnect.resolve(object : ClassLoader(h.javaClass.classLoader) {}) === owner)
    check(runCatching { FastConnect(String::class.java) }.isFailure)
    val adapter = FastConnect(owner)
    check(adapter.extend(h) == Outcome.ADDED)
    check(h.mSupportAirPodsAll!!.map { it.type } == listOf("1B20","3620"))
    val original = h.mSupportAirPodsAll!!
    check(adapter.extend(h) == Outcome.PRESENT && original === h.mSupportAirPodsAll)
    val official = Item("Official", "3620")
    h.mSupportAirPodsAll = listOf(official)
    h.mSupportAirPodsModel = emptyList()
    check(adapter.extend(h) == Outcome.ADDED && h.mSupportAirPodsModel.single() === official)
    h.mSupportAirPodsModel = listOf(official, official)
    check(adapter.extend(h) == Outcome.INVALID)
    h.mSupportAirPodsAll = emptyList()
    h.mSupportAirPodsModel = emptyList()
    h.mSupportAirPodsProModel = listOf(Item("Conflict","3620"))
    check(adapter.extend(h) == Outcome.INVALID && h.mSupportAirPodsAll!!.isEmpty())
    h.mSupportAirPodsProModel = emptyList()
    check(adapter.extend(h) == Outcome.INVALID && h.mSupportAirPodsModel.isEmpty())
    h.mSupportAirPodsAll = listOf(Item("blank", " "))
    check(adapter.extend(h) == Outcome.INVALID && h.mSupportAirPodsModel.isEmpty())
    h.mSupportAirPodsAll = null
    check(adapter.extend(h) == Outcome.INVALID && h.mSupportAirPodsModel.isEmpty())
    println("PASS: schema, delegating loader, identity, idempotence, duplicate, conflict, null")
}


fun checkRollback() {
    for (replaceCategory in listOf(false, true)) {
        val h = MiuiAirPodsFastConnectHelper()
        val saved = h.mSupportAirPodsModel
        val changed = listOf(Item("host reload", "1920"))
        val adapter = FastConnect(h.javaClass) { field, receiver, value ->
            if (field.name == "mSupportAirPodsAll") {
                if (replaceCategory) h.mSupportAirPodsModel = changed
                throw IllegalAccessException("second field")
            }
            field.set(receiver, value)
        }
        check(runCatching { adapter.extend(h) }.exceptionOrNull() is IllegalAccessException)
        check(h.mSupportAirPodsAll === saved)
        check(h.mSupportAirPodsModel === if (replaceCategory) changed else saved)
    }
    val h = MiuiAirPodsFastConnectHelper()
    val saved = h.mSupportAirPodsModel
    val replacement = listOf(Item("new version", "2720"))
    val adapter = FastConnect(h.javaClass) { field, receiver, value ->
        field.set(receiver, value)
        h.mSupportAirPodsAll = replacement
    }
    check(adapter.extend(h) == Outcome.INVALID)
    check(h.mSupportAirPodsAll === replacement && h.mSupportAirPodsModel === saved)
    h.mSupportAirPodsAll = saved
    val lateReload = FastConnect(h.javaClass) { field, receiver, value ->
        field.set(receiver, value)
        if (field.name == "mSupportAirPodsAll") h.mSupportAirPodsModel = replacement
    }
    check(lateReload.extend(h) == Outcome.INVALID)
    check(h.mSupportAirPodsAll === saved && h.mSupportAirPodsModel === replacement)
    println("PASS: failed second write restores original category and preserves concurrent host replacement")
}

