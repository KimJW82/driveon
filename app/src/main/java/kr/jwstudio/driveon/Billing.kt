package kr.jwstudio.driveon

import android.app.Activity
import android.content.Context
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

/**
 * 구글 플레이 결제: 평생 이용권 (한 번 결제, 구독 아님)
 * 스토어에 앱과 상품(lifetime)을 등록해야 실제 결제 창이 뜬다. 등록 전에는 '준비 중'.
 */
object Billing : PurchasesUpdatedListener {
    const val PRODUCT = "lifetime"

    private var client: BillingClient? = null
    private var app: Context? = null
    private var details: ProductDetails? = null

    /** 스토어 가격 문자열 (못 받으면 null → 화면은 3,900원 표시) */
    val price = MutableStateFlow<String?>(null)
    /** 결제 준비 상태: null 확인 중 / true 가능 / false 불가(스토어 미등록 등) */
    val ready = MutableStateFlow<Boolean?>(null)

    fun init(c: Context) {
        if (client != null) return
        app = c.applicationContext
        val bc = BillingClient.newBuilder(c.applicationContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        client = bc
        bc.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                if (r.responseCode != BillingClient.BillingResponseCode.OK) {
                    ready.value = false
                    Prefs.log(c, "결제 연결 안 됨 (${r.responseCode})")
                    return
                }
                queryProduct()
                restore(null)
            }
            override fun onBillingServiceDisconnected() { client = null }
        })
    }

    private fun queryProduct() {
        val bc = client ?: return
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.INAPP).build()
        )).build()
        bc.queryProductDetailsAsync(params) { r, result ->
            val d = result.productDetailsList.firstOrNull()
            details = d
            price.value = d?.oneTimePurchaseOfferDetails?.formattedPrice
            ready.value = r.responseCode == BillingClient.BillingResponseCode.OK && d != null
            app?.let { Prefs.log(it, if (d != null) "결제 준비됨 (${price.value})" else "결제 상품 없음 (스토어 등록 전)") }
        }
    }

    /** 구매 복원: 같은 구글 계정으로 산 기록이 있으면 평생 이용권 적용 */
    fun restore(done: ((Boolean) -> Unit)?) {
        val bc = client
        if (bc == null) { done?.invoke(false); return }
        bc.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, list ->
            val owned = r.responseCode == BillingClient.BillingResponseCode.OK && list.any { handle(it) }
            done?.invoke(owned)
        }
    }

    /** 결제 창 열기. 열 수 없으면 false */
    fun buy(a: Activity): Boolean {
        val bc = client ?: run { init(a); return false }
        val d = details ?: return false
        val p = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()
        )).build()
        return bc.launchBillingFlow(a, p).responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        val c = app ?: return
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it) }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> restore(null)
            BillingClient.BillingResponseCode.USER_CANCELED -> Prefs.log(c, "결제 취소")
            else -> Prefs.log(c, "결제 실패 (${r.responseCode})")
        }
    }

    /** 평생 이용권 구매면 적용(+확인 처리) 후 true */
    private fun handle(p: Purchase): Boolean {
        val c = app ?: return false
        if (PRODUCT !in p.products) return false
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) {
            Prefs.log(c, "결제 대기 중 (입금 확인 전)")
            return false
        }
        License.setLifetime(c, true)
        if (!p.isAcknowledged) {
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { ar ->
                Prefs.log(c, "결제 확인 처리 ${if (ar.responseCode == BillingClient.BillingResponseCode.OK) "완료" else "실패(${ar.responseCode})"}")
            }
        }
        return true
    }
}
