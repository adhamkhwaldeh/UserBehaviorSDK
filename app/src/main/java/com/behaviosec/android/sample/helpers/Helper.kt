package com.behaviosec.android.sample.helpers

import com.github.adhamkhwaldeh.commonsdk.exceptions.BaseSDKException
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorEventModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorAccuracyChangedModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.MotionEventModel

object Helper {
    fun sensorEventMessage(model: SensorEventModel): String {
        return model.toMessage()
    }

    fun accuracyChangedMessage(model: SensorAccuracyChangedModel): String {
        return model.toMessage()
    }

    fun  managerErrorMessage(model: BaseSDKException):String{
        return model.toMessage()
    }

    fun  motionEventMessage(model: MotionEventModel):String{
        return model.toMessage()
    }


}