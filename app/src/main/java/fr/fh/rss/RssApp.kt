package fr.fh.rss

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import fr.fh.rss.data.FeedRepository
import fr.fh.rss.data.SettingsRepository
import fr.fh.rss.data.db.AppDatabase
import fr.fh.rss.data.net.Http
import fr.fh.rss.data.net.Reseau
import fr.fh.rss.work.RefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RssApp : Application() {

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // WorkManager oublie ses tâches après une restauration ou une remise à
        // zéro de ses données. Sans ce rappel, la veille périodique s'arrêtait
        // en silence alors que le réglage restait activé. L'appel est idempotent
        // (enqueueUniquePeriodicWork avec ExistingPeriodicWorkPolicy.UPDATE).
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val reglages = container.settings.flow.first()
                RefreshScheduler.programmer(
                    this@RssApp,
                    reglages.collectePeriodique,
                    reglages.intervalleMinutes,
                    reglages.wifiUniquement,
                )
            }
        }
    }
}

/** Injection simple : une seule instance de chaque brique, sans framework. */
class AppContainer(context: Context) {

    private val app: Context = context.applicationContext

    private val base by lazy { AppDatabase.build(app) }

    val settings: SettingsRepository by lazy { SettingsRepository(app) }

    private val http: Http by lazy {
        Http("RSSbyFabriceHeuvrard/${BuildConfig.VERSION_NAME} (Android)")
    }

    val repository: FeedRepository by lazy {
        FeedRepository(
            folderDao = base.folderDao(),
            feedDao = base.feedDao(),
            articleDao = base.articleDao(),
            http = http,
            archiveMax = { settings.flow.first().archiveMax },
            transaction = { bloc -> base.withTransaction { bloc() } },
            reseauDisponible = { Reseau.disponible(app) },
        )
    }
}
