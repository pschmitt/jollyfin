package dev.pschmitt.jellyfin

import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * An implementation of the interface [T] that answers the calls in [answers] (method name to
 * answer) and returns nothing, or an empty flow or list, for all others.
 */
internal inline fun <reified T : Any> stub(vararg answers: Pair<String, (List<Any?>) -> Any?>): T {
    val byName = answers.toMap()
    val handler = InvocationHandler { proxy, method, arguments ->
        val answer = byName[method.name]
        when {
            answer != null -> answer(arguments.orEmpty().toList())
            method.name == "hashCode" -> System.identityHashCode(proxy)
            method.name == "equals" -> proxy === arguments?.first()
            method.name == "toString" -> "stub"
            Flow::class.java.isAssignableFrom(method.returnType) -> emptyFlow<Any>()
            List::class.java.isAssignableFrom(method.returnType) -> emptyList<Any>()
            method.returnType == Boolean::class.javaPrimitiveType -> false
            method.returnType == Int::class.javaPrimitiveType -> 0
            method.returnType == Long::class.javaPrimitiveType -> 0L
            else -> null
        }
    }
    return Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java), handler) as T
}
