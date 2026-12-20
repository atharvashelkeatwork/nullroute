package io.github.atharvashelkeatwork.nullroute.vpn

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * [SocketFactory] that protects every socket from the VPN before it is used.
 *
 * OkHttp creates its sockets through this factory, so DoH traffic can never be
 * routed back into our own TUN interface (routing loop). Protection happens on
 * the unconnected socket, which is what `VpnService.protect` expects.
 */
class ProtectingSocketFactory(
    private val protector: (Socket) -> Boolean,
) : SocketFactory() {

    override fun createSocket(): Socket = protect(Socket())

    override fun createSocket(host: String, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        createSocket().apply {
            bind(InetSocketAddress(localHost, localPort))
            connect(InetSocketAddress(host, port))
        }

    override fun createSocket(host: InetAddress, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = createSocket().apply {
        bind(InetSocketAddress(localAddress, localPort))
        connect(InetSocketAddress(address, port))
    }

    private fun protect(socket: Socket): Socket {
        if (!protector(socket)) {
            socket.close()
            throw IOException("Could not protect socket from the VPN")
        }
        return socket
    }
}
