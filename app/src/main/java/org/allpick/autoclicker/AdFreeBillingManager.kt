package org.allpick.autoclicker

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Unified Google Play Billing Library 7.1.1 manager for the Allpick Ad-Free subscription.
 * Supports Monthly ("monthly") and Yearly ("yearly") base plans under productId "allpick_ad_free".
 */
object AdFreeBillingManager {

    const val PRODUCT_ID_AD_FREE = "allpick_ad_free"
    const val BASE_PLAN_MONTHLY = "monthly"
    const val BASE_PLAN_YEARLY = "yearly"

    private const val PREFS_NAME = "allpick_billing_prefs"
    private const val KEY_IS_AD_FREE = "is_ad_free"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(Boolean) -> Unit>()
    private val pendingConnections = CopyOnWriteArrayList<(Boolean) -> Unit>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var billingClient: BillingClient? = null

    @Volatile
    private var isConnecting = false

    @Volatile
    private var productDetails: ProductDetails? = null

    @Volatile
    private var monthlyOfferToken: String? = null

    @Volatile
    private var yearlyOfferToken: String? = null

    @Volatile
    private var monthlyFormattedPrice: String? = null

    @Volatile
    private var yearlyFormattedPrice: String? = null

    @Volatile
    private var pendingPurchaseCallback: ((String) -> Unit)? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        val ctx = appContext ?: return@PurchasesUpdatedListener
        val callback = pendingPurchaseCallback
        pendingPurchaseCallback = null

        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                var unlocked = false
                var hasPending = false
                for (purchase in list) {
                    if (!purchase.products.contains(PRODUCT_ID_AD_FREE)) continue
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> {
                            unlocked = true
                            if (!purchase.isAcknowledged) {
                                billingClient?.let { acknowledgePurchase(it, purchase) }
                            }
                        }
                        Purchase.PurchaseState.PENDING -> {
                            hasPending = true
                        }
                    }
                }
                if (unlocked) {
                    updateAdFreeState(ctx, true)
                    mainHandler.post {
                        callback?.invoke(ctx.getString(R.string.billing_purchase_success))
                    }
                } else if (hasPending) {
                    mainHandler.post {
                        callback?.invoke(ctx.getString(R.string.billing_purchase_pending))
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                // User cancelled checkout; stay silent
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryActivePurchases()
                mainHandler.post {
                    callback?.invoke(ctx.getString(R.string.billing_already_subscribed))
                }
            }
            else -> {
                mainHandler.post {
                    callback?.invoke(ctx.getString(R.string.billing_purchase_failed))
                }
            }
        }
    }

    private fun isRobolectric(): Boolean {
        return Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (isRobolectric()) return

        if (billingClient == null) {
            synchronized(this) {
                if (billingClient == null) {
                    val pendingParams = PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts()
                        .enablePrepaidPlans()
                        .build()
                    billingClient = BillingClient.newBuilder(appCtx)
                        .setListener(purchasesUpdatedListener)
                        .enablePendingPurchases(pendingParams)
                        .build()
                }
            }
        }

        ensureConnected { connected ->
            if (connected) {
                queryProductDetails()
                queryActivePurchases()
            }
        }
    }

    fun isAdFree(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_AD_FREE, false)
    }

    fun addListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (Boolean) -> Unit) {
        listeners.remove(listener)
    }

    fun getMonthlyPrice(context: Context): String {
        return monthlyFormattedPrice ?: context.getString(R.string.adfree_price_monthly_fallback)
    }

    fun getYearlyPrice(context: Context): String {
        return yearlyFormattedPrice ?: context.getString(R.string.adfree_price_yearly_fallback)
    }

    fun refreshPurchases(context: Context, onComplete: ((Boolean) -> Unit)? = null) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (isRobolectric()) {
            val current = isAdFree(appCtx)
            mainHandler.post { onComplete?.invoke(current) }
            return
        }

        init(appCtx)
        ensureConnected { connected ->
            if (connected) {
                queryProductDetails()
                queryActivePurchases(onComplete)
            } else {
                val current = isAdFree(appCtx)
                mainHandler.post { onComplete?.invoke(current) }
            }
        }
    }

    fun launchSubscription(activity: Activity, basePlanId: String, onMessage: (String) -> Unit) {
        val appCtx = activity.applicationContext
        appContext = appCtx
        if (isAdFree(appCtx)) {
            mainHandler.post { onMessage(activity.getString(R.string.billing_already_subscribed)) }
            return
        }
        if (isRobolectric()) {
            mainHandler.post { onMessage(activity.getString(R.string.billing_not_ready)) }
            return
        }

        val client = billingClient
        val details = productDetails
        val offerToken = when (basePlanId) {
            BASE_PLAN_MONTHLY -> monthlyOfferToken
            BASE_PLAN_YEARLY -> yearlyOfferToken
            else -> null
        }

        if (client == null || !client.isReady || details == null || offerToken.isNullOrBlank()) {
            init(appCtx)
            mainHandler.post { onMessage(activity.getString(R.string.billing_not_ready)) }
            return
        }

        pendingPurchaseCallback = onMessage
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        try {
            val result = client.launchBillingFlow(activity, billingFlowParams)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                pendingPurchaseCallback = null
                when (result.responseCode) {
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                        queryActivePurchases()
                        mainHandler.post {
                            onMessage(activity.getString(R.string.billing_already_subscribed))
                        }
                    }
                    BillingClient.BillingResponseCode.USER_CANCELED -> {
                        // Silent on cancel
                    }
                    else -> {
                        mainHandler.post {
                            onMessage(activity.getString(R.string.billing_purchase_failed))
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            pendingPurchaseCallback = null
            mainHandler.post { onMessage(activity.getString(R.string.billing_purchase_failed)) }
        }
    }

    internal fun setAdFreeState(context: Context, adFree: Boolean) {
        updateAdFreeState(context, adFree)
    }

    private fun ensureConnected(onResult: (Boolean) -> Unit) {
        val client = billingClient
        if (client == null) {
            onResult(false)
            return
        }
        if (client.isReady) {
            onResult(true)
            return
        }

        pendingConnections.add(onResult)
        if (isConnecting) return
        isConnecting = true

        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    isConnecting = false
                    val ok = billingResult.responseCode == BillingClient.BillingResponseCode.OK
                    val callbacks = pendingConnections.toList()
                    pendingConnections.clear()
                    for (cb in callbacks) {
                        cb(ok)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    isConnecting = false
                }
            })
        } catch (_: Throwable) {
            isConnecting = false
            val callbacks = pendingConnections.toList()
            pendingConnections.clear()
            for (cb in callbacks) {
                cb(false)
            }
        }
    }

    private fun queryProductDetails() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID_AD_FREE)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        try {
            client.queryProductDetailsAsync(params) { billingResult, queryResult ->
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    return@queryProductDetailsAsync
                }
                val productDetailsList = queryResult.productDetailsList
                val details = productDetailsList.firstOrNull { it.productId == PRODUCT_ID_AD_FREE }
                    ?: return@queryProductDetailsAsync
                productDetails = details

                val offers = details.subscriptionOfferDetails.orEmpty()
                val monthlyOffer = offers.firstOrNull { it.basePlanId == BASE_PLAN_MONTHLY }
                val yearlyOffer = offers.firstOrNull { it.basePlanId == BASE_PLAN_YEARLY }

                monthlyOfferToken = monthlyOffer?.offerToken
                yearlyOfferToken = yearlyOffer?.offerToken
                monthlyFormattedPrice = monthlyOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
                yearlyFormattedPrice = yearlyOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
            }
        } catch (_: Throwable) {
            // Keep fallback prices if Play Store query fails temporarily
        }
    }

    private fun queryActivePurchases(onComplete: ((Boolean) -> Unit)? = null) {
        val client = billingClient
        val ctx = appContext
        if (client == null || !client.isReady || ctx == null) {
            val current = ctx?.let { isAdFree(it) } ?: false
            mainHandler.post { onComplete?.invoke(current) }
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        try {
            client.queryPurchasesAsync(params) { billingResult, purchases ->
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    val current = isAdFree(ctx)
                    mainHandler.post { onComplete?.invoke(current) }
                    return@queryPurchasesAsync
                }

                var hasActiveAdFree = false
                for (purchase in purchases) {
                    if (purchase.products.contains(PRODUCT_ID_AD_FREE) &&
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED
                    ) {
                        hasActiveAdFree = true
                        if (!purchase.isAcknowledged) {
                            acknowledgePurchase(client, purchase)
                        }
                    }
                }

                updateAdFreeState(ctx, hasActiveAdFree)
                mainHandler.post { onComplete?.invoke(hasActiveAdFree) }
            }
        } catch (_: Throwable) {
            val current = isAdFree(ctx)
            mainHandler.post { onComplete?.invoke(current) }
        }
    }

    private fun acknowledgePurchase(client: BillingClient, purchase: Purchase) {
        val ackParams = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        try {
            client.acknowledgePurchase(ackParams) { _ ->
                // Acknowledged successfully
            }
        } catch (_: Throwable) {
        }
    }

    private fun updateAdFreeState(context: Context, adFree: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_AD_FREE, adFree)
            .apply()
        mainHandler.post {
            for (listener in listeners) {
                listener(adFree)
            }
        }
    }
}
