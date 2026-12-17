package th.`in`.banktp.ohnoti.pro

import th.`in`.banktp.ohnoti.R
import th.`in`.banktp.ohnoti.Lang
import android.app.Activity
import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import th.`in`.banktp.ohnoti.BuildConfig

/** What the free version allows. Everything about Pro gating lives here. */
object FreeLimits {
    const val APPS = 2
    const val RULES_PER_APP = 3
}

/**
 * One-time "Pro" unlock through Google Play Billing.
 * The last known state is cached so Pro keeps working offline.
 * Only works when the app is installed from Google Play; sideloaded builds stay free
 * (debug builds have a test switch in Settings).
 */
class Pro private constructor(context: Context) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("pro", Context.MODE_PRIVATE)

    private val _purchased = MutableStateFlow(prefs.getBoolean(KEY_PURCHASED, false))
    private val _debugUnlock = MutableStateFlow(BuildConfig.DEBUG && prefs.getBoolean(KEY_DEBUG, false))
    private val _isPro = MutableStateFlow(_purchased.value || _debugUnlock.value)
    /** True when Pro features are unlocked. */
    val isPro: StateFlow<Boolean> = _isPro

    private val _price = MutableStateFlow<String?>(null)
    /** Localised price from Google Play, or null until loaded / when Play isn't available. */
    val price: StateFlow<String?> = _price

    private val _message = MutableStateFlow<String?>(null)
    /** Last problem to show the user (e.g. Play not available), or null. */
    val message: StateFlow<String?> = _message

    private var details: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** Connects to Play, loads the price and checks existing purchases. Safe to call often. */
    fun refresh() {
        if (client.isReady) { loadProduct(); restore(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    loadProduct(); restore()
                } else {
                    Log.w(TAG, "Billing setup failed: ${result.debugMessage}")
                }
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun loadProduct() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            ).build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val pd = queryResult.productDetailsList.firstOrNull() ?: return@queryProductDetailsAsync
            details = pd
            _price.value = pd.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
        }
    }

    /** Checks Play for an existing purchase (also the "Restore purchase" button). */
    fun restore() {
        if (!client.isReady) { refresh(); return }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, fromRestore = true)
        }
    }

    /** Opens Google Play's purchase sheet. */
    fun buy(activity: Activity) {
        val pd = details
        if (pd == null) {
            _message.value = Lang.wrap(appContext).getString(R.string.pro_no_play)
            refresh()
            return
        }
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build())
            ).build()
        client.launchBillingFlow(activity, flow)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> handle(purchases.orEmpty(), fromRestore = false)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
            BillingClient.BillingResponseCode.USER_CANCELED -> {}
            else -> _message.value = Lang.wrap(appContext).getString(R.string.pro_failed, result.debugMessage)
        }
    }

    private fun handle(purchases: List<Purchase>, fromRestore: Boolean) {
        @Suppress("DEPRECATION")
        val pro = purchases.filter { PRODUCT_ID in it.products }
        val owned = pro.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        pro.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && !it.isAcknowledged }.forEach { p ->
            // Play refunds purchases that aren't acknowledged within 3 days.
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }
        if (pro.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
            _message.value = Lang.wrap(appContext).getString(R.string.pro_pending)
        }
        // A restore that finds nothing turns Pro off (e.g. refunded); a purchase update only turns it on.
        if (owned || fromRestore) setPurchased(owned)
    }

    private fun setPurchased(on: Boolean) {
        _purchased.value = on
        prefs.edit().putBoolean(KEY_PURCHASED, on).apply()
        _isPro.value = on || _debugUnlock.value
    }

    fun clearMessage() { _message.value = null }

    /** Debug builds only: pretend Pro is bought, for testing without Play. */
    fun setDebugUnlock(on: Boolean) {
        if (!BuildConfig.DEBUG) return
        _debugUnlock.value = on
        prefs.edit().putBoolean(KEY_DEBUG, on).apply()
        _isPro.value = _purchased.value || on
    }
    val debugUnlock: StateFlow<Boolean> = _debugUnlock

    companion object {
        /** The in-app product ID to create in Play Console. */
        const val PRODUCT_ID = "pro_unlock"
        private const val TAG = "Oh!Noti"
        private const val KEY_PURCHASED = "purchased"
        private const val KEY_DEBUG = "debug_unlock"

        @Volatile private var instance: Pro? = null
        fun get(context: Context): Pro =
            instance ?: synchronized(this) { instance ?: Pro(context).also { instance = it } }
    }
}
