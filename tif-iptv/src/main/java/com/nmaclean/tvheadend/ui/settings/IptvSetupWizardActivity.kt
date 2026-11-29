package com.nmaclean.tvheadend.ui.settings

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.GuidedStepSupportFragment
import com.nmaclean.tvheadend.iptv.ui.IptvWelcomeFragment

/**
 * Standard Leanback GuidedStepSupportFragment TV Setup Wizard for IPTV Stream Input,
 * matching TvheadendInputService (TvhSetupFragment) and Android TV Live Channels / Sony TV TIF UI.
 */
class IptvSetupWizardActivity : FragmentActivity() {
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
