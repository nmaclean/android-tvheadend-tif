package com.nmaclean.tvheadend.sync

import android.content.Context
import com.nmaclean.tvheadend.ui.TifUiRepository
import com.nmaclean.tvheadend.model.TvhChannel

interface InputChannelRepository {
    fun loadChannels(context: Context): List<TvhChannel>
}

class TvheadendChannelRepository : InputChannelRepository {
    override fun loadChannels(context: Context): List<TvhChannel> {
        return TifUiRepository.getCachedChannels()
    }
}

class CombinedChannelRepository : InputChannelRepository {
    override fun loadChannels(context: Context): List<TvhChannel> {
        return TifUiRepository.loadChannelsSync(context)
    }
}
