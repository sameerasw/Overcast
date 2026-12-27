package com.sameerasw.overcast.supporter

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// Hash parameters must match tools/build_early_orders.py.
internal object EarlyOrders {
    private const val ASSET = "early_orders.txt"
    private const val SALT = "overcast-early-orders"
    private const val ITERATIONS = 200_000
    private const val KEY_BITS = 128
    private const val ORDER_DIGITS = 17

    fun available(context: Context): Boolean = load(context).isNotEmpty()

    fun isComplete(orderNumber: String): Boolean = digits(orderNumber).length == ORDER_DIGITS

    fun format(orderNumber: String): String {
        val digits = digits(orderNumber)
        return "GPA.${digits.take(4)}-${digits.substring(4, 8)}-${digits.substring(8, 12)}-${digits.drop(12)}"
    }

    suspend fun contains(context: Context, orderNumber: String): Boolean = withContext(Dispatchers.Default) {
        isComplete(orderNumber) && hash(digits(orderNumber)) in load(context)
    }

    private fun digits(orderNumber: String) = orderNumber.filter { it in '0'..'9' }

    private fun load(context: Context): Set<String> = try {
        context.assets.open(ASSET).bufferedReader().useLines { lines -> lines.filter { it.isNotBlank() }.toSet() }
    } catch (_: IOException) {
        emptySet()
    }

    private fun hash(digits: String): String {
        val spec = PBEKeySpec(digits.toCharArray(), SALT.toByteArray(), ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            .joinToString("") { "%02x".format(it) }
    }
}
