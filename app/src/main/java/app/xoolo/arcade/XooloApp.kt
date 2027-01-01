package app.xoolo.arcade

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

class XooloApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        // Firebase for notifications, set up from this app's own registration (each app has its own)
        if (BuildConfig.HAS_FIREBASE && com.google.firebase.FirebaseApp.getApps(this).isEmpty()) runCatching {
            com.google.firebase.FirebaseApp.initializeApp(this, com.google.firebase.FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FB_APPID).setApiKey(BuildConfig.FB_APIKEY)
                .setProjectId(BuildConfig.FB_PROJECT).setGcmSenderId(BuildConfig.FB_SENDER).build())
        }
        Xoolo.init(this)
        // before 2.13 an opened one-time photo could stay in the picture cache: empty it once (it fills again by itself)
        val P = Xoolo.prefs.p
        if (!P.getBoolean("cacheClean", false)) { runCatching { cacheDir.resolve("pictures").deleteRecursively() }; P.edit().putBoolean("cacheClean", true).apply() }
        runCatching { app.xoolo.arcade.remind.PhotoReminder.schedule(this) }
        runCatching { app.xoolo.arcade.update.AutoUpdate.schedule(this) }
        runCatching { app.xoolo.arcade.newyear.NewYear.arm(this) }
        // Honest presence, like the website: in the background this phone shows "Last seen…", never "Online".
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { Xoolo.appVisible(true) }
            override fun onStop(owner: LifecycleOwner) { Xoolo.appVisible(false) }
        })
    }

    /** Pictures load through our own connection (PIN cookie + private room key). The cache stays inside this app. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { Xoolo.http }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("pictures")).maxSizeBytes(250L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .crossfade(180)
        .build()
}
