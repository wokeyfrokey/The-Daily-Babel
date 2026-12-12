package com.dailybabel.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dailybabel.android.ui.BabelAppRoot
import com.dailybabel.android.ui.theme.BabelTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            BabelTheme {
                BabelAppRoot()
            }
        }
    }
}
