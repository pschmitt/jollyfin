package dev.pschmitt.jellyfin.errorreporting

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import io.sentry.Breadcrumb
import io.sentry.KeyValueCollectionBehavior
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.android.core.SentryAndroid
import io.sentry.android.core.SentryAndroidOptions
import io.sentry.protocol.Message
import io.sentry.protocol.SentryStackTrace
import io.sentry.transport.ITransportGate

/** Starts Sentry only while the user's saved crash-reporting preference is on. */
object SentryReporting {
    private const val DSN =
        "https://3dda582d20c862d9fe9b1e8862844427@o4510765664501760.ingest.de.sentry.io/4512515431268432"

    @Volatile private var reportingEnabled = false
    private var running = false

    @Synchronized
    fun apply(context: Context, enabled: Boolean) {
        reportingEnabled = enabled
        if (!enabled) {
            if (running) Sentry.close()
            running = false
            return
        }
        if (running) return
        SentryAndroid.init(context.applicationContext) { options -> configure(context, options) }
        running = true
    }

    private fun configure(context: Context, options: SentryAndroidOptions) {
        val packageInfo = packageInfo(context)
        val version = packageInfo.versionName ?: "unknown"
        options.dsn = DSN
        options.environment =
            if (
                context.applicationInfo.flags and
                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
            ) {
                "development"
            } else {
                "production"
            }
        options.release = "jollyfin@$version"
        options.dist = packageInfo.versionCode.toString()
        options.dataCollection.apply {
            userInfo = false
            cookies = KeyValueCollectionBehavior.off()
            urlQueryParams = KeyValueCollectionBehavior.off()
            httpBodies = emptySet()
            databaseQueryData = false
            filePaths = false
            httpHeaders.request = KeyValueCollectionBehavior.off()
            httpHeaders.response = KeyValueCollectionBehavior.off()
            graphql.document = false
            graphql.variables = false
        }
        options.isEnableNdk = false
        options.isEnableAutoSessionTracking = false
        options.isEnableUserInteractionBreadcrumbs = false
        options.isEnableActivityLifecycleBreadcrumbs = false
        options.isEnableAppComponentBreadcrumbs = false
        options.isEnableSystemEventBreadcrumbs = false
        options.isEnableNetworkEventBreadcrumbs = false
        options.isEnableAppLifecycleBreadcrumbs = false
        options.isAttachScreenshot = false
        options.isAttachViewHierarchy = false
        options.maxBreadcrumbs = 0
        options.tracesSampleRate = null
        options.profilesSampleRate = null
        options.shutdownTimeoutMillis = 0
        val networkGate = options.transportGate
        options.setTransportGate(ITransportGate { reportingEnabled && networkGate.isConnected })
        options.setBeforeBreadcrumb { _: Breadcrumb, _ -> null }
        options.setBeforeSend { event, _ ->
            if (reportingEnabled) SentryEventScrubber.scrub(event) else null
        }
    }

    @Suppress("DEPRECATION")
    private fun packageInfo(context: Context): PackageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
}

/** Removes account/request data and user-entered text before an event leaves the device. */
object SentryEventScrubber {
    fun scrub(event: SentryEvent): SentryEvent {
        event.user = null
        event.request = null
        event.serverName = null
        event.breadcrumbs = null
        event.unknown = null
        event.tags = emptyMap()
        event.setExtras(emptyMap())
        event.contexts.clear()
        event.message = Message().apply { message = "Application error" }
        event.exceptions?.forEach { exception ->
            exception.value = "[redacted]"
            exception.unknown = null
            exception.stacktrace?.scrubSensitiveData()
        }
        event.threads?.forEach { thread ->
            thread.name = null
            thread.unknown = null
            thread.stacktrace?.scrubSensitiveData()
        }
        return event
    }

    private fun SentryStackTrace.scrubSensitiveData() {
        registers = null
        unknown = null
        frames?.forEach { frame ->
            frame.vars = null
            frame.contextLine = null
            frame.preContext = null
            frame.postContext = null
            frame.unknown = null
        }
    }
}
