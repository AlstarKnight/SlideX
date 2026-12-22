package io.github.alstarknight.slidex

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What [rememberLoaded] last loaded for each key, kept while the app runs. */
private val lastLoaded = ConcurrentHashMap<Any, Any>()

/**
 * What [load] returns, called off the main thread when this comes on screen and then every [refreshMillis], if given.
 * Until it is done this is what it returned the last time for the same [key], so the panel opens with its cards
 * already filled in and at their full height; null the first time.
 */
@Composable
fun <T : Any> rememberLoaded(key: Any, refreshMillis: Long? = null, load: () -> T): T? {
    @Suppress("UNCHECKED_CAST") // A key always stands for the same kind of data.
    val loaded by produceState(lastLoaded[key] as T?, key) {
        while (true) {
            // Kept inside the block, so also when the panel closes before it is done.
            value = withContext(Dispatchers.IO) { load().also { lastLoaded[key] = it } }
            delay(refreshMillis ?: break)
        }
    }
    return loaded
}
