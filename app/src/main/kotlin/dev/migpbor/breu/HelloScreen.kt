package dev.migpbor.breu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

@Composable
fun HelloScreen(isHomeApp: Boolean, onSetAsHomeApp: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.large, Alignment.CenterVertically)
        ) {
            Text(
                text = stringResource(R.string.hello),
                style = BreuTheme.typography.pageTitle
            )
            if (!isHomeApp) {
                Button(onClick = onSetAsHomeApp) {
                    Text(text = stringResource(R.string.set_as_home_app))
                }
            }
        }
    }
}
