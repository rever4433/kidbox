package com.tvkids.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvkids.app.data.LimitReachedReason
import com.tvkids.app.ui.components.TvPillButton
import com.tvkids.app.ui.theme.KidsColors
import kotlin.random.Random

@Composable
fun RestLimitOverlay(
    reason: LimitReachedReason,
    parentPin: String,
    watchedMinutesToday: Long,
    onUnlockExtraTime: () -> Unit,
    onBackToHome: () -> Unit
) {
    var showUnlockDialog by remember { mutableStateOf(false) }
    var answerInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val mathA = remember { Random.nextInt(6, 10) }
    val mathB = remember { Random.nextInt(4, 10) }
    val expectedAnswer = remember(parentPin, mathA, mathB) {
        if (parentPin.isNotBlank()) parentPin else (mathA * mathB).toString()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF00B1325)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = KidsColors.Surface,
            border = BorderStroke(3.dp, KidsColors.AccentKids),
            modifier = Modifier.padding(32.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 48.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(KidsColors.AccentKids.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = KidsColors.AccentHome,
                        modifier = Modifier.size(52.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "小眼睛需要休息一下啦！",
                    color = KidsColors.AccentHome,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.height(12.dp))

                val detailText = when (reason) {
                    LimitReachedReason.DAILY_TIME ->
                        "今天已经观看了约 $watchedMinutesToday 分钟，站起来活动一下、看看远处吧！"
                    LimitReachedReason.SESSION_EPISODES ->
                        "本次连续观看集数已达到上限，先休息一会儿再来接着看吧！"
                }
                Text(
                    text = detailText,
                    color = KidsColors.TextPrimary,
                    fontSize = 19.sp
                )

                Spacer(modifier = Modifier.height(28.dp))

                if (!showUnlockDialog) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TvPillButton(
                            text = "好的，先休息（回首页）",
                            selected = true,
                            accentColor = KidsColors.AccentKids,
                            onClick = onBackToHome
                        )
                        TvPillButton(
                            text = "家长延长 15 分钟",
                            onClick = { showUnlockDialog = true }
                        )
                    }
                } else {
                    val prompt = if (parentPin.isNotBlank()) {
                        "请输入家长 PIN 码以延长 15 分钟："
                    } else {
                        "家长验证：请计算 $mathA × $mathB = ?"
                    }
                    Text(
                        text = prompt,
                        color = KidsColors.AccentAnime,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = answerInput,
                        onValueChange = {
                            answerInput = it
                            errorText = null
                        },
                        singleLine = true,
                        label = { Text("输入答案") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KidsColors.AccentHome,
                            unfocusedBorderColor = KidsColors.TextSecondary,
                            focusedTextColor = KidsColors.TextPrimary,
                            unfocusedTextColor = KidsColors.TextPrimary
                        )
                    )
                    if (errorText != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = errorText!!, color = KidsColors.Danger, fontSize = 15.sp)
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TvPillButton(
                            text = "确认解锁",
                            selected = true,
                            accentColor = KidsColors.AccentHome,
                            onClick = {
                                if (answerInput.trim() == expectedAnswer) {
                                    onUnlockExtraTime()
                                } else {
                                    errorText = "验证未通过，请重试"
                                }
                            }
                        )
                        TvPillButton(
                            text = "取消",
                            onClick = {
                                showUnlockDialog = false
                                answerInput = ""
                                errorText = null
                            }
                        )
                    }
                }
            }
        }
    }
}
