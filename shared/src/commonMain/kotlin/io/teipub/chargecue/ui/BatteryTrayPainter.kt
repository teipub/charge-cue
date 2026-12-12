package io.teipub.chargecue.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter

/**
 * 트레이 아이콘: 가로형 배터리. 채움 너비는 가장 낮은 잔량, 경고 상태에서는 채움 대신 "!"를 그린다.
 *
 * [template]이 true면 검정 단색으로 그린다. macOS에서 `apple.awt.enableTemplateImages`와 함께 쓰면
 * 메뉴바 라이트/다크 모드에 맞춰 색이 바뀐다. 단색이라 경고는 색이 아니라 모양("!")으로 구분한다.
 */
class BatteryTrayPainter(
    private val level: Int?,
    private val warning: Boolean,
    private val template: Boolean,
) : Painter() {
    override val intrinsicSize: Size = Size(32f, 32f)

    override fun DrawScope.onDraw() {
        val u = size.minDimension / 32f
        val outline = if (template) Color.Black else Color(0xFF9E9E9E)
        val fill = when {
            template -> Color.Black
            warning -> Color(0xFFE53935)
            else -> Color(0xFF43A047)
        }

        // 본체 + 단자
        drawRoundRect(outline, Offset(2 * u, 9 * u), Size(24 * u, 14 * u), CornerRadius(3 * u), style = Stroke(2 * u))
        drawRoundRect(outline, Offset(27 * u, 13 * u), Size(3 * u, 6 * u), CornerRadius(1 * u))

        if (warning) {
            // "!" 표시
            drawRect(fill, Offset(13 * u, 11.5f * u), Size(2.5f * u, 6.5f * u))
            drawRect(fill, Offset(13 * u, 19.5f * u), Size(2.5f * u, 2 * u))
        } else if (level != null) {
            val inner = 20 * u
            val width = (inner * level.coerceIn(0, 100) / 100f).coerceAtLeast(if (level > 0) 2 * u else 0f)
            drawRoundRect(fill, Offset(4 * u, 11 * u), Size(width, 10 * u), CornerRadius(1.5f * u))
        }
    }
}
