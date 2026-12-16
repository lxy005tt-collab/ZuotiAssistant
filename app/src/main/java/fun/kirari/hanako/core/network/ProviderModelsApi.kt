package `fun`.kirari.hanako.core.network

import `fun`.kirari.hanako.core.data.ModelProviderConfig
import `fun`.kirari.llm.core.ConnectionTestResult
import `fun`.kirari.llm.core.ProviderCatalog
import `fun`.kirari.llm.core.RemoteModelOption

internal class ProviderModelsApi(
    private val clientProvider: NetworkClientProvider = NetworkClientProvider(),
) {
    private val coreApi = `fun`.kirari.llm.core.ProviderModelsApi(clientProvider)
    private val providerResolver = ProviderConfigResolver()

    suspend fun getCatalog(
        provider: ModelProviderConfig,
    ): ProviderCatalog = coreApi.getCatalog(
        provider = providerResolver.resolve(provider),
        allowUserCertificates = provider.allowTestCertificate
    )

    suspend fun listModels(
        provider: ModelProviderConfig,
    ): List<RemoteModelOption> = coreApi.listModels(
        provider = providerResolver.resolve(provider),
        allowUserCertificates = provider.allowTestCertificate
    )

    suspend fun testConnection(
        provider: ModelProviderConfig,
    ): ConnectionTestResult = coreApi.testConnection(
        provider = providerResolver.resolve(provider),
        allowUserCertificates = provider.allowTestCertificate
    )

}
