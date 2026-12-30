package com.multilingo.app.notify

import android.Manifest
import android.content.Context
import com.multilingo.app.AppContainer
import com.multilingo.app.Permissions
import com.multilingo.app.R
import com.multilingo.app.domain.Offer
import com.multilingo.app.domain.Offers
import com.multilingo.app.domain.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.json.JSONObject
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.random.Random

/**
 * iOS lets no app wake up every few hours, so the checks Android's OfferWorker makes are made ahead: when the app is left, the next
 * reminder and the next offer are handed to iOS with their time, by the same rules. Opening the app takes them back.
 */
object OfferWorker {
    private const val HOUR = 3_600_000L
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()

    fun allowed(ctx: Context) = Permissions.granted(Manifest.permission.POST_NOTIFICATIONS)
    /** Switched off: nothing planned is left. Switched on: planned when the app is left. */
    fun schedule(ctx: Context, on: Boolean) { if (!on) { center.removeAllPendingNotificationRequests(); plans(ctx).edit().remove("offer").apply() } }

    private fun plans(ctx: Context) = ctx.getSharedPreferences("planned", 0)

    /** The app opens: an offer that has been shown meanwhile becomes a real one, anything still to come is taken back. */
    fun opened(ctx: Context, c: AppContainer) {
        center.removeAllPendingNotificationRequests()
        val o = plans(ctx).getString("offer", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        plans(ctx).edit().remove("offer").apply()
        if (o != null && o.getLong("at") <= System.currentTimeMillis()) c.profiles.saveOffers(c.profiles.offers() + Offer(o.getLong("at"), o.getInt("mult"), o.getInt("min")))
    }

    fun left(ctx: Context, c: AppContainer) {
        if (!allowed(ctx)) return
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        if (c.profiles.remindersOn) {
            val streak = c.records.batch { c.repo.streak() }
            // Today and tomorrow are enough: after a second missed day there is no streak to remind of.
            (0L..1L).firstNotNullOfOrNull { d ->
                val at = LocalDate.now().plusDays(d).atTime(Reminders.START_HOUR + 1, 0)
                val ms = at.atZone(zone).toInstant().toEpochMilli()
                if (ms <= now) null else Reminders.due(streak, at, null)?.let { ms to it }
            }?.let { (at, days) -> post("streak", at - now, ctx.getString(R.string.remind_title, days), ctx.getString(R.string.remind_body)) }
        }
        if (c.profiles.offersOn) {
            val sent = c.profiles.offers()
            val today = LocalDate.now()
            val practised = c.records.batch { c.repo.activitiesOn(today) > 0 }
            (1..56).firstNotNullOfOrNull { i -> // every 3 hours for a week, as Android checks
                val at = now + i * 3 * HOUR
                Offers.due(sent, at, zone, practised && Instant.ofEpochMilli(at).atZone(zone).toLocalDate() == today, Random.nextDouble())
            }?.let { o ->
                val end = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(o.at + Offers.WINDOW_MS).atZone(zone))
                plans(ctx).edit().putString("offer", JSONObject().put("at", o.at).put("mult", o.mult).put("min", o.minutes).toString()).apply()
                post("offers", o.at - now, ctx.getString(R.string.offer_title, o.mult, o.minutes), ctx.getString(R.string.offer_body, end))
            }
        }
    }

    private fun post(id: String, inMs: Long, title: String, body: String) {
        val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body) }
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(inMs / 1000.0, false)), null)
    }
}
