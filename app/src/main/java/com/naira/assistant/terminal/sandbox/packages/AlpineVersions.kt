package com.naira.assistant.terminal.sandbox.packages

/** Compares Alpine package version strings the way apk orders them. */
internal object AlpineVersions {

    /** Compare two Alpine-style package versions. Returns >0 if a > b, 0 if equal, <0 if a < b.
     *  Alpine version format: {version}-r{revision}  (e.g. "3.5.2-r1", "1.2.3_pre1-r0").
     *  -r{revision} is the package revision; if omitted, revision=0.
     *  The version part is split into tokens: digit runs vs non-digit runs.
     *  Tokens are compared numerically for digits, lexicographically for letters.
     *  '_' (underscore) acts as a separator with lower priority than '.'. */
    fun compare(a: String, b: String): Int {
        fun splitVersion(v: String): Pair<String, Int> {
            val ri = v.lastIndexOf("-r")
            val base = if (ri >= 0) v.substring(0, ri) else v
            val rev  = if (ri >= 0) v.substring(ri + 2).toIntOrNull() ?: 0 else 0
            return base to rev
        }
        fun tokenise(ver: String): List<String> {
            val tokens = mutableListOf<String>()
            var i = 0
            while (i < ver.length) {
                if (ver[i] == '.' || ver[i] == '_' || ver[i] == '-') {
                    tokens.add(ver[i].toString()); i++
                } else if (ver[i].isDigit()) {
                    val start = i; while (i < ver.length && ver[i].isDigit()) i++
                    tokens.add(ver.substring(start, i))
                } else {
                    val start = i; while (i < ver.length && !ver[i].isDigit() && ver[i] != '.' && ver[i] != '_' && ver[i] != '-') i++
                    tokens.add(ver.substring(start, i))
                }
            }
            return tokens
        }
        fun tokenWeight(token: String): Int = when {
            token == "~" -> -1
            token.startsWith("alpha") -> -4
            token.startsWith("beta")  -> -3
            token.startsWith("pre")   -> -2
            token.startsWith("rc")    -> -1
            else -> 0
        }
        fun compareToken(ta: String, tb: String): Int? {
            val aDig = ta.toIntOrNull()
            val bDig = tb.toIntOrNull()
            if (aDig != null && bDig != null) return aDig.compareTo(bDig)
            // letter tokens: compare pre-release suffixes first, then lexicographically
            val wa = tokenWeight(ta); val wb = tokenWeight(tb)
            if (wa != 0 || wb != 0) return wa.compareTo(wb)
            return ta.compareTo(tb)
        }

        val (baseA, revA) = splitVersion(a)
        val (baseB, revB) = splitVersion(b)

        val tokensA = tokenise(baseA)
        val tokensB = tokenise(baseB)
        val n = maxOf(tokensA.size, tokensB.size)
        for (idx in 0 until n) {
            val ta = tokensA.getOrElse(idx) { "" }
            val tb = tokensB.getOrElse(idx) { "" }
            if (ta == "_" && tb == "_") continue
            if (ta == "_") return -1   // _ has lower priority than anything except another _
            if (tb == "_") return 1
            if (ta == tb) continue
            val cmp = compareToken(ta, tb) ?: ta.compareTo(tb)
            if (cmp != 0) return cmp
        }
        return revA.compareTo(revB)
    }

}
