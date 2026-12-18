package app.dailylife

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.theme.DailyLifeTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val language = LocalConfiguration.current.locales[0].language
            DailyLifeTheme(if (language == "ar") Lang.AR else Lang.EN) {
                AppNav()
            }
        }
    }
}
