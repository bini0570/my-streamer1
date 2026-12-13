package com.example.onelive.safety

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.onelive.ui.theme.InkPrimary
import com.example.onelive.ui.theme.InkSecondary
import com.example.onelive.ui.theme.OneLiveTheme
import com.example.onelive.ui.theme.PearlCanvas
import com.example.onelive.ui.theme.VermilionRed
import java.io.File

class CrashRecoveryActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REASON = "crash_reason"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reason = intent.getStringExtra(EXTRA_REASON)

        setContent {
            OneLiveTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PearlCanvas)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = null,
                        tint = VermilionRed,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "OneLive Recovered Safely",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = InkPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = reason?.takeIf { it.isNotBlank() }
                            ?: "An unexpected glitch was intercepted before freezing the app.",
                        style = MaterialTheme.typography.bodySmall.copy(color = InkSecondary),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { relaunchMain(clearCaches = false) },
                        colors = ButtonDefaults.buttonColors(containerColor = VermilionRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Restart OneLive", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { relaunchMain(clearCaches = true) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Cache & Restart", color = InkPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    private fun relaunchMain(clearCaches: Boolean) {
        if (clearCaches) {
            runCatching { cacheDir.deleteRecursively() }
            runCatching { File(filesDir, "onelive_global_tv_guide.json").delete() }
            CrashShield.clearSavedCrash(this)
        }
        val restart = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(restart)
        finish()
    }
}
