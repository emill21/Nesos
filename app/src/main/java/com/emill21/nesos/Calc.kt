package com.emill21.nesos

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Works out sums typed on the calculator, like "12 × (3 + 4) − 10%". */
object Calc {
    private val mc = MathContext(24, RoundingMode.HALF_UP)

    class DivideByZero : Exception()

    /** The answer, or null if [text] isn't a finished sum. Throws [DivideByZero]. */
    fun eval(text: String): BigDecimal? {
        // Ignore an operator that's still waiting for its number, and close open brackets.
        var s = text.trimEnd('+', '−', '×', '÷', '(', '.')
        if (s.none { it.isDigit() }) return null
        s += ")".repeat((s.count { it == '(' } - s.count { it == ')' }).coerceAtLeast(0))
        val p = Parser(s)
        return try {
            val v = p.sum()
            if (p.i == s.length) v else null
        } catch (e: DivideByZero) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private class Parser(val s: String) {
        var i = 0
        /** True if the last [product] was only a percentage, like the 10% in 50 + 10%. */
        var percent = false

        fun sum(): BigDecimal {
            var v = product()
            while (i < s.length && (s[i] == '+' || s[i] == '−')) {
                val plus = s[i++] == '+'
                var r = product()
                if (percent) r = v.multiply(r, mc)
                v = if (plus) v.add(r, mc) else v.subtract(r, mc)
            }
            percent = false
            return v
        }

        fun product(): BigDecimal {
            var v = signed()
            var only = percent
            while (i < s.length && s[i] != '+' && s[i] != '−' && s[i] != ')') {
                val divide = s[i] == '÷'
                if (divide || s[i] == '×') i++ // otherwise 2(3) means 2 × 3
                val r = signed()
                only = false
                if (divide && r.signum() == 0) throw DivideByZero()
                v = if (divide) v.divide(r, mc) else v.multiply(r, mc)
            }
            percent = only
            return v
        }

        fun signed(): BigDecimal {
            if (s[i] == '−') {
                i++
                return signed().negate()
            }
            var v = if (s[i] == '(') {
                i++
                sum().also { require(s[i++] == ')') }
            } else {
                val from = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                BigDecimal(s.substring(from, i))
            }
            percent = false
            while (i < s.length && s[i] == '%') {
                i++
                v = v.divide(BigDecimal(100), mc)
                percent = true
            }
            return v
        }
    }

    /** The answer as people write it: no trailing zeros, commas in long numbers. */
    fun show(v: BigDecimal, commas: Boolean = true): String {
        val r = v.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (r.signum() == 0) return "0"
        if (r.precision() - r.scale() > 15 || r.precision() - r.scale() < -8) return r.toString().replace("E+", "e").replace("E", "e")
        val t = r.abs().toPlainString()
        val whole = t.substringBefore('.')
        val rest = if ('.' in t) "." + t.substringAfter('.') else ""
        val grouped = if (commas) whole.reversed().chunked(3).joinToString(",").reversed() else whole
        return (if (r.signum() < 0) "−" else "") + grouped + rest
    }

    /** Adds [key] to what's typed so far, skipping presses that would make no sense. */
    fun press(text: String, key: String): String {
        val last = text.lastOrNull()
        val ops = "+−×÷"
        return when (key) {
            "( )" -> {
                val open = text.count { it == '(' } - text.count { it == ')' }
                if (open > 0 && last != null && (last.isDigit() || last == ')' || last == '%')) "$text)" else "$text("
            }
            "." -> {
                val number = text.takeLastWhile { it.isDigit() || it == '.' }
                if ('.' in number) text else if (number.isEmpty()) "${text}0." else "$text."
            }
            "%" -> if (last != null && (last.isDigit() || last == ')')) "$text%" else text
            in ops.map { it.toString() } -> when {
                last == null || last == '(' -> if (key == "−") "$text−" else text
                last in ops -> {
                    val base = text.trimEnd('+', '−', '×', '÷')
                    if (base.isEmpty() || base.last() == '(') text
                    else if (key == "−" && (last == '×' || last == '÷')) "$text−" else base + key
                }
                else -> text.trimEnd('.') + key
            }
            else -> if (last == '%' || last == ')') "$text×$key" else text + key
        }
    }
}
