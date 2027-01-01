package eu.darken.capod.main.ui.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Bluetooth
import androidx.compose.material.icons.twotone.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import eu.darken.capod.R
import eu.darken.capod.common.compose.Preview2
import eu.darken.capod.common.compose.PreviewWrapper
import eu.darken.capod.common.error.ErrorEventHandler
import eu.darken.capod.common.navigation.NavigationEventHandler
import eu.darken.capod.common.tryStartActivity
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 2

@Composable
fun OnboardingScreenHost(vm: OnboardingViewModel = hiltViewModel()) {
    ErrorEventHandler(vm)
    NavigationEventHandler(vm)

    val context = LocalContext.current

    OnboardingScreen(
        onBluetoothSettings = { context.tryStartActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        onPrivacyPolicy = { vm.openPrivacyPolicy() },
        onFinish = { vm.finishOnboarding() },
    )
}

@Composable
fun OnboardingScreen(
    onBluetoothSettings: () -> Unit,
    onPrivacyPolicy: () -> Unit,
    onFinish: () -> Unit,
    initialPage: Int = 0,
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val lastPage = PAGE_COUNT - 1

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            OnboardingProgressBar(
                currentPage = pagerState.currentPage,
                pageCount = PAGE_COUNT,
                onSkip = if (pagerState.currentPage < lastPage) {
                    { scope.launch { pagerState.animateScrollToPage(lastPage) } }
                } else {
                    null
                },
            )

            Spacer(modifier = Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                userScrollEnabled = false,
            ) { page ->
                when (page) {
                    0 -> WelcomePage(
                        onBluetoothSettings = onBluetoothSettings,
                        onContinue = { scope.launch { pagerState.animateScrollToPage(1) } },
                    )

                    else -> PrivacyPage(
                        onPrivacyPolicy = onPrivacyPolicy,
                        onContinue = onFinish,
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePage(
    onBluetoothSettings: () -> Unit,
    onContinue: () -> Unit,
) = OnboardingPage(onContinue = onContinue) {
    OnboardingPageHeader(
        title = stringResource(R.string.onboarding_welcome_title),
        message = stringResource(R.string.onboarding_body1),
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = stringResource(R.string.onboarding_body2),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
    )

    Spacer(modifier = Modifier.height(24.dp))

    OnboardingInfoCard(
        icon = Icons.TwoTone.Bluetooth,
        title = stringResource(R.string.onboarding_pairing_title),
        description = stringResource(R.string.onboarding_pairing_description),
        action = stringResource(R.string.general_open_bluetooth_settings_action) to onBluetoothSettings,
    )

    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun PrivacyPage(
    onPrivacyPolicy: () -> Unit,
    onContinue: () -> Unit,
) = OnboardingPage(onContinue = onContinue) {
    OnboardingPageHeader(
        title = stringResource(R.string.onboarding_privacy_title),
        message = stringResource(R.string.onboarding_body3),
        messageAlpha = 0.8f,
    )

    Spacer(modifier = Modifier.height(16.dp))

    OutlinedButton(
        onClick = onPrivacyPolicy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(R.string.onboarding_privacy_read_action))
    }

    Spacer(modifier = Modifier.height(24.dp))

    OnboardingInfoCard(
        icon = Icons.TwoTone.Stars,
        title = stringResource(R.string.onboarding_pro_title),
        description = stringResource(R.string.onboarding_body4),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
    )

    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun OnboardingPage(
    onContinue: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Previews and screenshot tests render a single frame, so they start visible.
    val inPreview = LocalInspectionMode.current
    var isVisible by remember { mutableStateOf(inPreview) }
    LaunchedEffect(Unit) { isVisible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(400)) + slideInVertically(
                initialOffsetY = { 30 },
                animationSpec = tween(400),
            ),
            modifier = Modifier.weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                content = content,
            )
        }

        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = 400, delayMillis = 200)),
        ) {
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.general_continue_action))
            }
        }
    }
}

@Composable
private fun OnboardingPageHeader(
    title: String,
    message: String,
    messageAlpha: Float = 1f,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.splash_graphic2),
            contentDescription = null,
            modifier = Modifier.size(120.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = messageAlpha),
        )
    }
}

@Composable
private fun OnboardingInfoCard(
    icon: ImageVector,
    title: String,
    description: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    action: Pair<String, () -> Unit>? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (action == null) 8.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = iconTint,
                )
                Spacer(modifier = Modifier.size(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = contentColor,
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.8f),
                    )
                }
            }
            if (action != null) {
                TextButton(
                    onClick = action.second,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 8.dp, bottom = 4.dp),
                ) {
                    Text(text = action.first)
                }
            }
        }
    }
}

/** "N of M", page dots and Skip. Keeps its height on the last page, where Skip is gone. */
@Composable
private fun OnboardingProgressBar(
    currentPage: Int,
    pageCount: Int,
    onSkip: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.onboarding_progress_step, currentPage + 1, pageCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(pageCount) { index ->
                val isActive = index == currentPage
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (isActive) 20.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                            },
                        ),
                )
            }
        }

        if (onSkip != null) {
            TextButton(onClick = onSkip) {
                Text(text = stringResource(R.string.onboarding_skip_action))
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

@Preview2
@Composable
private fun OnboardingWelcomePreview() = PreviewWrapper {
    OnboardingScreen(onBluetoothSettings = {}, onPrivacyPolicy = {}, onFinish = {})
}

@Preview2
@Composable
private fun OnboardingPrivacyPreview() = PreviewWrapper {
    OnboardingScreen(onBluetoothSettings = {}, onPrivacyPolicy = {}, onFinish = {}, initialPage = 1)
}
