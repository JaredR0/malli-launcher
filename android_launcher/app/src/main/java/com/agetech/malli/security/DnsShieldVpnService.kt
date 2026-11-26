package com.agetech.malli.security

import android.app.Notification
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.agetech.malli.MalliApp
import com.agetech.malli.R
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Escudo Local de Red (VpnService UDP/53 con reenvío seguro y Fail-Safe).
 *
 * - Intercepta únicamente tráfico hacia el DNS virtual 10.8.0.1 (split-tunneling, sin ralentizar apps).
 * - Responde NXDOMAIN instantáneamente para dominios de anuncios engañosos / phishing.
 * - Reenvía consultas permitidas a 1.1.1.2:53 usando protect(socket) para evitar bucles.
 * - Regla Fail-Safe: ante un error fatal cierra el túnel para jamás dejar al adulto mayor sin internet.
 */
class DnsShieldVpnService : VpnService() {

    companion object {
        const val ACTION_STOP = "com.agetech.malli.STOP_VPN"
        val isRunning = AtomicBoolean(false)
        val blockedRequestsCount = AtomicInteger(0)
        private const val VIRTUAL_CLIENT_IP = "10.8.0.2"
        private const val VIRTUAL_DNS_IP = "10.8.0.1"
        private const val UPSTREAM_DNS = "1.1.1.2"
        private const val NOTIFICATION_ID = 1001
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null
    private val running = AtomicBoolean(false)

    private val allowlistDomains = setOf(
        "whatsapp.com",
        "whatsapp.net",
        "facebook.com",
        "fbcdn.net",
        "google.com",
        "googleapis.com",
        "gstatic.com",
        "youtube.com",
        "googlevideo.com",
        "ytimg.com",
        "github.com",
        "githubusercontent.com"
    )

    private val blockedDomains = HashSet<String>()

    override fun onCreate() {
        super.onCreate()
        loadCompactBlocklist()
    }

    private fun loadCompactBlocklist() {
        try {
            assets.open("blocklist_compact.txt").bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.trim().lowercase()
                    if (line.isNotEmpty() && !line.startsWith("#")) {
                        blockedDomains.add(line)
                    }
                }
            }
        } catch (_: Exception) {
            blockedDomains.add("tu-telefono-tiene-virus.click")
            blockedDomains.add("premio-ganador-gratis.top")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopShield()
            return START_NOT_STICKY
        }
        startForegroundSafely()
        startLocalDnsShield()
        return START_STICKY
    }

    private fun startForegroundSafely() {
        val notification: Notification = NotificationCompat.Builder(this, MalliApp.CHANNEL_SHIELD)
            .setSmallIcon(R.drawable.ic_malli_launcher)
            .setContentTitle("MALLI te está protegiendo")
            .setContentText("Bloqueando anuncios falsos y páginas peligrosas.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startLocalDnsShield() {
        if (running.get()) return
        try {
            val builder = Builder()
                .setSession("Protección MALLI")
                .addAddress(VIRTUAL_CLIENT_IP, 32)
                .addDnsServer(VIRTUAL_DNS_IP)
                .addRoute(VIRTUAL_DNS_IP, 32)
                .setMtu(1500)

            try {
                builder.addDisallowedApplication(packageName)
            } catch (_: Exception) {
                // Continuar aunque no se excluya el propio paquete
            }

            vpnInterface = builder.establish() ?: return
            running.set(true)
            isRunning.set(true)

            workerThread = Thread({ runDnsPacketLoop() }, "MalliDnsLoop").apply {
                isDaemon = true
                start()
            }
        } catch (_: Exception) {
            stopShield()
        }
    }

    private fun runDnsPacketLoop() {
        val pfd = vpnInterface ?: return
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(2048)

        try {
            while (running.get()) {
                val len = input.read(buffer)
                if (len <= 0) continue
                val response = handleIpv4Packet(buffer, len)
                if (response != null) {
                    output.write(response)
                }
            }
        } catch (_: Exception) {
            // Fail-safe: cerrar túnel para no bloquear internet si algo falla
            if (running.get()) stopShield()
        }
    }

    private fun handleIpv4Packet(packet: ByteArray, length: Int): ByteArray? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (length < ihl + 8) return null
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // Solo UDP

        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return null

        val dnsOffset = ihl + 8
        val dnsLen = length - dnsOffset
        if (dnsLen < 12) return null

        val dnsQuery = packet.copyOfRange(dnsOffset, length)
        val domain = extractDnsQueryDomain(dnsQuery)
        val dnsReply = if (domain != null && shouldBlockDomain(domain)) {
            buildNxDomainReply(dnsQuery)
        } else {
            forwardDnsUpstream(dnsQuery)
        } ?: return null

        return wrapIpv4UdpPacket(
            srcIp = packet.copyOfRange(16, 20), // Responder desde 10.8.0.1
            dstIp = packet.copyOfRange(12, 16), // Hacia 10.8.0.2
            srcPort = dstPort,
            dstPort = srcPort,
            payload = dnsReply
        )
    }

    fun shouldBlockDomain(rawDomain: String): Boolean {
        val domain = rawDomain.lowercase().trimEnd('.')
        if (allowlistDomains.any { domain == it || domain.endsWith(".$it") }) return false
        val blocked = blockedDomains.any { domain == it || domain.endsWith(".$it") }
        if (blocked) blockedRequestsCount.incrementAndGet()
        return blocked
    }

    private fun extractDnsQueryDomain(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val sb = StringBuilder()
        var pos = 12
        while (pos < dns.size) {
            val labelLen = dns[pos].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) != 0 || pos + 1 + labelLen > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, pos + 1, labelLen, Charsets.US_ASCII))
            pos += 1 + labelLen
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun buildNxDomainReply(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        // QR = 1 (respuesta), RD preservado, RA = 1, RCODE = 3 (NXDOMAIN)
        resp[2] = ((query[2].toInt() and 0x79) or 0x80).toByte()
        resp[3] = 0x83.toByte()
        resp[6] = 0
        resp[7] = 0
        resp[8] = 0
        resp[9] = 0
        resp[10] = 0
        resp[11] = 0
        return resp
    }

    private fun forwardDnsUpstream(query: ByteArray): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 2500
            val upstreamAddr = InetAddress.getByName(UPSTREAM_DNS)
            val sendPkt = DatagramPacket(query, query.size, upstreamAddr, 53)
            socket.send(sendPkt)

            val recvBuf = ByteArray(1500)
            val recvPkt = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPkt)
            recvBuf.copyOf(recvPkt.length)
        } catch (_: Exception) {
            null
        } finally {
            socket?.close()
        }
    }

    private fun wrapIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val out = ByteArray(totalLen)
        val bb = ByteBuffer.wrap(out)

        // Cabecera IPv4 (20 bytes)
        bb.put(0x45.toByte())
        bb.put(0x00.toByte())
        bb.putShort(totalLen.toShort())
        bb.putShort(0)
        bb.putShort(0x4000.toShort())
        bb.put(64.toByte())
        bb.put(17.toByte())
        bb.putShort(0) // Checksum placeholder
        bb.put(srcIp)
        bb.put(dstIp)

        val ipChecksum = computeIpChecksum(out, 20)
        out[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        out[11] = (ipChecksum and 0xFF).toByte()

        // Cabecera UDP (8 bytes, checksum 0 opcional en IPv4)
        val udpLen = 8 + payload.size
        bb.putShort(srcPort.toShort())
        bb.putShort(dstPort.toShort())
        bb.putShort(udpLen.toShort())
        bb.putShort(0)
        bb.put(payload)

        return out
    }

    private fun computeIpChecksum(header: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length) {
            if (i != 10) {
                val word = ((header[i].toInt() and 0xFF) shl 8) or (header[i + 1].toInt() and 0xFF)
                sum += word
                if ((sum and 0xFFFF0000.toInt()) != 0) {
                    sum = (sum and 0xFFFF) + (sum ushr 16)
                }
            }
            i += 2
        }
        return sum.inv() and 0xFFFF
    }

    private fun stopShield() {
        running.set(false)
        isRunning.set(false)
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        }
        vpnInterface = null
        workerThread?.interrupt()
        workerThread = null
        stopSelf()
    }

    override fun onDestroy() {
        stopShield()
        super.onDestroy()
    }
}
