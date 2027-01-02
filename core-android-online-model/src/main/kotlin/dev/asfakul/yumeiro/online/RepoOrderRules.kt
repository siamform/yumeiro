/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

/** Item 65 C (pure): the user's repository order. New repositories go to the end; removed ones drop out. */
object RepoOrderRules {
    fun ordered(all: List<String>, saved: List<String>): List<String> = saved.filter { it in all } + all.filter { it !in saved }

    fun moved(list: List<String>, url: String, by: Int): List<String> {
        val i = list.indexOf(url)
        val j = i + by
        if (i < 0 || j !in list.indices) return list
        return list.toMutableList().also { it[i] = list[j]; it[j] = url }
    }
}
