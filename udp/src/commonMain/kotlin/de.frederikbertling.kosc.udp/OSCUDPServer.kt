package de.frederikbertling.kosc.udp

import de.frederikbertling.kosc.core.serialization.OSCSerializer
import de.frederikbertling.kosc.core.spec.OSCPacket
import de.frederikbertling.kosc.core.transport.OSCServer
import io.ktor.network.sockets.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** A decoded packet together with the address to use for a UDP reply. */
data class OSCUDPDatagram(val packet: OSCPacket, val source: SocketAddress)

/**
 * Binds synchronously. Pass zero to let the OS choose a free [port].
 * Closing the server leaves a caller-provided [scope] active.
 */
class OSCUDPServer(
    port: Int,
    val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    bufferCapacity: Int = 10,
) : OSCServer {
    private val packets = MutableSharedFlow<OSCPacket>(extraBufferCapacity = bufferCapacity)
    private val datagrams = MutableSharedFlow<OSCUDPDatagram>(extraBufferCapacity = bufferCapacity)
    private val errors = MutableSharedFlow<Throwable>()
    override val packetFlow = packets.asSharedFlow()
    override val errorFlow = errors.asSharedFlow()

    /** Like [packetFlow], with the sender address for applications that need to reply. */
    val datagramFlow = datagrams.asSharedFlow()

    private val endpoint = UDPEndpoint { bind(port = port) }
    val localAddress = endpoint.socket.localAddress
    val port = localAddress.port()

    private val receiver = scope.launch {
        while (isActive) {
            val result = endpoint.socket.incoming.receiveCatching()
            if (result.isClosed) {
                val cause = result.exceptionOrNull()
                if (cause != null && cause !is CancellationException) errors.emit(cause)
                break
            }
            val datagram = result.getOrThrow()
            val packet = try {
                datagram.packet.use { source ->
                    val buffer = Buffer().apply { write(source.readByteArray()) }
                    OSCSerializer.deserialize(buffer)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.emit(e)
                continue
            }
            packets.emit(packet)
            datagrams.emit(OSCUDPDatagram(packet, datagram.address))
        }
    }

    init {
        receiver.invokeOnCompletion { endpoint.close() }
    }

    /** Send from this server's bound port so replies arrive on [packetFlow] and [datagramFlow]. */
    suspend fun send(packet: OSCPacket, remoteAddress: SocketAddress) {
        endpoint.socket.sendPacket(packet, remoteAddress)
    }

    override fun close() {
        receiver.cancel()
        endpoint.close()
    }

    /** Wait for the receiver, socket and selector before reusing [port]. */
    suspend fun closeAndJoin() {
        close()
        receiver.join()
        endpoint.closeAndJoin()
    }
}
