package com.vishruth.linq.update

/**
 * A version `X.Y.Z` with an optional pre-release (`1.2.3-dev`, `1.2.3-rc.1`), ordered by SemVer 2.0 precedence:
 * numbers compare numerically (1.2.10 > 1.2.2), and a pre-release is lower than the release itself. Build metadata
 * (`+abc`) is accepted and ignored. [parse] returns null for anything else, so a strange tag can never crash a check.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int {
        compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
        compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
        compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }
        return comparePreRelease(preRelease, other.preRelease)
    }

    override fun toString(): String = "$major.$minor.$patch" + if (preRelease.isEmpty()) "" else "-" + preRelease.joinToString(".")

    companion object {
        private const val NUMBER = "(0|[1-9][0-9]*)"
        private const val IDENTIFIER = "[0-9A-Za-z-]+"
        private val pattern = Regex("^[vV]?$NUMBER\\.$NUMBER\\.$NUMBER(?:-($IDENTIFIER(?:\\.$IDENTIFIER)*))?(?:\\+$IDENTIFIER(?:\\.$IDENTIFIER)*)?$")

        /** Parses `1.2.3`, `v1.2.3`, `V1.2.3-dev` or `1.2.3+build`; null for any other format or an out-of-range number. */
        fun parse(text: String?): SemanticVersion? {
            val match = text?.trim()?.let { pattern.matchEntire(it) } ?: return null
            val (major, minor, patch) = (1..3).map { match.groupValues[it].toIntOrNull() ?: return null }
            val preRelease = match.groupValues[4].takeIf { it.isNotEmpty() }?.split('.').orEmpty()
            return SemanticVersion(major, minor, patch, preRelease)
        }

        private fun comparePreRelease(a: List<String>, b: List<String>): Int {
            // A release sorts above any of its pre-releases: 1.2.3 > 1.2.3-dev.
            if (a.isEmpty() && b.isEmpty()) return 0
            if (a.isEmpty()) return 1
            if (b.isEmpty()) return -1
            for (index in 0 until minOf(a.size, b.size)) {
                val result = compareIdentifier(a[index], b[index])
                if (result != 0) return result
            }
            return compareValues(a.size, b.size)
        }

        /** Numeric identifiers compare numerically and sort before alphanumeric ones, which compare as ASCII. */
        private fun compareIdentifier(a: String, b: String): Int {
            val numberA = a.toLongOrNull()
            val numberB = b.toLongOrNull()
            return when {
                numberA != null && numberB != null -> compareValues(numberA, numberB)
                numberA != null -> -1
                numberB != null -> 1
                else -> a.compareTo(b)
            }
        }
    }
}
