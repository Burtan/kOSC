package de.frederikbertling.kosc.udp.test

import de.frederikbertling.kosc.core.spec.OSCMessage
import de.frederikbertling.kosc.core.spec.args.OSCFloat32
import de.frederikbertling.kosc.udp.OSCUDPClient
import de.frederikbertling.kosc.udp.OSCUDPServer
import io.ktor.network.sockets.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class OSCUDPSocketTest {

    private val testPacket = OSCMessage("/test", OSCFloat32(1.93127f))

    @Test
    fun independentClientAndServer() = runTest {
        val server = OSCUDPServer(port = 0)
        try {
            assertTrue(server.port > 0)
            assertEquals(server.port, server.localAddress.port())
            val client = OSCUDPClient(InetSocketAddress("127.0.0.1", server.port))
            try {
                assertTrue(client.localAddress.port() > 0)
                val packets = async(start = CoroutineStart.UNDISPATCHED) {
                    server.packetFlow.take(5).toList()
                }
                repeat(9) { client.send(testPacket) }
                assertEquals(List(5) { testPacket }, packets.await())
            } finally {
                client.closeAndJoin()
            }
        } finally {
            server.closeAndJoin()
        }
    }

    @Test
    fun replyOnBoundPort() = runTest {
        val sender = OSCUDPServer(port = 0)
        try {
            val peer = OSCUDPServer(port = 0)
            try {
                val request = async(start = CoroutineStart.UNDISPATCHED) { peer.datagramFlow.first() }
                val reply = async(start = CoroutineStart.UNDISPATCHED) { sender.packetFlow.first() }
                sender.send(testPacket, InetSocketAddress("127.0.0.1", peer.port))
                val received = request.await()
                assertEquals(testPacket, received.packet)
                assertEquals(sender.port, received.source.port())
                val response = OSCMessage("/reply", OSCFloat32(0.5f))
                peer.send(response, received.source)
                assertEquals(response, reply.await())
            } finally {
                peer.closeAndJoin()
            }
        } finally {
            sender.closeAndJoin()
        }
    }

    @Test
    fun closeAndJoinReleasesPortAndPreservesScope() = runTest {
        val port = OSCUDPServer(port = 0, scope = this).let {
            it.closeAndJoin()
            it.port
        }
        repeat(10) {
            val server = OSCUDPServer(port, scope = this)
            server.close()
            server.closeAndJoin()
            assertTrue(isActive)
        }
    }

    @Test
    fun invalidAddressesFailOnConstruction() = runTest {
        // test error on initiation

        // invalid in port
        assertFails {
            OSCUDPServer(
                port = 100000
            )
        }

        // invalid out port
        assertFails {
            OSCUDPClient(
                remoteAddress = InetSocketAddress("127.0.0.1", 100000),
            )
        }

        // invalid out host
        assertFails {
            OSCUDPClient(
                remoteAddress = InetSocketAddress("fdskjbsad", 8008),
            )
        }
    }
}
