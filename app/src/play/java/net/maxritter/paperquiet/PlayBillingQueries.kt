package net.maxritter.paperquiet

import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase as PlayPurchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

internal data class Offer(val product: ProductDetails, val token: String?, val price: String)

internal suspend fun BillingClient.loadStoreOffers(): Map<String, Offer> {
    val found = mutableMapOf<String, Offer>()
    for (product in queryCatalog(ProductType.SUBS, PLAY_SUB)) {
        for (base in product.subscriptionOfferDetails.orEmpty()) {
            if (base.offerId != null || base.basePlanId !in setOf("monthly", "yearly")) continue
            val phase = base.pricingPhases.pricingPhaseList.singleOrNull() ?: continue
            found[base.basePlanId] = Offer(product, base.offerToken, phase.formattedPrice)
        }
    }
    for (product in queryCatalog(ProductType.INAPP, PLAY_LIFETIME)) {
        val offer = product.oneTimePurchaseOfferDetailsList?.singleOrNull() ?: continue
        found["lifetime"] = Offer(product, offer.offerToken, offer.formattedPrice)
    }
    return found
}

internal fun PlayPurchase.matchesAppProduct(packageName: String, id: String): Boolean {
    if (this.packageName != packageName || isSuspended) return false
    return purchaseToken.isNotBlank() && productsList.any { it.productId == id }
}

internal suspend fun BillingClient.connectReady(): Boolean {
    if (isReady) return true
    return suspendCoroutine { cont ->
        startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    cont.resume(result.responseCode == BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() = Unit
            }
        )
    }
}

internal suspend fun BillingClient.queryCatalog(type: String, id: String): List<ProductDetails> =
    suspendCoroutine { cont ->
        val item =
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(type)
                .build()
        queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(item)).build()
        ) { result, response ->
            cont.resume(
                if (result.responseCode == BillingResponseCode.OK)
                    response.productDetailsList.filter { it.productId == id }
                else emptyList()
            )
        }
    }

internal suspend fun BillingClient.queryPurchasesList(type: String): List<PlayPurchase>? =
    suspendCoroutine { cont ->
        queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) {
            result,
            list ->
            cont.resume(if (result.responseCode == BillingResponseCode.OK) list else null)
        }
    }

internal suspend fun BillingClient.acknowledgeToken(token: String): Boolean {
    val result = suspendCoroutine<BillingResult> { cont ->
        acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
        ) {
            cont.resume(it)
        }
    }
    return result.responseCode == BillingResponseCode.OK
}
