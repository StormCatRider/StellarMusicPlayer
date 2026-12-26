package com.stellar.musicplayer

import android.app.Application
import com.stellar.musicplayer.data.AdaptiveColors
import com.stellar.musicplayer.data.AudioQualityIndex
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.StatsDb
import com.stellar.musicplayer.data.TagOverrides
import com.stellar.musicplayer.data.TasteStore
import com.stellar.musicplayer.data.WaveformStore

class StellarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        PlaylistStore.init(this)
        TagOverrides.init(this)
        MusicRepository.init(this)
        PlaylistStore.keepFollowing()
        AudioQualityIndex.init(this)
        StatsDb.init(this)
        TasteStore.init(this)
        AdaptiveColors.init(this)
        WaveformStore.init(this)
    }
}
