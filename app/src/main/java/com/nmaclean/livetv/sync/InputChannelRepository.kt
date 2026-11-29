package com.nmaclean.livetv.sync

import android.content.Context
import com.nmaclean.livetv.ui.TifUiRepository
import com.nmaclean.livetv.model.TvChannel

interface InputChannelRepository {
    fun loadChannels(context: Context): List<TvChannel>
}

class TvheadendChannelRepository : InputChannelRepository {
    override fun loadChannels(context: Context): List<TvChannel> {
        return TifUiRepository.getCachedChannels()
    }
}

class CombinedChannelRepository : InputChannelRepository {
    override fun loadChannels(context: Context): List<TvChannel> {
        return TifUiRepository.loadChannelsSync(context)
    }
}
