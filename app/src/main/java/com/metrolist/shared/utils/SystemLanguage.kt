package com.metrolist.shared.utils

import java.util.Locale

fun getSystemLanguage(): String = Locale.getDefault().language

internal fun systemCountryCode(): String = Locale.getDefault().country.ifBlank { "US" }
