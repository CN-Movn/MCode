package com.yugahashimoto.andcode.feature.chat

import com.yugahashimoto.andcode.feature.browser.PreviewTarget
import com.yugahashimoto.andcode.feature.browser.isLoopbackPreviewUrl
import com.yugahashimoto.andcode.feature.browser.loopbackUrlsIn
import java.net.URI

/**
 * Loopback pages mentioned across the session, newest message first, deduplicated.
 *
 * Used to rebuild the "Preview" affordance after Cancel, including after the app was restarted:
 * the chat transcript survives, so a page the agent mentioned earlier can be reopened without
 * asking the agent to request it again.
 */
fun loopbackPreviewTargets(messages: List<ChatMessage>): List<PreviewTarget.Url> =
    messages
        .asReversed()
        .asSequence()
        .flatMap { message -> loopbackUrlsIn(message.text).asSequence() }
        .map { url -> PreviewTarget.Url(url) }
        .distinctBy { target -> target.url }
        .toList()

/**
 * Reuses per-message URL scans while a reply streams. Only the message whose object identity
 * changed is rescanned, so long transcripts do not re-read and regex every older message on each
 * streamed token.
 */
internal class LoopbackPreviewTargetCache {
    private val byMessage = HashMap<String, Pair<ChatMessage, List<PreviewTarget.Url>>>()

    fun targets(messages: List<ChatMessage>): List<PreviewTarget.Url> {
        val activeIds = HashSet<String>(messages.size)
        val targets = ArrayList<PreviewTarget.Url>()
        val seenUrls = HashSet<String>()
        for (message in messages.asReversed()) {
            activeIds += message.id
            val cached = byMessage[message.id]
            val messageTargets =
                if (cached != null && cached.first === message) {
                    cached.second
                } else {
                    loopbackPreviewTargets(listOf(message)).also { scanned ->
                        byMessage[message.id] = message to scanned
                    }
                }
            for (target in messageTargets) {
                if (seenUrls.add(target.url)) targets += target
            }
        }
        if (byMessage.size > activeIds.size) byMessage.keys.retainAll(activeIds)
        return targets
    }
}

/**
 * Filters [targets] to loopback dev-server URLs whose port is currently accepting connections.
 *
 * Only loopback URLs belong here: static workspace files have no running server, and non-loopback
 * URLs cannot be verified via local port probing. Each unique port is probed at most once.
 */
suspend fun runningSessionPreviewTargets(
    targets: List<PreviewTarget>,
    isListening: suspend (Int) -> Boolean,
): List<PreviewTarget.Url> {
    val listeningByPort = mutableMapOf<Int, Boolean>()
    val running = mutableListOf<PreviewTarget.Url>()
    for (target in targets) {
        if (target !is PreviewTarget.Url) continue
        if (!isLoopbackPreviewUrl(target.url)) continue
        val port = previewTargetPort(target.url) ?: continue
        val listening = listeningByPort.getOrPut(port) { isListening(port) }
        if (listening) running += target
    }
    return running
}

private fun previewTargetPort(rawUrl: String): Int? {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
    if (uri.port != -1) return uri.port.takeIf { it in 1..MAX_PORT }
    return when (uri.scheme?.lowercase()) {
        "http" -> HTTP_DEFAULT_PORT
        "https" -> HTTPS_DEFAULT_PORT
        else -> null
    }
}

private const val HTTP_DEFAULT_PORT = 80
private const val HTTPS_DEFAULT_PORT = 443
private const val MAX_PORT = 65535
