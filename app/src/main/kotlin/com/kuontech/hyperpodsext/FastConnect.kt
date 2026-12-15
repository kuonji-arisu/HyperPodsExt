package com.kuontech.hyperpodsext

import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** Resolve the 1.14 plugin schema once per defining class. */
internal class FastConnect(
    private val helper: Class<*>,
    private val write: (Field, Any, List<*>) -> Unit = Field::set
) {
    private val item = Class.forName(PREFIX + "AirpodsConstants\$AirPodsItem", false, helper.classLoader)
    private val constructor = item.getConstructor(String::class.java, String::class.java)
    private val getType = item.getMethod("getType").also {
        require(it.returnType == String::class.java && !Modifier.isStatic(it.modifiers))
    }
    private fun field(name: String) = helper.getField("mSupportAirPods" + name).also {
        require(it.type == List::class.java && !Modifier.isStatic(it.modifiers))
        if (name == "All" || name == "Model") require(!Modifier.isFinal(it.modifiers))
    }

    private val all = field("All")
    private val standard = field("Model")
    private val pro = field("ProModel")
    private val max = field("MaxModel")
    val parse = helper.getDeclaredMethod("parseAirPodsJson").also {
        require(it.returnType == Void.TYPE && !Modifier.isStatic(it.modifiers))
    }

    private class Table(val entries: List<*>, val count: Int, val existing: Any?)

    private fun Field.read(owner: Any): Table? {
        val rows = get(owner) as? List<*> ?: return null
        var found: Any? = null
        var count = 0
        for (row in rows) {
            if (!item.isInstance(row)) return null
            val id = getType.invoke(row) as? String ?: return null
            if (id.isBlank()) return null
            if (id == AirPods5.TYPE) {
                found = row
                count++
            }
        }
        return Table(rows, count, found)
    }

    fun extend(owner: Any): Outcome {
        val total = all.read(owner) ?: return Outcome.INVALID
        if (total.entries.isEmpty()) return Outcome.INVALID
        val normal = standard.read(owner) ?: return Outcome.INVALID
        val pros = pro.read(owner) ?: return Outcome.INVALID
        val headphones = max.read(owner) ?: return Outcome.INVALID
        val decision = AirPods5.classify(total.count, normal.count, pros.count, headphones.count)
        if (decision == Outcome.INVALID) return decision
        fun unchanged(expected: List<*>, expectedAll: List<*> = total.entries): Boolean =
            all.get(owner) === expectedAll && standard.get(owner) === expected &&
                pro.get(owner) === pros.entries && max.get(owner) === headphones.entries
        if (decision == Outcome.PRESENT) {
            return if (unchanged(normal.entries)) decision else Outcome.INVALID
        }
        val target = total.existing ?: normal.existing ?: constructor.newInstance(AirPods5.NAME, AirPods5.TYPE)
        fun Table.patch() = if (existing != null) null else ArrayList<Any?>(entries).apply { add(target) }
        val category = normal.patch()
        val catalog = total.patch()
        // Publish category first. Host readers do not share our lock.
        if (!unchanged(normal.entries)) return Outcome.INVALID
        var committed = false
        try {
            if (category != null) write(standard, owner, category)
            if (!unchanged(category ?: normal.entries)) return Outcome.INVALID
            if (catalog != null) write(all, owner, catalog)
            if (!unchanged(category ?: normal.entries, catalog ?: total.entries)) return Outcome.INVALID
            committed = true
        } finally {
            if (!committed && catalog != null && all.get(owner) === catalog) {
                all.set(owner, total.entries)
            }
            if (!committed && category != null && standard.get(owner) === category) {
                standard.set(owner, normal.entries)
            }
        }
        return Outcome.ADDED
    }

    companion object {
        private const val PREFIX = "com.android.bluetooth.ble.app.fastconnect.airpods."
        fun resolve(loader: ClassLoader): Class<*> = loader.loadClass(PREFIX + "MiuiAirPodsFastConnectHelper")
    }
}



