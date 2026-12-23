package com.mobinshr.huaweinews

object AppVersion {
    private val pattern = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)$")

    fun compare(left: String, right: String): Int {
        val a = parse(left) ?: return 0
        val b = parse(right) ?: return 0
        for (index in 0..2) {
            val result = a[index].compareTo(b[index])
            if (result != 0) return result
        }
        return 0
    }

    private fun parse(value: String): List<Int>? {
        val match = pattern.matchEntire(value.trim()) ?: return null
        return (1..3).map { match.groupValues[it].toIntOrNull() ?: return null }
    }
}
