package app.lessphone.data

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import app.lessphone.core.Offers
import app.lessphone.core.Plan
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Asks the Google Play app on this phone which plans there are and which one the user has. Google Play does
 * the paying and everything online; LessPhone only talks to that app, so it needs no internet access itself.
 *
 * Connected only while the plan page is open or for a short look. Main thread only.
 */
class Shop(private val context: Context, private val scope: CoroutineScope, private val onOwned: (Set<Plan>) -> Unit) {
    private val _offers = MutableStateFlow(Offers())
    val offers: StateFlow<Offers> = _offers.asStateFlow()

    private var client: BillingClient? = null
    private var details: Map<Plan, ProductDetails> = emptyMap()
    private var pageOpen = false
    private val turn = Mutex()
    private var askedAt = 0L
    /** Something may have changed since: a payment was begun or is still on its way. */
    private var unsettled = true

    /** For every return to home. A plan rarely changes, so now and then is enough. */
    fun checkIfStale() {
        if (unsettled || SystemClock.elapsedRealtime() - askedAt > STALE_MS) check()
    }

    fun openPage() {
        pageOpen = true
        check()
    }

    fun closePage() {
        pageOpen = false
        _offers.update { it.copy(failed = false) }
        scope.launch { turn.withLock { hangUp() } }
    }

    fun check() {
        if (pageOpen) _offers.update { it.copy(state = if (it.prices.isEmpty()) Offers.State.Asking else Offers.State.Ready) }
        scope.launch {
            turn.withLock {
                val reached = withTimeoutOrNull(PATIENCE_MS) { look() } ?: false
                if (!reached && pageOpen) _offers.update { if (it.prices.isEmpty()) it.copy(state = Offers.State.Unreachable) else it }
                hangUp()
            }
        }
    }

    /** Google Play's own sheet does the rest and reports back to the listener of [client]. */
    fun buy(activity: Activity, plan: Plan) {
        val product = details[plan] ?: return check()
        val offer = if (plan.renews) product.basePlan()?.offerToken else product.oneTimePurchaseOfferDetails?.offerToken
        val item = ProductDetailsParams.newBuilder().setProductDetails(product).apply { offer?.let(::setOfferToken) }.build()
        unsettled = true
        _offers.update { it.copy(failed = false) }
        val result = client?.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item)).build())
        if (result?.isOk != true) {
            _offers.update { it.copy(failed = true) }
            check()
        }
    }

    private suspend fun look(): Boolean {
        val play = connected() ?: return false
        val purchases = play.purchases(ProductType.SUBS)?.let { subs -> play.purchases(ProductType.INAPP)?.let { subs + it } } ?: return false
        val paid = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isSuspended }
        askedAt = SystemClock.elapsedRealtime()
        val pending = purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        onOwned(paid.flatMapTo(HashSet()) { it.products.mapNotNull(Plan::of) })
        // Google gives the money back after three days if nobody says the purchase has arrived.
        val confirmed = paid.filterNot { it.isAcknowledged }.map { play.acknowledge(it) }.all { it }
        unsettled = pending || !confirmed
        _offers.update { it.copy(pending = pending) }
        if (!pageOpen) return true
        details = play.products()
        val prices = details.mapNotNull { (plan, product) -> product.price(plan)?.let { plan to it } }.toMap()
        if (prices.isNotEmpty()) _offers.update { it.copy(prices = prices, state = Offers.State.Ready) }
        return prices.isNotEmpty()
    }

    private suspend fun connected(): BillingClient? {
        client?.takeIf { it.isReady }?.let { return it }
        client?.endConnection()
        val play = BillingClient.newBuilder(context)
            .setListener { result, _ ->
                scope.launch {
                    val quiet = result.isOk || result.responseCode in setOf(BillingResponseCode.USER_CANCELED, BillingResponseCode.ITEM_ALREADY_OWNED)
                    _offers.update { it.copy(failed = !quiet) }
                    check()
                }
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
        client = play
        val answer = CompletableDeferred<BillingResult?>()
        play.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) { answer.complete(result) }
            override fun onBillingServiceDisconnected() { answer.complete(null) }
        })
        val result = answer.await()
        if (result?.isOk == true) return play
        Log.w("LessPhone", "Google Play did not answer: ${result?.debugMessage}")
        return null
    }

    /** A client that was ended cannot be used again. */
    private fun hangUp() {
        if (pageOpen) return
        client?.endConnection()
        client = null
        details = emptyMap()
    }

    /** Null if Google Play could not say, which is not the same as none. */
    private suspend fun BillingClient.purchases(type: String): List<Purchase>? {
        val answer = CompletableDeferred<List<Purchase>?>()
        queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { result, found -> answer.complete(found.takeIf { result.isOk }) }
        return answer.await()
    }

    private suspend fun BillingClient.acknowledge(purchase: Purchase): Boolean {
        val answer = CompletableDeferred<Boolean>()
        acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { answer.complete(it.isOk) }
        return answer.await()
    }

    /** One question can only be about one kind of product. */
    private suspend fun BillingClient.products(): Map<Plan, ProductDetails> = Plan.entries.groupBy { it.renews }.flatMap { (renews, plans) ->
        val wanted = plans.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it.id).setProductType(if (renews) ProductType.SUBS else ProductType.INAPP).build()
        }
        val answer = CompletableDeferred<List<ProductDetails>>()
        queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(wanted).build()) { result, found ->
            answer.complete(if (result.isOk) found.productDetailsList else emptyList())
        }
        answer.await()
    }.mapNotNull { product -> Plan.of(product.productId)?.let { it to product } }.toMap()

    /** The plain price. The free week is LessPhone's own, so there are no offers beside it. */
    private fun ProductDetails.basePlan() = subscriptionOfferDetails?.firstOrNull { it.offerId == null }

    private fun ProductDetails.price(plan: Plan): String? =
        if (plan.renews) basePlan()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice else oneTimePurchaseOfferDetails?.formattedPrice

    private val BillingResult.isOk: Boolean get() = responseCode == BillingResponseCode.OK

    companion object {
        /** The one build that is sold. Previews and debug builds have other ids, are unknown to Google Play and simply work. */
        const val SOLD_AS = "app.lessphone"
        private const val STALE_MS = 6 * 60 * 60_000L
        private const val PATIENCE_MS = 15_000L
    }
}
