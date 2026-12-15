package com.kuontech.hyperpodsext

import io.github.libxposed.api.error.HookFailedError
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

private fun checkConcurrentReload() {
    val session = HookSession {}
    session.install { add {} }
    lateinit var token: HookSession.Binding
    session.bind(String::class.java) { binding ->
        token = binding
        val release: Detach = {}
        release
    }
    val entered = CountDownLatch(1)
    val resume = CountDownLatch(1)
    val first = FutureTask {
        session.parse(token, {
            entered.countDown()
            check(resume.await(5, TimeUnit.SECONDS))
            "first"
        }) { error("overlapping publication") }
    }
    Thread(first).start()
    try {
        check(entered.await(5, TimeUnit.SECONDS))
        val result = session.parse(token, { "second" }) { error("concurrent publication") }
        check(result == "second")
    } finally {
        resume.countDown()
    }
    check(first.get(5, TimeUnit.SECONDS) == "first")
    check(!session.supports("3620"))
}

fun checkSessions() {
    checkConcurrentReload()
    for (failure in 1..3) {
        val undone = mutableListOf<Int>()
        val session = HookSession {}
        session.install {
            for (i in 1..3) {
                if (i == failure) throw HookFailedError("fixture")
                add { undone.add(i); if (i == 2) error("cleanup") }
            }
        }
        check(undone == (1 until failure).reversed().toList())
        check(!session.supports("3620"))
    }

    val events = mutableListOf<String>()
    val session = HookSession { events.add(it) }
    session.install { add { events.add("host removed") } }
    session.install { error("duplicate host") }
    check(!session.supports("3620"))
    var first: HookSession.Binding? = null
    session.bind(String::class.java) { token ->
        first = token
        { events.add("old removed"); Unit }
    }
    val old = checkNotNull(first)
    session.bind(String::class.java) { error("duplicate class") }
    check(!session.supports("3620"))
    var calls = 0
    session.parse(old, { calls++ }) { Outcome.ADDED }
    check(calls == 1 && session.supports("3620"))
    check(!session.supports("1B20") && !session.supports(null))
    session.parse(old, { check(!session.supports("3620")) }) { Outcome.INVALID }
    check(!session.supports("3620"))
    session.parse(old, {}) { Outcome.PRESENT }
    val hostFailure = IllegalStateException("host")
    val thrown = runCatching {
        session.parse(old, { calls++; throw hostFailure }) { error("unexpected update") }
    }.exceptionOrNull()
    check(thrown === hostFailure && calls == 2 && !session.supports("3620"))
    session.parse(old, {}) { throw LinkageError("drift") }
    check(!session.supports("3620"))

    var next: HookSession.Binding? = null
    session.parse(old, {
        session.bind(Int::class.java) { token ->
            next = token
            { throw HookFailedError("cannot detach") }
        }
    }) { error("stale completion") }
    check("old removed" in events && !session.supports("3620"))
    val active = checkNotNull(next)
    session.parse(active, {}) { Outcome.ADDED }
    session.parse(old, { calls++ }) { error("stale callback") }
    check(calls == 3 && session.supports("3620"))
    session.bind(Long::class.java) { error("dirty state") }
    check(!session.supports("3620") && "host removed" in events)
    val failureEvents = mutableListOf<String>()
    val broken = HookSession { failureEvents.add(it) }
    broken.install { add { failureEvents.add("undo") } }
    broken.bind(String::class.java) { throw HookFailedError("missing plugin") }
    check("undo" in failureEvents && !broken.supports("3620"))

    val overlapping = HookSession {}
    overlapping.install { add {} }
    lateinit var token: HookSession.Binding
    overlapping.bind(String::class.java) { b ->
        token = b
        val release: () -> Unit = {}
        release
    }
    overlapping.parse(token, {
        overlapping.parse(token, { calls++ }) { error("nested publication") }
    }) { error("stale outer publication") }
    check(calls == 4 && !overlapping.supports("3620"))
    println("PASS: install failures, partial cleanup, reload, original exceptions, stale callbacks")
}

