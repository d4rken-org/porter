package eu.darken.porter.manager.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Keeps one `_adb-tls-connect._tcp` discovery open for a while after pairing, so a Start tapped later
 * still finds wireless debugging.
 *
 * Android 12 and 13 stop mdnsd 10 s after the last NSD request ends (AOSP NsdService `DAEMON_CLEANUP`,
 * android12-release and android13-release; 14 discovers through MdnsDiscoveryManager instead). adbd's
 * registration dies with the daemon and adbd does not register again until wireless debugging is
 * toggled. The listener never resolves: those versions allow one resolve per NSD client at a time.
 */
internal object AdbMdnsHold {
    private const val TAG = "AdbMdnsHold"
    internal const val DURATION_MS = 5 * 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var listener: Listener? = null
    private val expire = Runnable { release() }

    fun afterPairing(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || Build.VERSION.SDK_INT > Build.VERSION_CODES.TIRAMISU) return
        if (Looper.myLooper() != handler.looper) { handler.post { afterPairing(context) }; return }
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, DURATION_MS)
        if (listener != null) {
            Log.i(TAG, "Hold extended: seconds=${DURATION_MS / 1000}")
            return
        }
        try {
            val manager = context.applicationContext.getSystemService(NsdManager::class.java)
                ?: throw IllegalStateException("NsdManager unavailable")
            val next = Listener(manager)
            listener = next
            Log.i(TAG, "Hold start: type=${AdbMdns.TLS_CONNECT} seconds=${DURATION_MS / 1000}")
            manager.discoverServices(AdbMdns.TLS_CONNECT, NsdManager.PROTOCOL_DNS_SD, next)
        } catch (e: Exception) {
            Log.w(TAG, "Hold failed to start", e)
            clear()
        }
    }

    fun release() {
        if (Looper.myLooper() != handler.looper) { handler.post { release() }; return }
        handler.removeCallbacks(expire)
        val previous = listener ?: return
        clear()
        Log.i(TAG, "Hold release: registered=${previous.registered}")
        // Registration may still be pending. Its callback will stop the old listener.
        if (previous.registered) previous.stop()
    }

    private fun clear() {
        handler.removeCallbacks(expire)
        listener = null
    }

    private class Listener(private val manager: NsdManager) : NsdManager.DiscoveryListener {
        var registered = false
        private val active get() = listener === this

        fun stop() {
            try {
                manager.stopServiceDiscovery(this)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot stop the hold", e)
            }
        }

        override fun onDiscoveryStarted(serviceType: String) {
            handler.post {
                registered = true
                if (!active) stop()
            }
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            handler.post {
                Log.w(TAG, "Hold failed: $errorCode")
                if (active) clear()
            }
        }

        override fun onDiscoveryStopped(serviceType: String) {
            handler.post {
                registered = false
                if (active) clear()
            }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.w(TAG, "Stopping the hold failed: $errorCode")
        }

        override fun onServiceFound(info: NsdServiceInfo) = Unit
        override fun onServiceLost(info: NsdServiceInfo) = Unit
    }
}
