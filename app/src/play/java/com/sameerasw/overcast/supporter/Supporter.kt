package com.sameerasw.overcast.supporter

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.sameerasw.overcast.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.ZoneOffset

data class SupporterState(
    val active: Boolean = false,
    val pending: Boolean = false,
    val price: String? = null,
)

object Supporter {
    private const val PRODUCT_ID = "supporter"
    private const val PREFS = "supporter"
    private const val KEY_EARLY = "early_supporter"
    private const val KEY_PURCHASED = "purchased"
    private const val KEY_CLEARED = "cleared"

    private val _state = MutableStateFlow(SupporterState())
    val state: StateFlow<SupporterState> = _state.asStateFlow()
    val isSupporter: Boolean get() = _state.value.active

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var client: BillingClient

    @Volatile
    private var product: ProductDetails? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!isEarly() && !prefs.getBoolean(KEY_CLEARED, false) && boughtTheApp()) prefs.edit { putBoolean(KEY_EARLY, true) }
        _state.value = SupporterState(active = isEarly() || prefs.getBoolean(KEY_PURCHASED, false))
        client = BillingClient.newBuilder(appContext)
            .setListener { result, purchases ->
                when (result.responseCode) {
                    BillingResponseCode.OK -> purchases?.let { applyPurchases(it, complete = false) }
                    BillingResponseCode.ITEM_ALREADY_OWNED -> queryPurchases()
                }
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
        if (!isEarly()) refresh()
    }

    fun refresh(onResult: (Boolean?) -> Unit = {}) {
        if (client.isReady) {
            queryProduct()
            queryPurchases(onResult)
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingResponseCode.OK) {
                    queryProduct()
                    queryPurchases(onResult)
                } else {
                    onResult(null)
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    fun buy(activity: Activity): Boolean {
        val details = product
        if (details == null) {
            refresh()
            return false
        }
        val params = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
        details.offer()?.offerToken?.let { params.setOfferToken(it) }
        val result = client.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params.build())).build(),
        )
        if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) queryPurchases()
        return result.responseCode == BillingResponseCode.OK || result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED
    }

    fun canRedeemOrders(): Boolean = EarlyOrders.available(appContext)

    suspend fun isPaidOrder(orderNumber: String): Boolean = EarlyOrders.contains(appContext, orderNumber)

    fun activateEarly() {
        prefs.edit { putBoolean(KEY_EARLY, true) }
        _state.update { it.copy(active = true, pending = false) }
    }

    fun clear() {
        prefs.edit {
            clear()
            putBoolean(KEY_CLEARED, true)
        }
        _state.update { it.copy(active = false, pending = false) }
        AppIcon.DEFAULT.apply(appContext)
    }

    private fun ProductDetails.offer() = oneTimePurchaseOfferDetails ?: oneTimePurchaseOfferDetailsList?.firstOrNull()

    private fun isEarly() = prefs.getBoolean(KEY_EARLY, false)

    private fun boughtTheApp(): Boolean {
        val freeSince = LocalDate.parse(BuildConfig.FREE_LAUNCH_DATE).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return appContext.packageManager.getPackageInfo(appContext.packageName, 0).firstInstallTime < freeSince
    }

    private fun queryProduct() {
        val query = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID)
            .setProductType(ProductType.INAPP)
            .build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(query)).build()) { _, result ->
            val details = result.productDetailsList.firstOrNull() ?: return@queryProductDetailsAsync
            product = details
            _state.update { it.copy(price = details.offer()?.formattedPrice) }
        }
    }

    private fun queryPurchases(onResult: (Boolean?) -> Unit = {}) {
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()) { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) {
                applyPurchases(purchases, complete = true)
                onResult(isSupporter)
            } else {
                onResult(null)
            }
        }
    }

    private fun applyPurchases(purchases: List<Purchase>, complete: Boolean) {
        val mine = purchases.filter { PRODUCT_ID in it.products }
        val owned = mine.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        owned.filterNot { it.isAcknowledged }.forEach { purchase ->
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
            ) {}
        }
        val purchased = owned.isNotEmpty() || (!complete && prefs.getBoolean(KEY_PURCHASED, false))
        prefs.edit { putBoolean(KEY_PURCHASED, purchased) }
        val active = purchased || isEarly()
        _state.update {
            it.copy(active = active, pending = !active && mine.any { p -> p.purchaseState == Purchase.PurchaseState.PENDING })
        }
        if (!active) AppIcon.DEFAULT.apply(appContext)
    }
}
