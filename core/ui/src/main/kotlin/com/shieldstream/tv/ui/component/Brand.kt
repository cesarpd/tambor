package com.shieldstream.tv.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shieldstream.tv.ui.R

/**
 * Nombre visible de la app, junto al gatito. Es el wordmark propio del proyecto (tinta recortada al borde,
 * sin aire alrededor) para que quepa apretado en la cabecera sin escalar aire invisible.
 */
@Composable
fun TamborWordmark(
    modifier: Modifier = Modifier,
    height: Dp = 26.dp,
) {
    Image(
        painter = painterResource(R.drawable.tambor_wordmark),
        contentDescription = null,
        modifier = modifier.height(height),
    )
}
