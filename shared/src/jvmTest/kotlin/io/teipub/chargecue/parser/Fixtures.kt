package io.teipub.chargecue.parser

internal fun fixture(path: String): String =
    checkNotNull(object {}.javaClass.getResource("/fixtures/$path")) { "fixture 없음: $path" }.readText()
