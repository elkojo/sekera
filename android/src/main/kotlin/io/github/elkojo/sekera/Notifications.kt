package io.github.elkojo.sekera

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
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
import io.github.elkojo.sekera.ui.display
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind

object Notifications {
    const val SERVICE_ID = 1
    private const val NEWS_ID = 2
    private const val NEWS = "news"
    private const val SERVICE = "service"

    /** More than this at once becomes one summary. */
    private const val MOST = 4

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(NEWS, context.getString(R.string.channel_news), NotificationManager.IMPORTANCE_DEFAULT))
        manager.createNotificationChannel(NotificationChannel(SERVICE, context.getString(R.string.channel_service), NotificationManager.IMPORTANCE_MIN))
    }

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission") // checked first
    fun show(context: Context, group: Group, news: List<News>) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val texts = if (news.size > MOST) {
            listOf("summary" to context.resources.getQuantityString(R.plurals.news_many, news.size, news.size))
        } else {
            news.map { (if (it is News.NewMember) it.name else entryOf(it).id) to text(context, group, it) }
        }
        for ((tag, text) in texts) {
            val notification = NotificationCompat.Builder(context, NEWS).setSmallIcon(R.drawable.ic_notification).setContentTitle(group.name)
                .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open(context, group.id)).build()
            NotificationManagerCompat.from(context).notify("${group.id} $tag", NEWS_ID, notification)
        }
    }

    fun ofService(context: Context): Notification =
        NotificationCompat.Builder(context, SERVICE).setSmallIcon(R.drawable.ic_notification).setContentTitle(context.getString(R.string.instant_running))
            .setContentText(context.getString(R.string.instant_running_help)).setOngoing(true).setContentIntent(open(context, null)).build()

    private fun open(context: Context, group: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.GROUP, group)
        return PendingIntent.getActivity(context, group.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun entryOf(news: News): Entry = when (news) {
        is News.Added -> news.entry
        is News.Changed -> news.entry
        is News.Deleted -> news.entry
        is News.NewMember -> error("has no entry")
    }

    fun text(context: Context, group: Group, news: News): String {
        val author = news.author ?: context.getString(R.string.somebody)
        if (news is News.NewMember) return context.getString(R.string.news_member, author, news.name)
        val entry = entryOf(news)
        val amount = display(entry.amount, Currency.of(entry.currency)!!)
        if (news is News.Added && entry.kind == Kind.REPAYMENT) {
            return context.getString(R.string.news_repayment, author, group.nameOf(entry.paidBy.single().member), group.nameOf(entry.splitBetween.single().member), amount)
        }
        val kind = when (entry.kind) {
            Kind.EXPENSE -> R.string.expense
            Kind.INCOME -> R.string.income
            Kind.REPAYMENT -> R.string.repayment
        }
        val what = when (news) {
            is News.Changed -> R.string.news_changed
            is News.Deleted -> R.string.news_deleted
            else -> R.string.news_added
        }
        return context.getString(what, author, entry.note.ifEmpty { context.getString(kind) }, amount)
    }
}
