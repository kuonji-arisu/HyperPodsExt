package com.kuontech.hyperpodsext

import io.github.libxposed.api.error.XposedFrameworkError

internal typealias Detach = () -> Unit

/** Installation and parser state are serialized. Queries read one volatile flag. */
internal class HookSession(private val report: (String) -> Unit) {
    class Binding(val owner: Class<*>) {
        var detach: Detach? = null
        var parsing = false
        var last: Outcome? = null
    }

    private val host = mutableListOf<Detach>()
    private var binding: Binding? = null
    private var stopped = false
    @Volatile private var ready = false

    fun supports(type: Any?) = ready && type == AirPods5.TYPE

    @Synchronized
    fun install(register: MutableList<Detach>.() -> Unit) {
        if (stopped || host.isNotEmpty()) return
        if (!attempt("host") { host.register() }) stop()
        else report("Host ready")
    }

    @Synchronized
    fun bind(owner: Class<*>, register: (Binding) -> Detach) {
        if (stopped || host.isEmpty() || binding?.owner === owner) return
        ready = false
        val old = binding
        binding = null
        if (old != null && !attempt("detach plugin") { old.detach?.invoke() }) {
            stop()
            return
        }
        val next = Binding(owner)
        if (!attempt("plugin") { next.detach = register(next) }) {
            stop()
            return
        }
        binding = next
        report("FastConnect ready")
    }

    @Synchronized
    fun stop() {
        if (stopped) return
        stopped = true
        ready = false
        val old = binding
        binding = null
        attempt("detach plugin") { old?.detach?.invoke() }
        for (undo in host.asReversed()) attempt("detach host", undo)
        host.clear()
    }

    @Synchronized
    private fun begin(token: Binding): Boolean {
        if (binding !== token) return false
        ready = false
        if (token.parsing) {
            report("Overlapping parses, disabled")
            stop()
            return false
        }
        token.parsing = true
        return true
    }

    fun <T> parse(token: Binding, original: () -> T, update: () -> Outcome): T {
        if (!begin(token)) return original()
        var completed = false
        try {
            val result = original()
            completed = true
            return result
        } finally {
            finish(token, if (completed) update else null)
        }
    }

    @Synchronized
    private fun finish(token: Binding, update: (() -> Outcome)?) {
        try {
            if (binding !== token || update == null) return
            attempt("models") {
                val outcome = update()
                if (binding !== token) return@attempt
                ready = outcome != Outcome.INVALID
                if (token.last != outcome) report(outcome.message)
                token.last = outcome
            }
        } finally {
            token.parsing = false
        }
    }

    fun attempt(stage: String, action: () -> Unit): Boolean {
        val problem = try {
            action()
            return true
        } catch (failure: XposedFrameworkError) {
            failure
        } catch (failure: LinkageError) {
            failure
        } catch (failure: Exception) {
            failure
        }
        report("$stage failed: ${problem.javaClass.simpleName}")
        return false
    }
}
