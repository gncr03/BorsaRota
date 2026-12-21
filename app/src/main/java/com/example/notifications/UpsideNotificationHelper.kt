package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.UpsideOpportunity
import java.util.Locale

object UpsideNotificationHelper {

    const val CHANNEL_ID = "bist_upside_opportunities"
    const val EXTRA_OPEN_SYMBOL = "extra_open_symbol"
    private const val PERIODIC_JOB_ID = 74021

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Yükseliş Fırsatı Bildirimleri",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "En az %2–%3 yükseliş potansiyeli tespit edilen kararlı BIST hisseleri için anlık uyarılar."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyOpportunity(context: Context, opportunity: UpsideOpportunity): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYMBOL, opportunity.symbol)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            opportunity.symbol.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val trLocale = Locale("tr", "TR")
        val upsideStr = String.format(trLocale, "+%%%.1f", opportunity.upsideTp1Pct)
        val priceStr = String.format(trLocale, "%.2f ₺", opportunity.currentPrice)
        val tp1Str = String.format(trLocale, "%.2f ₺", opportunity.target1)
        val stopStr = String.format(trLocale, "%.2f ₺", opportunity.stopLoss)
        val rrStr = String.format(trLocale, "1:%.1f", opportunity.riskReward)

        val title = "${opportunity.symbol} $upsideStr Yükseliş Potansiyeli"
        val shortLine = "Fiyat $priceStr • Hedef $tp1Str • Stop $stopStr • Skor ${opportunity.masterScore}"
        val detailLine = "$shortLine\n${opportunity.stabilityGrade.label} • R/Ö $rrStr • ${opportunity.summaryReason}"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(shortLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailLine))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                2000 + (opportunity.symbol.hashCode() and 0x7FFF),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun sendTestNotification(context: Context, minUpsidePct: Double, sampleSymbol: String? = null): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!sampleSymbol.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_SYMBOL, sampleSymbol)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            99901,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pctLabel = String.format(Locale("tr", "TR"), "%%%.0f", minUpsidePct)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("BIST Analiz Bildirimleri Aktif")
            .setContentText("En az $pctLabel+ kararlı yükseliş potansiyeli yakalandığında anında haber verilecek.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(99901, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun notifyBotTradeOpened(context: Context, position: com.example.model.BotPosition): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYMBOL, position.symbol)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ("bot_open_" + position.symbol).hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tr = Locale("tr", "TR")
        val entryStr = String.format(tr, "%.2f ₺", position.entryPrice)
        val tpStr = String.format(tr, "%.2f ₺", position.targetSellPrice)
        val slStr = String.format(tr, "%.2f ₺", position.stopLossPrice)
        val pctStr = String.format(tr, "+%%%.1f", position.targetProfitPct)

        val title = "Mikro Robot ALIM: ${position.symbol} (${position.quantityLots} Lot)"
        val body = "Giriş $entryStr • Hedef $tpStr ($pctStr) • Stop $slStr — Midas emri için dokun."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n${position.entryReason}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                4000 + (position.symbol.hashCode() and 0x7FFF),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun notifyBotTradeClosed(context: Context, record: com.example.model.BotTradeRecord): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYMBOL, record.symbol)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ("bot_close_" + record.symbol).hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tr = Locale("tr", "TR")
        val sign = if (record.netPnlTl >= 0.0) "+" else ""
        val pnlStr = "$sign${String.format(tr, "%.2f ₺", record.netPnlTl)}"
        val pctStr = "$sign${String.format(tr, "%%%.2f", record.netPnlPct)}"
        val exitStr = String.format(tr, "%.2f ₺", record.exitPrice)

        val title = "Mikro Robot ${record.exitReason.label}: ${record.symbol} ($pctStr)"
        val body = "Çıkış $exitStr (${record.quantityLots} Lot) • Net $pnlStr — Midas'ta satış/kapanış zamanı."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                6000 + (record.symbol.hashCode() and 0x7FFF),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun notifyMidasOrderSheet(context: Context, position: com.example.model.BotPosition): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYMBOL, position.symbol)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            ("midas_order_" + position.symbol).hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tr = Locale("tr", "TR")
        val entryPlain = String.format(tr, "%.2f", position.entryPrice)
        val tpPlain = String.format(tr, "%.2f", position.targetSellPrice)
        val slStr = String.format(tr, "%.2f ₺", position.stopLossPrice)
        val costStr = String.format(tr, "%,.2f ₺", position.costTl)
        val pctStr = String.format(tr, "+%%%.1f", position.targetProfitPct)
        val lotValue = position.quantityLots.toString()

        fun buildCopyAction(requestSeed: String, buttonTitle: String, label: String, value: String): NotificationCompat.Action {
            val copyIntent = Intent(context, MidasOrderCopyReceiver::class.java).apply {
                action = MidasOrderCopyReceiver.ACTION_COPY_MIDAS_FIELD
                putExtra(MidasOrderCopyReceiver.EXTRA_LABEL, label)
                putExtra(MidasOrderCopyReceiver.EXTRA_VALUE, value)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                (requestSeed + "_" + position.symbol).hashCode(),
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Action.Builder(0, buttonTitle, copyPendingIntent).build()
        }

        val title = "Midas Hazır Emir: ${position.symbol} • $lotValue Lot"
        val shortLine = "Alış $entryPlain ₺ • Hedef $tpPlain ₺ • Stop $slStr"
        val detailLine = buildString {
            append("Hisse Kodu: ${position.symbol} (Panoya kopyalandı — Midas aramaya yapıştırın)\n")
            append("Adet: $lotValue Lot ($costStr)\n")
            append("Alış / Giriş: $entryPlain ₺  |  Hedef Satış: $tpPlain ₺ ($pctStr)\n")
            append("Zarar Kes (SL): $slStr\n")
            append("Aşağıdaki butonlarla Midas'tan çıkmadan tek dokunuşla kopyalayıp yapıştırabilirsiniz.")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(shortLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailLine))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .addAction(buildCopyAction("midas_lot", "Lot: $lotValue", "Lot", lotValue))
            .addAction(buildCopyAction("midas_entry", "Alış: $entryPlain", "Alış Fiyatı", entryPlain))
            .addAction(buildCopyAction("midas_tp", "Hedef: $tpPlain", "Hedef Satış", tpPlain))
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                8000 + (position.symbol.hashCode() and 0x7FFF),
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun syncBackgroundScanner(context: Context, enabled: Boolean) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        if (!enabled) {
            scheduler.cancel(PERIODIC_JOB_ID)
            return
        }
        val existing = scheduler.allPendingJobs.any { it.id == PERIODIC_JOB_ID }
        if (existing) return

        val component = ComponentName(context, BistOpportunityScanJobService::class.java)
        val jobInfo = JobInfo.Builder(PERIODIC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15 * 60 * 1000L) // Play-compliant battery-friendly 15-min minimum interval
            .setPersisted(false)
            .build()
        runCatching { scheduler.schedule(jobInfo) }
    }
}
