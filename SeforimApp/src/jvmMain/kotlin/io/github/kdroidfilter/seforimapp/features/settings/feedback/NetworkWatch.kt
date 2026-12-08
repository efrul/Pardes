package io.github.kdroidfilter.seforimapp.features.settings.feedback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.net.NetworkInterface
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The computer's network, as its interfaces tell: a connection is an address on an interface that is up which was not
 * there [period] before (Wi-Fi joined, a cable plugged, a VPN up). Read every [period], off the UI thread. Kept apart
 * from FeedbackAutoSender, which Pardes for Android compiles as it is, with the system's word on its network.
 */
class NetworkWatch(
    private val period: Duration = 30.seconds,
    private val addresses: () -> Set<String> = ::upAddresses,
) {
    fun connections(): Flow<Unit> =
        flow {
            var last = addresses()
            while (true) {
                delay(period)
                val now = addresses()
                if ((now - last).isNotEmpty()) emit(Unit)
                last = now
            }
        }.flowOn(Dispatchers.IO)

    companion object {
        /** The addresses of the interfaces that are up, but the loopback's and the link-local ones. */
        fun upAddresses(): Set<String> =
            runCatching {
                NetworkInterface
                    .networkInterfaces()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { nic ->
                        nic
                            .inetAddresses()
                            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                            .map { "${nic.name}/${it.hostAddress}" }
                    }.toList()
                    .toSet()
            }.getOrDefault(emptySet())
    }
}
