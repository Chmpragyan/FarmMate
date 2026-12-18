package com.example.farmmate.data.backup

import android.os.Build
import androidx.annotation.RequiresApi
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.local.entity.PriceHistoryEntity
import com.example.farmmate.domain.BillingCycle
import com.example.farmmate.domain.CustomerStatus
import com.example.farmmate.domain.DeliverySchedule
import com.example.farmmate.domain.MoneyCalculator
import com.example.farmmate.domain.PaymentMethod
import com.example.farmmate.domain.Period
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Converts the database contents to and from the backup file text (JSON).
 *
 * [decode] checks the whole file before anything is returned, including that every delivery's total equals
 * quantity x price, so a damaged or hand-edited file is rejected instead of corrupting the farm's records.
 */
object BackupCodec {

    const val FORMAT_VERSION = 1
    private const val APP_NAME = "FarmMate"

    private val SCHEDULES = DeliverySchedule.values().map { it.name }.toSet()
    private val BILLING = BillingCycle.values().map { it.name }.toSet()
    private val STATUSES = CustomerStatus.values().map { it.name }.toSet()
    private val PERIODS = Period.values().map { it.name }.toSet()
    private val METHODS = PaymentMethod.values().map { it.name }.toSet()

    // ---------------------------------------------------------------- encode

    fun encode(c: BackupContents): String {
        val root = JSONObject()
        root.put("app", APP_NAME)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("exportedAt", c.exportedAt)
        root.put(
            "counts",
            JSONObject()
                .put("customers", c.customers.size)
                .put("priceHistory", c.priceHistory.size)
                .put("deliveries", c.deliveries.size)
                .put("payments", c.payments.size)
        )
        root.put("farm", c.farm?.let { farmJson(it) } ?: JSONObject.NULL)
        root.put(
            "customers",
            JSONArray().also { a -> c.customers.forEach { a.put(customerJson(it)) } })
        root.put(
            "priceHistory",
            JSONArray().also { a -> c.priceHistory.forEach { a.put(priceJson(it)) } })
        root.put(
            "deliveries",
            JSONArray().also { a -> c.deliveries.forEach { a.put(deliveryJson(it)) } })
        root.put(
            "payments",
            JSONArray().also { a -> c.payments.forEach { a.put(paymentJson(it)) } })
        return root.toString()
    }

    private fun farmJson(f: FarmEntity) = JSONObject()
        .put("id", f.id).put("name", f.name)
        .put("address", f.address ?: JSONObject.NULL).put("phone", f.phone ?: JSONObject.NULL)
        .put("currency", f.currency).put("defaultPricePaisa", f.defaultPricePaisa)
        .put("createdAt", f.createdAt).put("updatedAt", f.updatedAt)

    private fun customerJson(c: CustomerEntity) = JSONObject()
        .put("id", c.id).put("farmId", c.farmId).put("code", c.code).put("name", c.name)
        .put("phone", c.phone ?: JSONObject.NULL).put("address", c.address ?: JSONObject.NULL)
        .put("defaultQtyMl", c.defaultQtyMl).put("pricePaisaPerLitre", c.pricePaisaPerLitre)
        .put("deliverySchedule", c.deliverySchedule).put("billingCycle", c.billingCycle)
        .put("status", c.status).put("notes", c.notes ?: JSONObject.NULL)
        .put("createdAt", c.createdAt).put("updatedAt", c.updatedAt)
        .put("deletedAt", c.deletedAt ?: JSONObject.NULL)

    private fun priceJson(p: PriceHistoryEntity) = JSONObject()
        .put("id", p.id).put("farmId", p.farmId).put("customerId", p.customerId)
        .put("pricePaisaPerLitre", p.pricePaisaPerLitre).put("effectiveFrom", p.effectiveFrom)
        .put("createdAt", p.createdAt)

    private fun deliveryJson(d: MilkDeliveryEntity) = JSONObject()
        .put("id", d.id).put("farmId", d.farmId).put("customerId", d.customerId)
        .put("deliveryDate", d.deliveryDate).put("period", d.period)
        .put("quantityMl", d.quantityMl).put("pricePaisaPerLitre", d.pricePaisaPerLitre)
        .put("totalPaisa", d.totalPaisa).put("notes", d.notes ?: JSONObject.NULL)
        .put("createdAt", d.createdAt).put("updatedAt", d.updatedAt)
        .put("deletedAt", d.deletedAt ?: JSONObject.NULL)

    private fun paymentJson(p: PaymentEntity) = JSONObject()
        .put("id", p.id).put("farmId", p.farmId).put("customerId", p.customerId)
        .put("paymentDate", p.paymentDate).put("amountPaisa", p.amountPaisa)
        .put("method", p.method).put("notes", p.notes ?: JSONObject.NULL)
        .put("createdAt", p.createdAt).put("updatedAt", p.updatedAt)
        .put("deletedAt", p.deletedAt ?: JSONObject.NULL)

    // ---------------------------------------------------------------- decode

    /** @throws BackupException if the text is not a valid, complete FarmMate backup. */
    @RequiresApi(Build.VERSION_CODES.O)
    fun decode(text: String): BackupContents {
        try {
            val root = JSONObject(text)
            if (root.optString("app") != APP_NAME) throw invalid()
            val version = root.getInt("formatVersion")
            if (version > FORMAT_VERSION) throw BackupException(BackupException.Reason.NEWER_VERSION)
            if (version < 1) throw invalid()

            val farm = if (root.isNull("farm")) null else farmFrom(root.getJSONObject("farm"))
            val customers = root.getJSONArray("customers").mapObjects { customerFrom(it) }
            val prices = root.getJSONArray("priceHistory").mapObjects { priceFrom(it) }
            val deliveries = root.getJSONArray("deliveries").mapObjects { deliveryFrom(it) }
            val payments = root.getJSONArray("payments").mapObjects { paymentFrom(it) }

            // The counts written at export time must match what is in the file (catches truncated files).
            val counts = root.getJSONObject("counts")
            if (counts.getInt("customers") != customers.size ||
                counts.getInt("priceHistory") != prices.size ||
                counts.getInt("deliveries") != deliveries.size ||
                counts.getInt("payments") != payments.size
            ) throw invalid()

            val contents = BackupContents(
                root.getLong("exportedAt"),
                farm,
                customers,
                prices,
                deliveries,
                payments
            )
            validate(contents)
            return contents
        } catch (e: JSONException) {
            throw BackupException(BackupException.Reason.INVALID, e)
        } catch (e: DateTimeParseException) {
            throw BackupException(BackupException.Reason.INVALID, e)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupException.Reason.INVALID, e)
        }
    }

    private fun invalid() = BackupException(BackupException.Reason.INVALID)

    private fun ensure(ok: Boolean) {
        if (!ok) throw invalid()
    }

    private fun List<String>.allUnique() = toSet().size == size

    @RequiresApi(Build.VERSION_CODES.O)
    private fun validate(c: BackupContents) {
        val empty =
            c.customers.isEmpty() && c.priceHistory.isEmpty() && c.deliveries.isEmpty() && c.payments.isEmpty()
        ensure(c.farm != null || empty)
        val farmId = c.farm?.id
        c.farm?.let { ensure(it.id.isNotBlank() && it.defaultPricePaisa >= 0) }

        ensure(c.customers.map { it.id }.allUnique())
        ensure(c.customers.map { it.code }.allUnique())
        for (x in c.customers) {
            ensure(x.id.isNotBlank() && x.name.isNotBlank() && x.code.isNotBlank())
            ensure(x.farmId == farmId)
            ensure(x.pricePaisaPerLitre >= 0 && x.defaultQtyMl >= 0)
            ensure(x.deliverySchedule in SCHEDULES && x.billingCycle in BILLING && x.status in STATUSES)
        }
        val customerIds = c.customers.map { it.id }.toSet()

        ensure(c.priceHistory.map { it.id }.allUnique())
        for (x in c.priceHistory) {
            ensure(x.id.isNotBlank() && x.customerId in customerIds && x.pricePaisaPerLitre >= 0)
            LocalDate.parse(x.effectiveFrom)
        }

        ensure(c.deliveries.map { it.id }.allUnique())
        for (x in c.deliveries) {
            ensure(x.id.isNotBlank() && x.customerId in customerIds)
            ensure(x.period in PERIODS)
            ensure(x.quantityMl > 0 && x.pricePaisaPerLitre >= 0)
            // Every stored total must equal quantity x price, so no amount can be silently wrong.
            ensure(
                x.totalPaisa == MoneyCalculator.deliveryTotalPaisa(
                    x.quantityMl,
                    x.pricePaisaPerLitre
                )
            )
            LocalDate.parse(x.deliveryDate)
        }

        ensure(c.payments.map { it.id }.allUnique())
        for (x in c.payments) {
            ensure(x.id.isNotBlank() && x.customerId in customerIds)
            ensure(x.amountPaisa > 0 && x.method in METHODS)
            LocalDate.parse(x.paymentDate)
        }
    }

    // ---------------------------------------------------------------- field helpers

    private inline fun <T> JSONArray.mapObjects(build: (JSONObject) -> T): List<T> =
        List(length()) { build(getJSONObject(it)) }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (isNull(key)) null else getString(key)

    private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

    private fun farmFrom(o: JSONObject) = FarmEntity(
        id = o.getString("id"), name = o.getString("name"),
        address = o.stringOrNull("address"), phone = o.stringOrNull("phone"),
        currency = o.getString("currency"), defaultPricePaisa = o.getInt("defaultPricePaisa"),
        createdAt = o.getLong("createdAt"), updatedAt = o.getLong("updatedAt"),
    )

    private fun customerFrom(o: JSONObject) = CustomerEntity(
        id = o.getString("id"),
        farmId = o.getString("farmId"),
        code = o.getString("code"),
        name = o.getString("name"),
        phone = o.stringOrNull("phone"),
        address = o.stringOrNull("address"),
        defaultQtyMl = o.getInt("defaultQtyMl"),
        pricePaisaPerLitre = o.getInt("pricePaisaPerLitre"),
        deliverySchedule = o.getString("deliverySchedule"),
        billingCycle = o.getString("billingCycle"),
        status = o.getString("status"),
        notes = o.stringOrNull("notes"),
        createdAt = o.getLong("createdAt"),
        updatedAt = o.getLong("updatedAt"),
        deletedAt = o.longOrNull("deletedAt"),
        syncStatus = "PENDING",
    )

    private fun priceFrom(o: JSONObject) = PriceHistoryEntity(
        id = o.getString("id"),
        farmId = o.getString("farmId"),
        customerId = o.getString("customerId"),
        pricePaisaPerLitre = o.getInt("pricePaisaPerLitre"),
        effectiveFrom = o.getString("effectiveFrom"),
        createdAt = o.getLong("createdAt"),
        syncStatus = "PENDING",
    )

    private fun deliveryFrom(o: JSONObject) = MilkDeliveryEntity(
        id = o.getString("id"),
        farmId = o.getString("farmId"),
        customerId = o.getString("customerId"),
        deliveryDate = o.getString("deliveryDate"),
        period = o.getString("period"),
        quantityMl = o.getInt("quantityMl"),
        pricePaisaPerLitre = o.getInt("pricePaisaPerLitre"),
        totalPaisa = o.getLong("totalPaisa"),
        notes = o.stringOrNull("notes"),
        createdAt = o.getLong("createdAt"),
        updatedAt = o.getLong("updatedAt"),
        deletedAt = o.longOrNull("deletedAt"),
        syncStatus = "PENDING",
    )

    private fun paymentFrom(o: JSONObject) = PaymentEntity(
        id = o.getString("id"),
        farmId = o.getString("farmId"),
        customerId = o.getString("customerId"),
        paymentDate = o.getString("paymentDate"),
        amountPaisa = o.getLong("amountPaisa"),
        method = o.getString("method"),
        notes = o.stringOrNull("notes"),
        createdAt = o.getLong("createdAt"),
        updatedAt = o.getLong("updatedAt"),
        deletedAt = o.longOrNull("deletedAt"),
        syncStatus = "PENDING",
    )
}