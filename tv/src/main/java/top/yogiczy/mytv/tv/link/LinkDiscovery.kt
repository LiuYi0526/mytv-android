package top.yogiczy.mytv.tv.link

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal fun advertise(context: Context, target: Target): () -> Unit {
    val nsd = context.getSystemService(NsdManager::class.java) ?: return {}
    val listener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) = Unit
        override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
    }
    val info = NsdServiceInfo().apply {
        serviceName = target.name
        serviceType = SERVICE
        port = target.port
        setAttribute("ip", target.host)
    }
    nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    return { runCatching { nsd.unregisterService(listener) } }
}

@Suppress("DEPRECATION")
internal fun discover(context: Context) = callbackFlow<List<Target>> {
    val nsd = context.getSystemService(NsdManager::class.java) ?: run { close(); return@callbackFlow }
    val devices = mutableMapOf<String, Target>()
    val changes = Channel<Pair<NsdServiceInfo, Boolean>>(64)
    val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onServiceFound(info: NsdServiceInfo) { changes.trySend(info to true) }
        override fun onServiceLost(info: NsdServiceInfo) { changes.trySend(info to false) }
        override fun onStartDiscoveryFailed(type: String, code: Int) { close() }
        override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
    }
    // Android versions before 14 allow only one pending resolve per manager.
    val resolver = launch {
        for ((info, found) in changes) {
            devices.remove(info.serviceName)
            if (found) {
                val result = CompletableDeferred<NsdServiceInfo?>()
                runCatching {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, code: Int) { result.complete(null) }
                        override fun onServiceResolved(info: NsdServiceInfo) { result.complete(info) }
                    })
                }.onFailure { result.complete(null) }
                withTimeoutOrNull(4500) { result.await() }?.let {
                    val host = it.attributes["ip"]?.decodeToString() ?: it.host?.hostAddress
                    runCatching { Target.parse("$host:${it.port}", it.serviceName.take(48)) }
                        .onSuccess { target -> devices[info.serviceName] = target }
                }
            }
            trySend(devices.values.distinctBy { it.address })
        }
    }
    runCatching { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { close() }
    awaitClose {
        resolver.cancel()
        changes.close()
        runCatching { nsd.stopServiceDiscovery(listener) }
    }
}
