package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun SearchPill(value: String, hint: String, modifier: Modifier = Modifier, change: (String) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    BasicTextField(value, change, singleLine = true,
        modifier = modifier.fillMaxWidth().background(ink.copy(.055f), CircleShape),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Search,null,tint = ink.copy(.55f), modifier = Modifier.size(21.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = ink.copy(.55f))
                    inner()
                }
                if (value.isNotEmpty()) IconButton({ change("") },Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close,"Очистить",Modifier.size(17.dp))
                }
            }
        })
}

@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp))
        .background(MaterialTheme.colorScheme.surface),content = content)
}

@Composable
fun Shortcut(icon: ImageVector, tint: Color, label: String, detail: String = "", go: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = go).padding(15.dp,11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(32.dp).background(Brush.verticalGradient(listOf(
            lerp(tint,Color.White,.22f),tint)),RoundedCornerShape(10.dp)),contentAlignment = Alignment.Center) {
            Icon(icon,null,tint = Color.White,modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label,fontWeight = FontWeight.Medium)
            if (detail.isNotEmpty()) Note(detail)
        }
        Text("›",color = MaterialTheme.colorScheme.onSurfaceVariant.copy(.55f),fontSize = 22.sp)
    }
}

@Composable
fun Preferences(vm: Model) {
    val p = vm.me
    Scroll {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.clickable { vm.go("Аккаунт") }) {
                Face(vm,p,94)
                Box(Modifier.align(Alignment.BottomEnd).size(30.dp)
                    .background(violet,CircleShape).border(2.dp,MaterialTheme.colorScheme.background,CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Edit,"Изменить профиль",Modifier.size(16.dp),tint = Color.White)
                }
            }
            AccountLabel(p,p.s("name"),size = 23.sp,weight = FontWeight.Bold)
            if (p.s("username").isNotEmpty()) Text("@"+p.s("username"),color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GroupCard {
            Shortcut(Icons.Default.AccountCircle,violet,"Аккаунт","Фото, имя, статус и приватность") { vm.go("Аккаунт") }
            Shortcut(Icons.Default.Person,Color(0xFF8770DA),"Мой профиль","День рождения, канал и музыка") { vm.go("Мой профиль") }
            Shortcut(Icons.Default.Settings,Color(0xFFF39A18),"Оформление","Liquid Glass, темы и обои") { vm.go("Оформление") }
        }
        GroupCard {
            Shortcut(Icons.Default.PlayArrow,Color(0xFFEB618C),"Истории","Публикации на 24 часа и архив") { vm.go("Истории") }
            Shortcut(Icons.Default.Star,Color(0xFF3397ED),"Избранное","Заметки и сохранённые сообщения") { vm.go("Избранное") }
        }
        GroupCard {
            Shortcut(Icons.Default.Lock,Color(0xFF31B258),"Защита","Блокировка приложения и чёрный список") { vm.go("Защита") }
            Shortcut(Icons.Default.Check,Color(0xFF26A6C6),"Активные сессии","Устройства и управление входом") { vm.go("Сессии") }
        }
        GroupCard {
            Shortcut(presentIcon,Color(0xFFFF8B22),"Отправить подарок","Себе или другому пользователю за Blago") { vm.go("Отправить подарок") }
            Shortcut(Icons.Default.ShoppingCart,Color(0xFF7956D9),"Маркет","Подарки, имена и номера") { vm.go("Маркет") }
            Shortcut(Icons.Default.Refresh,Color(0xFF328AE6),"Обмены","Предложения и рейтинг коллекций") { vm.go("Обмены") }
        }
        GroupCard {
            Shortcut(Icons.Default.Star,Color(0xFF09A99F),"Кошелёк",vm.home.s("balance")+" Blago") { vm.go("Blago") }
            Shortcut(presentIcon,Color(0xFF38B76C),"Промокоды","Активировать код на Blago") { vm.go("Промокоды") }
            Shortcut(Icons.Default.Favorite,Color(0xFFE5547B),"Premium","Подписка для себя или в подарок") { vm.go("Premium") }
        }
        if (p.b("owner")) {
            GroupCard {
                Shortcut(Icons.Default.Person,violet,"Панель владельца","Аккаунты, Blago и коллекции") { vm.go("Управление") }
                Shortcut(Icons.Default.Settings,Color(0xFF7056BC),"Панель Beta","Цены, бонусы, промокоды и жалобы") { vm.go("Панель Beta") }
            }
        } else OwnerBinding(vm)
        TextButton({ vm.logout() }) { Text("Выйти из аккаунта", color = MaterialTheme.colorScheme.error) }
        Note("Blagogram · Liquid Glass · " + BuildConfig.VERSION_NAME)
        Spacer(Modifier.height(dockSpace))
    }
}

@Composable
fun RowScope.ProfileShortcut(icon: ImageVector, label: String, action: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
        .clickable(onClick = action).padding(vertical = 10.dp),horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon,null,Modifier.size(22.dp))
        Text(label,fontSize = 12.sp,fontWeight = FontWeight.SemiBold)
    }
}

private val presentIcon by lazy {
    ImageVector.Builder("Present",24.dp,24.dp,24f,24f).apply {
        path(fill=SolidColor(Color.White)) {
            moveTo(2f,8f); horizontalLineTo(11f); verticalLineTo(12f); horizontalLineTo(2f); close()
            moveTo(13f,8f); horizontalLineTo(22f); verticalLineTo(12f); horizontalLineTo(13f); close()
            moveTo(4f,13f); horizontalLineTo(11f); verticalLineTo(22f); horizontalLineTo(4f); close()
            moveTo(13f,13f); horizontalLineTo(20f); verticalLineTo(22f); horizontalLineTo(13f); close()
        }
        path(stroke=SolidColor(Color.White),strokeLineWidth=1.8f) {
            moveTo(12f,8f); curveTo(11f,-1f,0f,4f,8f,8f); horizontalLineTo(16f)
            curveTo(24f,4f,13f,-1f,12f,8f)
        }
    }.build()
}
