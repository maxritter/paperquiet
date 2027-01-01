package net.maxritter.paperquiet

import android.app.Activity
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase as PlayPurchase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal fun storeBilling(app: PaperApp, purchase: Purchase): StoreBilling =
    PlayStore(app, purchase)

private class PlayStore(private val app: PaperApp, private val access: Purchase) : StoreBilling {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var offers by mutableStateOf<Map<String, Offer>>(emptyMap())
    override val prices
        get() = offers.mapValues { it.value.price }

    override var status by mutableStateOf<String?>(null)
        private set

    private var running = false
    private var canPurchase = false
    private var again = false
    private var report = false
    private var pending = false
    private var lastCheck = 0L

    private val client =
        BillingClient.newBuilder(app)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .enableAutoServiceReconnection()
            .setListener { result, _ -> handleBillingUpdate(result.responseCode) }
            .build()

    private fun handleBillingUpdate(code: Int) {
        scope.launch {
            when (code) {
                BillingResponseCode.USER_CANCELED -> status = null
                BillingResponseCode.OK,
                BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    lastCheck = 0
                    refresh(true)
                }
                else -> status = word(R.string.play_unavailable)
            }
        }
    }

    private suspend fun owned(type: String, id: String): Set<String>? {
        val items = client.queryPurchasesList(type) ?: return null
        val found = mutableSetOf<String>()
        for (item in items) {
            if (!item.matchesAppProduct(app.packageName, id)) continue
            if (item.purchaseState == PlayPurchase.PurchaseState.PENDING) pending = true
            if (item.purchaseState != PlayPurchase.PurchaseState.PURCHASED) continue
            if (!item.isAcknowledged && !client.acknowledgeToken(item.purchaseToken)) return null
            found += id
        }
        return found
    }

    private fun isFreshEnough(restore: Boolean): Boolean =
        !restore && lastCheck != 0L && SystemClock.elapsedRealtime() - lastCheck < 60000

    override fun refresh(restore: Boolean) {
        report = report || restore
        if (running) {
            if (restore) again = true
            return
        }
        if (isFreshEnough(restore)) return
        running = true
        scope.launch {
            try {
                runRefreshLoop()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                offers = emptyMap()
                status = word(R.string.play_unavailable)
            } finally {
                running = false
                report = false
            }
        }
    }

    private suspend fun runRefreshLoop() {
        do {
            again = false
            pending = false
            canPurchase = false
            if (report) status = word(R.string.checking_license)
            if (!client.connectReady()) {
                offers = emptyMap()
                status = word(R.string.play_unavailable)
                return
            }
            refreshBillingState()
            lastCheck = SystemClock.elapsedRealtime()
        } while (again)
    }

    private suspend fun refreshBillingState() {
        val subs = owned(ProductType.SUBS, PLAY_SUB)
        val inApp = owned(ProductType.INAPP, PLAY_LIFETIME)
        val active = verifiedAccess(access.playProduct, subs, inApp)
        access.updatePlay(active)
        val queriedBoth = subs != null && inApp != null
        val needsPurchase = active == null && !access.licensed && !pending
        if (needsPurchase && queriedBoth) {
            offers = client.loadStoreOffers()
            canPurchase = true
        } else {
            offers = emptyMap()
        }
        status = resolveStatus(active, queriedBoth)
    }

    private fun resolveStatus(active: String?, queriedBoth: Boolean): String? =
        when {
            active != null -> null
            pending -> word(R.string.play_pending)
            !queriedBoth || offers.size < 3 -> word(R.string.play_unavailable)
            report -> word(R.string.play_none)
            else -> null
        }

    private fun cannotBuyNow(): Boolean {
        val alreadyActive = access.licensed || access.playProduct != null
        return alreadyActive || access.working || pending || running
    }

    override fun buy(activity: Activity, plan: String) {
        if (cannotBuyNow()) return
        if (!canPurchase) return refresh(true)
        val offer = offers[plan] ?: return refresh(true)
        val item =
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.product)
        offer.token?.let { item.setOfferToken(it) }
        val result =
            client.launchBillingFlow(
                activity,
                BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(item.build()))
                    .build(),
            )
        handleBuyResult(result.responseCode)
    }

    private fun handleBuyResult(code: Int) {
        when (code) {
            BillingResponseCode.OK -> status = null
            BillingResponseCode.ITEM_ALREADY_OWNED -> refresh(true)
            else -> {
                status = word(R.string.play_unavailable)
                offers = emptyMap()
                lastCheck = 0
            }
        }
    }
}
