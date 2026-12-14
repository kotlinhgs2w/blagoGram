package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

internal fun validBadge(text: String) =
    text.matches(Regex("[A-Za-zА-Яа-яЁё0-9_-]{1,12}")) &&
        text.lowercase() !in setOf("scam", "verified", "скам")

@Composable
fun AccountLabel(
    person: Obj?,
    title: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: TextUnit = TextUnit.Unspecified,
    weight: FontWeight = FontWeight.SemiBold,
    lines: Int = 1,
) {
    val status = person?.s("badge_status").orEmpty()
    val tag = person?.s("custom_badge").orEmpty()
    var info by remember(status, tag) { mutableStateOf("") }
    val shape = RoundedCornerShape(6.dp)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.weight(1f, fill = false), color = color, fontSize = size,
            fontWeight = weight, maxLines = lines, overflow = TextOverflow.Ellipsis)
        if (status == "verified") {
            Box(Modifier.size(24.dp).clickable(onClickLabel = "Проверенный пользователь") { info = status },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    val seal = Path()
                    for (i in 0 until 40) {
                        val angle = i * PI / 20
                        val radius = this.size.minDimension * if (i % 4 == 0) .42f else .5f
                        val x = center.x + radius * cos(angle).toFloat()
                        val y = center.y + radius * sin(angle).toFloat()
                        if (i == 0) seal.moveTo(x, y) else seal.lineTo(x, y)
                    }
                    seal.close()
                    drawPath(seal, Color(0xFF168CE8))
                }
                Icon(Icons.Default.Check, "Проверенный пользователь", Modifier.size(16.dp), tint = Color.White)
            }
        } else if (status == "scam") {
            Text("SCAM", Modifier.clip(shape).background(Color(0xFFFFEFEF))
                .border(1.dp, Color(0xFFD93238), shape).clickable { info = status }
                .padding(horizontal = 5.dp, vertical = 2.dp),
                color = Color(0xFFB91C26), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
        }
        if (tag.isNotEmpty()) {
            Text(tag, Modifier.widthIn(max = 86.dp).clip(shape).background(Color(0xFFEDE7FF))
                .clickable { info = "custom" }.padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color(0xFF4F32AF), fontSize = 11.sp, lineHeight = 14.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (info != "") {
        val heading = when (info) {
            "verified" -> "Проверенный пользователь"
            "scam" -> "Предупреждение SCAM"
            else -> tag
        }
        DialogBox(heading, { info = "" }) {
            Text(when (info) {
                "verified" -> "Владелец Blagogram отметил этот аккаунт как проверенный."
                "scam" -> "Владелец Blagogram отметил риск мошенничества. Не отправляйте деньги и коды доступа."
                else -> "Особый бейдж от владельца Blagogram."
            })
        }
    }
}
