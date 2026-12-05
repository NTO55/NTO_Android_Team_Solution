package ru.nto.guestmanagement.mobile.ui.refresh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/** Не допускает параллельных обновлений. cancel() отменяет текущую задачу. */
class RefreshGate {
    private val lock = Any()
    private var active: Job? = null

    fun launch(scope: CoroutineScope, block: suspend () -> Unit): Job? = synchronized(lock) {
        if (active?.isActive == true) return@synchronized null
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                val completed = coroutineContext[Job]
                synchronized(lock) {
                    if (active === completed) active = null
                }
            }
        }
        active = job
        job.start()
        job
    }

    fun cancel() {
        synchronized(lock) {
            active?.cancel()
            active = null
        }
    }
}
