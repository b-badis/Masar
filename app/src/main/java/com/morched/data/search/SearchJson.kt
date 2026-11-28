package com.morched.data.search

import kotlinx.serialization.json.Json

internal val SearchJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}
