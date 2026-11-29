package com.nmaclean.iptv.ui.settings

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.GuidedStepSupportFragment
import com.nmaclean.iptv.ui.IptvWelcomeFragment

class M3uCurationActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            GuidedStepSupportFragment.addAsRoot(
                this,
                IptvWelcomeFragment(),
                android.R.id.content
            )
        }
    }
}
