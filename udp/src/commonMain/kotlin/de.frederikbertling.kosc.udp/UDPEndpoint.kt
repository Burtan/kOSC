package de.frederikbertling.kosc.udp

import de.frederikbertling.kosc.core.serialization.OSCSerializer
import de.frederikbertling.kosc.core.spec.OSCPacket
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.io.Buffer

/** Owns the selector independently of any caller-provided receiving scope. */
internal class UDPEndpoint<S : ASocket>(open: suspend UDPSocketBuilder.() -> S) {

    private val selectorJob = Job()
    private val selector = SelectorManager(Dispatchers.IO + selectorJob)
    val socket = try {
        runBlocking { aSocket(selector).udp().open() }
    } catch (failure: Throwable) {
        closeSelector()
        throw failure
    }

    init {
        socket.socketContext.invokeOnCompletion { closeSelector() }
    }

    private fun closeSelector() {
        selector.close()
        selectorJob.complete()
    }

    fun close() = socket.close()

    suspend fun closeAndJoin() {
        close()
        socket.socketContext.join()
        selectorJob.join()
    }
}

internal suspend fun DatagramWriteChannel.sendPacket(
    packet: OSCPacket,
    remoteAddress: SocketAddress
) {
    val data = Buffer()
        .apply {
            write(OSCSerializer.serialize(packet))
        }

    send(Datagram(data, remoteAddress))
}
