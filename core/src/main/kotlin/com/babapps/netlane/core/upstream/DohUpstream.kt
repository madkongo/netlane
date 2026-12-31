package com.babapps.netlane.core.upstream

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.model.Transport
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** DNS over HTTPS (RFC 8484), POST with id 0 so answers are cacheable; HTTP/2 connections are reused by OkHttp. */
class DohUpstream(private val transport: Transport.Doh, baseClient: OkHttpClient) : Upstream {
    private val client: OkHttpClient = if (transport.bootstrap.isEmpty()) baseClient else {
        val host = Request.Builder().url(transport.url).build().url.host
        baseClient.newBuilder().dns(BootstrapDns(host, transport.bootstrap.map(InetAddress::getByName))).build()
    }

    override suspend fun exchange(query: ByteArray): ByteArray {
        val request = Request.Builder()
            .url(transport.url)
            .header("Accept", MEDIA)
            .post(DnsWire.withId(query, 0).toRequestBody(MEDIA_TYPE))
            .build()
        val call = client.newCall(request)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                            cont.resume(it.body.bytes())
                        }
                    } catch (e: IOException) {
                        cont.resumeWithException(e)
                    }
                }
            })
        }
    }

    override fun close() {}

    private class BootstrapDns(private val host: String, private val ips: List<InetAddress>) : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            if (hostname.equals(host, ignoreCase = true)) ips else Dns.SYSTEM.lookup(hostname)
    }

    private companion object {
        const val MEDIA = "application/dns-message"
        val MEDIA_TYPE = MEDIA.toMediaType()
    }
}
