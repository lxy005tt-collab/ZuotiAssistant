package `fun`.kirari.llm.core

import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.KeyStore
import javax.net.ssl.TrustManagerFactory
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

open class NetworkClientProvider(
    private val logger: LlmLogger = NoopLlmLogger
) {
    private val tag = "KirariLlmNetwork"

    private val safeClient: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    // Opt-in for one provider address only. Use installed CA certificates and the
    // standard TLS verifier, never an empty checkServerTrusted or a permissive hostname verifier.
    private val userCaClient: OkHttpClient by lazy {
        val anchors = KeyStore.getInstance("AndroidCAStore").apply { load(null, null) }
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(anchors)
        val trustManager = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        logger.i(tag, "Provider test certificate enabled for a single endpoint")
        OkHttpClient.Builder()
            .readTimeout(120, TimeUnit.SECONDS)
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    fun client(allowUserCertificates: Boolean): OkHttpClient {
        return if (allowUserCertificates) userCaClient else safeClient
    }

    /**
     * 返回带指定超时时间的客户端（用于非流式请求，如搜索 API）。
     * 基于 [client] 派生，复用 SSL 配置。
     */
    fun clientWithTimeout(allowUserCertificates: Boolean, timeoutMillis: Long): OkHttpClient {
        return client(allowUserCertificates).newBuilder()
            .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .build()
    }
}
