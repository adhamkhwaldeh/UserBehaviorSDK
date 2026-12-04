package com.behaviosec.android.sample.helpers

import com.github.adhamkhwaldeh.commonsdk.exceptions.BaseSDKException
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorEventModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorAccuracyChangedModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.MotionEventModel

// Simple extension function for formatting the float values
private fun Float.format(): String = String.format("%.2f", this)

fun SensorAccuracyChangedModel.toMessage(): String {
    return "Accuracy changed: " + accuracy + " at " + date
}

fun BaseSDKException.toMessage(): String {
    return "Error: " + this.message
}

fun MotionEventModel.toMessage(): String {
    //"Touch event: " + model.getEvent() + " at " + model.getDate()
    return "Touch event: " + event.x + ", " + event.y + " action " + event.action + " at " + date
}

fun SensorEventModel.toMessage(): String {
    if (this.event == null) {
        return "ACC: IDLE"
    } else {
        val values = event!!.values
        return "ACC: X=${values[0].format()}, Y=${values[1].format()}, Z=${values[2].format()}"
    }
}
