package com.sabonim.timespan.platform.system

/**
 * Письмо «Написать нам» — уже на языке приложения. Почтовой программы нет — страница
 * [fallbackUrl] на сайте (как на Android, SystemScreens.email).
 */
data class FeedbackEmail(val address: String, val subject: String, val body: String, val fallbackUrl: String)

/**
 * Адрес для писем из приложения (решение пользователя 19.12.2026: письмом, как на Android,
 * этот адрес; репозиторий открытый — адрес виден всем, пользователь согласен).
 */
const val FEEDBACK_ADDRESS = "a.sabonim@hotmail.com"

/**
 * Ссылка «mailto:» с темой и текстом: «mailto:адрес?subject=…&body=…», пробелы и
 * переводы строк — %-кодами (developer.apple.com/library/archive/featuredarticles/
 * iPhoneURLScheme_Reference/MailLinks/MailLinks.html, прочитано 19.12.2026; формат — RFC 2368).
 */
fun mailtoUrl(email: FeedbackEmail): String =
    "mailto:${email.address}?subject=${percentEncode(email.subject)}&body=${percentEncode(email.body)}"

/** Всё, кроме букв A–Z, цифр и «-._~», — байтами UTF-8 в виде %XX. */
internal fun percentEncode(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val b = byte.toInt() and 0xFF
        val ch = b.toChar()
        if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in "-._~") {
            append(ch)
        } else {
            append('%')
            append(HEX[b shr 4])
            append(HEX[b and 0xF])
        }
    }
}

private const val HEX = "0123456789ABCDEF"

/**
 * Открыть почтовую программу телефона с готовым письмом; нет её — страницу сайта;
 * не открылось и это — [onFailed] (сообщение «не удалось открыть»).
 */
expect fun openEmail(email: FeedbackEmail, onFailed: () -> Unit)

/** Модель телефона и версия системы — внизу письма, чтобы понять, где ошибка. */
expect fun deviceInfo(): Pair<String, String>
