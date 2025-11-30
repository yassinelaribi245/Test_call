package com.yassine.test_call

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer

class MainActivity : ComponentActivity() {

    private val vm: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch { vm.loadAllCameraCodes() }

        setContent {
            MaterialTheme {
                CameraScreen(vm = vm)
            }
        }
    }

    override fun onDestroy() {
        vm.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun CameraScreen(vm: CameraViewModel) {
    val context = LocalContext.current
    val surface = remember { SurfaceViewRenderer(context) }

    DisposableEffect(Unit) {
        vm.setSurface(surface)
        onDispose {
            vm.stopCameraCapture()
            vm.clearSurface()
            surface.release()
        }
    }

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CodeDropDown(
            codes = vm.allCodes,
            status = vm.fetchStatus,
            onSelect = { vm.selectCode(it) }
        )

        AndroidView(
            factory = { surface },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Button(onClick = { vm.shutdown(); (context as? ComponentActivity)?.finish() }) {
            Text("STOP")
        }
    }

    // start camera only after surface is attached
    LaunchedEffect(Unit) {
        if (vm.selectedCode != null) vm.selectCode(vm.selectedCode!!)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeDropDown(
    codes: List<String>,
    status: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(codes.firstOrNull() ?: "") }

    Column(Modifier.padding(16.dp)) {
        Text(text = status, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selected,
                onValueChange = {},
                readOnly = true,
                label = { Text("Camera code") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth(),
                enabled = codes.isNotEmpty()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                codes.forEach {
                    DropdownMenuItem(
                        text = { Text(it) },
                        onClick = {
                            selected = it
                            expanded = false
                            onSelect(it)
                        }
                    )
                }
            }
        }
    }
}