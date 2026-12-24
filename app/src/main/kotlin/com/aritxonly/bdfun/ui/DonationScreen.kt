package com.aritxonly.bdfun.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.lerp
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.theme.TeakUiStyle
import com.aritxonly.bdfun.presentation.common.PageClickSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.R
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val AlipayBlue = Color(0xFF1677FF)
private val WeChatGreen = Color(0xFF07C160)

@Composable
fun DonationScreen() {
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val inset = TeakUiStyle.design.contentInset(TeakChromeDefaults.ContentHorizontalPadding)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
        .padding(top = TeakChromeDefaults.ContentTopPadding)) {
        Box(Modifier.padding(horizontal = inset)) { TeakLargeTitle("捐赠") }
        Spacer(Modifier.height(10.dp))
        DonationMethods(pager) { target ->
            scope.launch {
                if (TeakMotion.enabled) pager.animateScrollToPage(target, animationSpec = PageClickSpec)
                else pager.scrollToPage(target)
            }
        }
        HorizontalPager(
            state = pager, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = inset),
            pageSpacing = 14.dp, beyondViewportPageCount = 1,
        ) { method -> DonationQrCard(method) }
        Box(Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 16.dp), contentAlignment = Alignment.Center) {
            Text("感谢您对开源社区的支持与贡献", color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
        }
    }
}

// 两侧各补半个全角字宽，和「支付宝」同宽，由直播分类组件统一处理碰撞、回弹和逐枚裁剪。
private val donationChips = listOf(TeakChip(0, "\u2002微信\u2002"), TeakChip(1, "支付宝"))

@Composable
private fun DonationMethods(pager: PagerState, select: (Int) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val gap = 12.dp
    val fontSize = 14.sp
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = fontSize))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelsWidth = remember(measurer, style, density) {
        donationChips.sumOf { measurer.measure(AnnotatedString(it.label), style, maxLines = 1).size.width }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val padding = with(density) {
            (((constraints.maxWidth - gap.roundToPx() - labelsWidth).coerceAtLeast(0) / 4).toDp() - 12.dp).coerceAtLeast(0.dp)
        }
        val progress = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
        MiuixTheme(colors = colors.copy(primary = lerp(WeChatGreen, AlipayBlue, progress))) {
            TeakSlidingChipRow(
                chips = donationChips,
                selectedKey = pager.targetPage,
                onSelect = { select(it.key as Int) },
                height = 40.dp,
                horizontalPadding = padding,
                contentStartPadding = 24.dp,
                spacing = gap,
                fontSize = fontSize,
                elasticTravel = true,
                chipBackgroundColor = colors.surfaceContainerHigh,
            )
        }
    }
}

@Composable
private fun DonationQrCard(method: Int) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val qrWidth = (maxHeight - 76.dp).coerceAtLeast(1.dp)
        if (method == 0) {
            Row(
                modifier = Modifier.widthIn(max = qrWidth * 2 + 14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DonationQr(
                    image = R.drawable.donation_qr,
                    name = "绮锡Teak",
                    description = "绮锡Teak 微信收款码",
                    accent = WeChatGreen,
                    modifier = Modifier.weight(1f),
                )
                DonationQr(
                    image = R.drawable.donation_qr_partner,
                    name = "音唯AritxOnly",
                    description = "音唯AritxOnly 微信收款码",
                    accent = WeChatGreen,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            DonationQr(
                image = R.drawable.donation_alipay,
                name = "绮锡Teak",
                description = "绮锡Teak 支付宝收款码",
                accent = AlipayBlue,
                modifier = Modifier.width(minOf(maxWidth * 0.72f, qrWidth)),
            )
        }
    }
}

/** 一张收款码 + 名字 + 对应颜色的「保存二维码」胶囊。 */
@Composable
private fun DonationQr(
    image: Int,
    name: String,
    description: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                // 两张收款码统一圆角，避免外层圆角矩形改完后一张有一张没有。
                .clip(RoundedCornerShape(16.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = name,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 12.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .height(30.dp)
                .clip(Capsule())
                .background(accent)
                .clickable(interactionSource = null, indication = null) {
                    scope.launch {
                        val ok = ImageSaver.saveDrawable(context, image, name + "_" + description)
                        context.showToast(if (ok) "二维码已保存到相册" else "保存失败")
                    }
                }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "保存二维码",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
