package com.ps4pkgturbo.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Locale

object NetworkUtils {

    fun listLocalIpv4Interfaces(): List<NetworkIface> {
        val result = mutableListOf<NetworkIface>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return emptyList()

        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            if (!runCatching { ni.isUp }.getOrDefault(false)) continue
            if (runCatching { ni.isLoopback }.getOrDefault(true)) continue

            val name = ni.name.lowercase(Locale.US)
            val addrs = ni.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                val ip = addr.hostAddress ?: continue
                if (ip.startsWith("169.254.")) continue

                val (label, priority) = classifyInterface(name, ip)
                result.add(NetworkIface(ni.name, ip, label, priority))
            }
        }
        return result.sortedWith(compareBy<NetworkIface> { it.priority }.thenBy { it.interfaceName })
    }

    fun pickBestIp(interfaces: List<NetworkIface>, overrideIp: String? = null): String {
        if (!overrideIp.isNullOrBlank()) {
            interfaces.firstOrNull { it.ipAddress == overrideIp }?.let { return it.ipAddress }
        }
        return interfaces.firstOrNull()?.ipAddress ?: "127.0.0.1"
    }

    private fun classifyInterface(name: String, ip: String): Pair<String, Int> = when {
        name.startsWith("ap") || name.startsWith("swlan") || name.contains("softap") ->
            "Hotspot" to 1
        name.startsWith("wlan") || name.startsWith("wifi") ->
            "Wi-Fi" to 2
        name.startsWith("eth") || name.startsWith("en") ->
            "Ethernet" to 3
        name.startsWith("rndis") || name.startsWith("usb") ->
            "USB Tethering" to 4
        name.startsWith("tun") || name.startsWith("tap") || name.startsWith("ppp") ->
            "VPN" to 8
        ip.startsWith("192.168.") || ip.startsWith("10.") ->
            "LAN ($name)" to 5
        name.startsWith("rmnet") || name.startsWith("ccmni") ->
            "Mobile Data" to 9
        else ->
            name.uppercase(Locale.US) to 6
    }

    /**
     * Scans the local /24 subnet in parallel to find a PS4 listening on [port] (default 12800).
     */
    suspend fun scanForPs4Rpi(
        localIp: String,
        port: Int = 12800,
        timeoutMs: Int = 350
    ): List<String> = withContext(Dispatchers.IO) {
        if (!FormatUtils.isValidIpv4(localIp) || localIp == "127.0.0.1") {
            return@withContext emptyList()
        }
        val prefix = localIp.substringBeforeLast(".")
        val selfLastOctet = localIp.substringAfterLast(".").toIntOrNull()
        val semaphore = Semaphore(48)

        coroutineScope {
            (1..254)
                .filter { it != selfLastOctet }
                .map { octet ->
                    async {
                        semaphore.withPermit {
                            val candidate = "$prefix.$octet"
                            if (isPortOpen(candidate, port, timeoutMs)) candidate else null
                        }
                    }
                }
                .awaitAll()
                .filterNotNull()
        }
    }

    fun isPortOpen(host: String, port: Int, timeoutMs: Int = 1000): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            true
        }
    }.getOrDefault(false)
}
