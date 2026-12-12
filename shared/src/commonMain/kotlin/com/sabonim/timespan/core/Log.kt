package com.sabonim.timespan.core

/**
 * Замена `android.util.Log`: те же [w] и [e]. Пока — просто печать в консоль
 * (в Xcode её видно); личных данных в сообщения не пишем — правило Android-версии.
 */
object Log {
    fun w(tag: String, msg: String, e: Throwable? = null) = print("W", tag, msg, e)

    fun e(tag: String, msg: String, e: Throwable? = null) = print("E", tag, msg, e)

    private fun print(level: String, tag: String, msg: String, e: Throwable?) {
        println("$level/$tag: $msg" + (e?.let { " — $it" } ?: ""))
    }
}
