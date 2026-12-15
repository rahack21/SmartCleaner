package com.smartcleaner.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.smartcleaner.app.data.Prefs
import com.smartcleaner.app.worker.AutoCleanScheduler
import com.smartcleaner.app.worker.Notifier

class CleanerApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        AutoCleanScheduler.apply(this, Prefs(this))
    }

    // Lets thumbnails show video frames too (for duplicates & large files)
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}
