package com.nmaclean.livetv.ui

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import com.nmaclean.livetv.R

/**
 * Activity hosting the 4-column Channel Grid view.
 */
class ChannelGridActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.main_browse_fragment, ChannelGuideFragment())
                .commit()
        }
    }
}
