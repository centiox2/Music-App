package com.metrolist.shared.network

import io.ktor.util.AttributeKey
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Statuses a request expects to see now and then (a lyrics miss), so they aren't logged as failures. */
val ExpectedHttpFailureStatusCodes = AttributeKey<Set<Int>>("ExpectedHttpFailureStatusCodes")

/** Requests made in this context fail too often for reasons outside the app (lyrics lookups) to be worth logging. */
object QuietHttpFailures : AbstractCoroutineContextElement(QuietHttpFailuresKey)

private object QuietHttpFailuresKey : CoroutineContext.Key<QuietHttpFailures>
