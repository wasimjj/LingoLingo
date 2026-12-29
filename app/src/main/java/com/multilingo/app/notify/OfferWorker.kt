package com.multilingo.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multilingo.app.MainActivity
import com.multilingo.app.MultiLingoApp
import com.multilingo.app.R
import com.multilingo.app.domain.Offers
import com.multilingo.app.domain.Reminders
import com.multilingo.app.i18n.AppLocale
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Every few hours the phone looks whether a streak reminder ([Reminders]) or a boost offer ([Offers]) is allowed and, if so, shows it. Nothing leaves the phone.
 * The boost starts only when the learner claims it in the app.
 */
class OfferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MultiLingoApp).container
        if (!allowed(applicationContext)) return Result.success()
        if (c.profiles.remindersOn) {
            val now = LocalDateTime.now()
            val last = c.profiles.reminded?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            Reminders.due(c.records.batch { c.repo.streak() }, now, last)?.let { days ->
                c.profiles.reminded = now.toLocalDate().toString()
                remind(applicationContext, days)
                return Result.success() // one message at a time
            }
        }
        if (!c.profiles.offersOn) return Result.success()
        val now = System.currentTimeMillis()
        val practised = c.records.batch { c.repo.activitiesOn(LocalDate.now()) > 0 }
        val sent = c.profiles.offers()
        val offer = Offers.due(sent, now, ZoneId.systemDefault(), practised, Random.nextDouble()) ?: return Result.success()
        c.profiles.saveOffers(sent + offer)
        show(applicationContext, offer.mult, offer.minutes, offer.at + Offers.WINDOW_MS)
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "offers"
        private const val WORK = "boost-offers"

        fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Turns the checks on or off; on survives restarts of the phone (WorkManager keeps the schedule). */
        fun schedule(ctx: Context, on: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (on) wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<OfferWorker>(3, TimeUnit.HOURS).build())
            else wm.cancelUniqueWork(WORK)
        }

        private fun remind(app: Context, days: Int) = AppLocale.wrap(app).let { ctx ->
            post(ctx, 2, "streak", ctx.getString(R.string.remind_channel), ctx.getString(R.string.remind_title, days), ctx.getString(R.string.remind_body))
        }

        private fun show(app: Context, mult: Int, minutes: Int, until: Long) {
            val ctx = AppLocale.wrap(app)
            val end = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault()))
            post(ctx, 1, CHANNEL, ctx.getString(R.string.offer_channel), ctx.getString(R.string.offer_title, mult, minutes), ctx.getString(R.string.offer_body, end))
        }

        private fun post(ctx: Context, id: Int, channel: String, channelName: String, title: String, body: String) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_flame)
                .setContentTitle(title).setContentText(body)
                .setContentIntent(open).setAutoCancel(true).build()
            if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
        }
    }
}
