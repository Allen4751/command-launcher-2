package com.example.data

import com.example.domain.SearchItem
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Lightweight, zero-dependency recursive-descent arithmetic evaluator for Spotlight-style
 * instant calculations inside the App Drawer search bar (e.g. `24*7`, `(120+45)/3`, `2^8`).
 */
object CalculatorEvaluator {

    private val allowedChars = Regex("^[0-9+\\-*/%^().\\s×÷]+$")
    private val hasOperator = Regex("[+\\-*/%^×÷]")

    fun evaluate(raw: String): SearchItem.CalculatorResult? {
        val cleaned = raw.trim()
            .replace('×', '*')
            .replace('÷', '/')
        if (cleaned.length < 3 || !allowedChars.matches(cleaned) || !hasOperator.containsMatchIn(cleaned)) {
            return null
        }
        return runCatching {
            val parser = Parser(cleaned.replace(" ", ""))
            val value = parser.parseExpression()
            if (!parser.isAtEnd() || value.isNaN() || value.isInfinite()) return null
            val formatted = BigDecimal.valueOf(value)
                .setScale(6, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
            SearchItem.CalculatorResult(
                expression = raw.trim(),
                formattedResult = formatted
            )
        }.getOrNull()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length

        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        private fun eat(ch: Char): Boolean {
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+') -> x + parseTerm()
                    eat('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseUnary()
            while (true) {
                x = when {
                    eat('*') -> x * parseUnary()
                    eat('/') -> x / parseUnary()
                    eat('%') -> x % parseUnary()
                    else -> return x
                }
            }
        }

        // A leading sign applies after powers, so -2^2 is -4.
        private fun parseUnary(): Double {
            if (eat('+')) return parseUnary()
            if (eat('-')) return -parseUnary()
            return parsePower()
        }

        private fun parsePower(): Double {
            var x = parseFactor()
            if (eat('^')) {
                x = x.pow(parseUnary())
            }
            return x
        }

        private fun parseFactor(): Double {
            val start = pos
            return if (eat('(')) {
                val x = parseExpression()
                if (!eat(')')) error("Missing closing paren")
                x
            } else {
                while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                if (start == pos) error("Unexpected token")
                s.substring(start, pos).toDouble()
            }
        }
    }
}
