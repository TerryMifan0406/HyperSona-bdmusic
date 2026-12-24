package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.setSessionContent as setContent
import androidx.activity.enableEdgeToEdge

class MessageActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        setContent { MessageCenterHost(onBack = { finish() }) }
    }
}
