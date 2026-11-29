package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.network.QrCodeUtils
import com.example.ui.components.AnimatedCrimsonButton
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.concurrent.Executors

@Composable
fun QrScannerDialog(
  onQrDecoded: (String) -> Boolean,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var manualQrInput by remember { mutableStateOf("") }
  var scanError by remember { mutableStateOf<String?>(null) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
      if (!granted) {
        scanError = "Camera permission denied. Paste the pairing payload below instead."
      }
    }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = ObsidianCard,
      border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonCore),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Scan Pairing QR Code",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_qr_scanner")) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = TextSecondary)
          }
        }

        Spacer(Modifier.height(10.dp))

        if (hasCameraPermission) {
          val executor = remember { Executors.newSingleThreadExecutor() }
          DisposableEffect(Unit) { onDispose { executor.shutdown() } }

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianVoid)
                .border(2.dp, CrimsonCore, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
          ) {
            AndroidView(
              factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                  {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview =
                      Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                      }
                    val analysis =
                      ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { imageAnalysis ->
                          imageAnalysis.setAnalyzer(executor) { imageProxy ->
                            try {
                              val buffer = imageProxy.planes[0].buffer
                              val data = ByteArray(buffer.remaining())
                              buffer.get(data)
                              val decoded =
                                QrCodeUtils.decodeQrFromYuv(
                                  data,
                                  imageProxy.width,
                                  imageProxy.height,
                                )
                              if (decoded != null) {
                                ContextCompat.getMainExecutor(ctx).execute {
                                  if (onQrDecoded(decoded)) {
                                    onDismiss()
                                  } else {
                                    scanError = "QR code is not a valid Ludo pairing token."
                                  }
                                }
                              }
                            } finally {
                              imageProxy.close()
                            }
                          }
                        }
                    runCatching {
                      cameraProvider.unbindAll()
                      cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                      )
                    }
                  },
                  ContextCompat.getMainExecutor(ctx),
                )
                previewView
              },
              modifier = Modifier.fillMaxWidth().height(220.dp),
            )
          }
        } else {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianVoid)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = "Camera access is required to scan live QR codes.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
              Spacer(Modifier.height(8.dp))
              AnimatedCrimsonButton(
                text = "Grant Camera Permission",
                testTag = "grant_camera_permission_button",
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              )
            }
          }
        }

        Spacer(Modifier.height(12.dp))
        Text(
          text = "Or paste LUDOCTRL:// pairing string",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
          value = manualQrInput,
          onValueChange = { manualQrInput = it },
          placeholder = { Text("LUDOCTRL://{...}") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("manual_qr_payload_input"),
        )
        scanError?.let {
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = StatusDanger,
            modifier = Modifier.padding(top = 6.dp),
          )
        }
        Spacer(Modifier.height(10.dp))
        AnimatedCrimsonButton(
          text = "Pair From Payload",
          testTag = "pair_from_payload_button",
          onClick = {
            if (onQrDecoded(manualQrInput)) {
              onDismiss()
            } else {
              scanError = "Invalid pairing payload format."
            }
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}
