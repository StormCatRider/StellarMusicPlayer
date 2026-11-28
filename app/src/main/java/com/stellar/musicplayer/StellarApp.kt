package com.stellar.musicplayer

import android.app.Application
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.SettingsStore

class StellarApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        PlaylistStore.init(this)
        MusicRepository.init(this)
    }
}
