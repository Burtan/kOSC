package de.frederikbertling.kosc.udp

import de.frederikbertling.kosc.core.spec.OSCPacket
import de.frederikbertling.kosc.core.transport.OSCClient
import io.ktor.network.sockets.*

/**
 * A send-only UDP client. Construction opens the socket synchronously.
 * To receive replies on the sending port, use [OSCUDPServer.send].
 */
class OSCUDPClient(
    val remoteAddress: SocketAddress,
) : OSCClient {
    private val endpoint = UDPEndpoint { connect(remoteAddress) }

    /** The actual local address and port chosen for outgoing packets. */
    val localAddress = endpoint.socket.localAddress

    override suspend fun send(packet: OSCPacket) {
        endpoint.socket.sendPacket(packet, remoteAddress)
    }

    override fun close() = endpoint.close()

    /** Wait for the socket and selector to release their resources. */
    suspend fun closeAndJoin() = endpoint.closeAndJoin()
}
