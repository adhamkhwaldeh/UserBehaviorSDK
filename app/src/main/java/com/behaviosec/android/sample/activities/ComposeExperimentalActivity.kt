package com.behaviosec.android.sample.activities

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.behaviosec.android.sample.R
import com.behaviosec.android.sample.helpers.formatSensorsResult
import com.behaviosec.android.sample.helpers.formatTouchResult
import com.behaviosec.android.sample.ui.DisplayButtons
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerAccelerometerSensorKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.MotionEventModel
import com.github.adhamkhwaldeh.userBehaviorSDKCompose.ProvideUserBehaviorSDK
import com.github.adhamkhwaldeh.userBehaviorSDKCompose.collectViewTouchEvents
import com.github.adhamkhwaldeh.userBehaviorSDKCompose.rememberSensorManager
import com.github.adhamkhwaldeh.userBehaviorSDKCompose.rememberActivityTouchManager
import com.github.adhamkhwaldeh.userBehaviorSDKKtx.SensorsResult
import com.github.adhamkhwaldeh.userBehaviorSDKKtx.sensorResultFlow
import com.github.adhamkhwaldeh.userBehaviorSDKKtx.touchResultFlow
import org.koin.android.ext.android.get

class ComposeExperimentalActivity : ComponentActivity() {

    private val userBehaviorCoreSDK: UserBehaviorCoreSDK by lazy { get() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Provide the SDK instance to the composable tree
            ProvideUserBehaviorSDK(userBehaviorCoreSDK) {
                ComposeSampleScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeSampleScreen() {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Compose Sample (SDK Extensions)") }) }
    ) { padding ->
        UserBehaviorScreen(modifier = Modifier.padding(padding))
    }
}

//@OptIn(ExperimentalUserBehaviorSDKComposeApi::class)
@Composable
fun UserBehaviorScreen(modifier: Modifier = Modifier) {
    val scrollState = rememberScrollState()

    // --- State Management within the Composable ---
    var accelerometerData by remember { mutableStateOf<Result<SensorsResult>?>(null) }
    var activityTouchData by remember { mutableStateOf<Result<MotionEventModel>?>(null) }
    var viewTouchData by remember { mutableStateOf<Result<MotionEventModel>?>(null) }

    // 1. Create a state variable to control the collection
    var isViewTouchEnabled by remember { mutableStateOf(false) }

    // --- Manager and Event Collection ---
    // 1. Remember and manage the Accelerometer manager's lifecycle
    val accelerometerManager = rememberSensorManager(ManagerAccelerometerSensorKey)
    LaunchedEffect(accelerometerManager) {
        accelerometerManager.sensorResultFlow().collect {
            accelerometerData = it
        }
    }

    // 2. Remember and manage the Activity Touch manager's lifecycle
    val activityTouchManager = rememberActivityTouchManager()
    LaunchedEffect(activityTouchManager) {
        activityTouchManager.touchResultFlow().collect {
            activityTouchData = it
        }
    }


    // --- UI Layout ---
    Column(
        modifier = modifier
            .fillMaxSize()
            .fillMaxHeight()
            .padding(dimensionResource(id = R.dimen.field_margin))
            .verticalScroll(scrollState)
    ) {
        // --- Accelerometer Section ---
        Text(
            text = "Accelerometer",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        )
        // Buttons are now just for display, as managers auto-start/stop
        DisplayButtons(onStartClick = {
            accelerometerManager.start()
        }, onStopClick = {
            accelerometerManager.stop()
        })
        // Display formatted data
        val (accelMsg, accelColor) = formatSensorsResult(accelerometerData)
        Text(text = accelMsg, color = accelColor)

        // --- Touch Activity Section ---
        Text(
            text = "Touch Activity",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 16.dp)
        )
        DisplayButtons(onStartClick = {
            activityTouchManager.start()
        }, onStopClick = {
            activityTouchManager.stop()
        })
        val (activityMsg, activityColor) = formatTouchResult(activityTouchData)
        Text(text = activityMsg, color = activityColor)


        // --- Touch Green View Section ---
        Text(
            text = "Touch Green View",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 16.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Enable touch collection on the green box:", modifier = Modifier.weight(1f))
            Switch(
                checked = isViewTouchEnabled,
                onCheckedChange = { isViewTouchEnabled = it }
            )
        }
        val (viewMsg, viewColor) = formatTouchResult(viewTouchData)
        Text(text = viewMsg, color = viewColor)

        // 3. Use the modifier to collect touch events for this specific view
        // Conditionally apply the modifier to collect touch events.
        // This is more efficient as the manager is only created and started when needed.
        val touchModifier = if (isViewTouchEnabled) {
            Modifier.collectViewTouchEvents { result ->
                viewTouchData = result
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .padding(top = 8.dp)
                .background(Color(0xFF388E3C)) // holo_green_dark
                .then(touchModifier) // Chain the conditional modifier
        )

    }
}


@Preview(showBackground = true)
@Composable
fun ComposeSampleScreenPreview() {
    // A dummy context is required for the SDK builder.
    val dummyContext = object : Application() {}
    // Previews will crash if the CompositionLocal is not provided.
    // We provide a dummy instance of the SDK for rendering purposes.
    val dummySDK = UserBehaviorCoreSDK.Builder(dummyContext).build()

    ProvideUserBehaviorSDK(sdk = dummySDK) {
        ComposeSampleScreen()
    }
}
