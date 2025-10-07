package de.lukasneugebauer.nextcloudcookbook.settings.presentation.settings

import android.widget.Switch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import de.lukasneugebauer.nextcloudcookbook.core.presentation.ui.theme.NextcloudCookbookTheme
import de.lukasneugebauer.nextcloudcookbook.testing.ScreenshotCapture
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], packageName = "de.lukasneugebauer.nextcloudcookbook")
class SettingsScreenScreenshotTest {
    @Test
    fun settingsScreen_allowSelfSignedEnabled() {
        ScreenshotCapture.capture(name = "settings_allow_self_signed") {
            NextcloudCookbookTheme {
                Surface {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimensionResource(de.lukasneugebauer.nextcloudcookbook.R.dimen.padding_m)),
                        verticalArrangement = Arrangement.spacedBy(dimensionResource(de.lukasneugebauer.nextcloudcookbook.R.dimen.padding_s)),
                    ) {
                        Text(
                            text = stringResource(de.lukasneugebauer.nextcloudcookbook.R.string.settings_general),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(de.lukasneugebauer.nextcloudcookbook.R.string.settings_allow_self_signed),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(de.lukasneugebauer.nextcloudcookbook.R.string.settings_allow_self_signed_description),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            AndroidView(
                                factory = { context ->
                                    Switch(context).apply {
                                        layoutParams = android.view.ViewGroup.LayoutParams(
                                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                                        )
                                        isChecked = true
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
