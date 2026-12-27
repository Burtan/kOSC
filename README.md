https://ccrma.stanford.edu/groups/osc/spec-1_0.html

https://ccrma.stanford.edu/groups/osc/files/2009-NIME-OSC-1.1.pdf

## UDP

Use `OSCUDPClient` to send to a fixed destination and `OSCUDPServer` to listen.
Pass `port = 0` to let the OS choose a free port. Read the bound port from
`server.port` or the full socket address from `server.localAddress` or `client.localAddress`.

For devices that reply to the source port, call `server.send(packet, destination)`.
The server sends from the same socket that receives responses. Collect `packetFlow`
for decoded OSC packets or `datagramFlow` for packets with sender addresses.
Both flows are hot, so subscribe before sending a request that expects an immediate reply.

A server can reply directly to each sender within a coroutine.

```kotlin
val server = OSCUDPServer(port = 9000)
try {
    server.datagramFlow.collect { datagram ->
        server.send(OSCMessage("/ack"), datagram.source)
    }
} finally {
    server.closeAndJoin()
}
```

On both clients and servers, `close()` starts shutdown and `closeAndJoin()` waits for
the socket and selector to finish. Use the latter before rebinding the same port.
Closing a server leaves the caller's coroutine scope active.
