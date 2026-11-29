// ---------------------------------------------------------------------------
// Whole screens put together from the kit, as a shell would use it. Their data is made up; what the
// widgets change stays in the block they are shown in.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.padding
import dev.knshell.compose.weight
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UAvatar
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.feedback.UToastCard
import dev.knshell.uikit.components.feedback.UToastReply
import dev.knshell.uikit.components.form.UCheckbox
import dev.knshell.uikit.components.form.UChecked
import dev.knshell.uikit.components.form.UFormField
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.form.UInputType
import dev.knshell.uikit.components.form.USwitch
import dev.knshell.uikit.components.navigation.UAccordion
import dev.knshell.uikit.components.navigation.UAccordionItem
import dev.knshell.uikit.core.UAction
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UTheme

private val networks = listOf(
    UAccordionItem("home", "home-5G", icon = Lucide.Wifi),
    UAccordionItem("office", "office", icon = Lucide.Wifi),
    UAccordionItem("guest", "guest", icon = Lucide.Wifi),
)

/** Network settings: a switch, the networks around and the password of one. */
@Composable
fun NetworkScreen() {
    var wifi by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf(setOf("home")) }
    var password by remember { mutableStateOf("secret123") }
    var always by remember { mutableStateOf(true) }
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        Label("Мережа", align = 0f, modifier = Modifier.uFont(size = 15).extraBold())
        USwitch(wifi, { wifi = it }, label = "Wi-Fi", description = if (wifi) "Увімкнено" else "Вимкнено")
        UAccordion(networks, open, { open = it }) { network ->
            Label(
                if (network.id == "home") "Підключено · 5 ГГц · сигнал добрий" else "Захищена мережа",
                align = 0f,
                modifier = Modifier.uTextColor(UTheme.tokens.colors.mutedForeground),
            )
        }
        UFormField("Пароль", description = "Щонайменше 8 символів.") {
            UInput(password, { password = it }, type = UInputType.Password, disabled = !wifi)
        }
        UCheckbox(
            if (always) UChecked.On else UChecked.Off,
            { always = it },
            label = "Підключатися автоматично",
            disabled = !wifi,
        )
        Row(spacing = 8, modifier = Modifier.align(h = Align.End)) {
            UButton("Забути", onClick = { password = "" }, color = UColor.Error, variant = UVariant.Ghost)
            UButton("Підключити", onClick = { wifi = true }, disabled = password.length < 8)
        }
    }
}

/** The bar of a shell: workspaces, the clock and the state of the machine. */
@Composable
fun ShellBar() {
    var workspace by remember { mutableStateOf(1) }
    UCard(modifier = Modifier.hExpand()) {
        Row(spacing = 8, modifier = Modifier.hExpand()) {
            (1..4).forEach { number ->
                UButton(
                    number.toString(),
                    onClick = { workspace = number },
                    size = USize.Sm,
                    variant = if (number == workspace) UVariant.Solid else UVariant.Ghost,
                    accessibleLabel = "Робочий простір $number",
                )
            }
            Box(Modifier.weight())
            Label("13:48", modifier = Modifier.extraBold().align(v = Align.Center))
            Box(Modifier.weight())
            UBadge("Wi-Fi", leadingIcon = Lucide.Wifi)
            UBadge("42%", color = UColor.Warning)
            UAvatar("Анна Бойко", size = USize.Sm)
        }
    }
}

/** Notifications as a shell stacks them: one to answer, one with actions that counts down. */
@Composable
fun Notifications() {
    var sent by remember { mutableStateOf<String?>(null) }
    Column(spacing = 10, modifier = Modifier.align(h = Align.End)) {
        UToastCard(
            "Чат · Дизайн",
            description = sent?.let { "Ви: $it" } ?: "Подивись на новий фон",
            color = UColor.Info,
            icon = Lucide.MessageSquare,
            reply = UToastReply(onSend = { sent = it }),
            onClose = { sent = null },
        )
        UToastCard(
            "Знімок збережено",
            description = "~/Pictures/shot.png",
            color = UColor.Success,
            icon = Lucide.Check,
            actions = listOf(
                UAction("Відкрити") {},
                UAction("Копіювати") {},
            ),
            progress = 0.6f,
            onClose = {},
        )
    }
}

/** A bar with its notifications under it, as the corner of a screen. */
@Composable
fun ShellScreen() {
    Column(spacing = 16, modifier = Modifier.hExpand().padding(all = 4)) {
        ShellBar()
        Notifications()
    }
}
