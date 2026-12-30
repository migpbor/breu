package dev.migpbor.breu.modules.tasks

import dev.migpbor.breu.UiTestSources
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** [UiTestSources.dispatcher], which can keep the work of a source waiting, so that a test does something meanwhile. */
internal class HeldDispatcher : CoroutineDispatcher() {
    private val main = UiTestSources.dispatcher
    private val waiting = ConcurrentLinkedQueue<Pair<CoroutineContext, Runnable>>()

    @Volatile
    private var holds = false

    val isHolding
        get() = waiting.isNotEmpty()

    fun hold() {
        holds = true
    }

    fun release() {
        holds = false
        while (true) {
            val (context, block) = waiting.poll() ?: return
            main.dispatch(context, block)
        }
    }

    override fun isDispatchNeeded(context: CoroutineContext) = holds || main.isDispatchNeeded(context)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (holds) waiting += context to block else main.dispatch(context, block)
    }
}
