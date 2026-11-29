// ---------------------------------------------------------------------------
// The canvases of the kit's catalog: the whole kit on one surface, and a mockup of a shell.
// ---------------------------------------------------------------------------

package canvases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.canvas
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.hExpand
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UAvatar
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UKbd
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.feedback.UAlert
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.feedback.USkeleton
import dev.knshell.uikit.components.form.UCheckbox
import dev.knshell.uikit.components.form.UChecked
import dev.knshell.uikit.components.form.UFormField
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.form.URadioGroup
import dev.knshell.uikit.components.form.URadioItem
import dev.knshell.uikit.components.form.USelect
import dev.knshell.uikit.components.form.USlider
import dev.knshell.uikit.components.form.USwitch
import dev.knshell.uikit.components.navigation.UTabItem
import dev.knshell.uikit.components.navigation.UTabs
import dev.knshell.uikit.components.overlays.UDropdownMenu
import dev.knshell.uikit.components.overlays.UMenuItem
import dev.knshell.uikit.components.overlays.UModal
import dev.knshell.uikit.components.overlays.UPopover
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.element.uButtonStories
import stories.support.OverlayStage

val kitShowcase = canvas("UI-кіт", category = "Showcase") {
    section("Кнопки й мітки") {
        block("Дії", width = 480) { Actions() }
        block("Мітки", width = 360) { Marks() }
        include(uButtonStories, "Variants", width = 760)
        include(uButtonStories, "States", width = 416)
    }
    section("Форма") {
        block("Поля", width = 380) { Fields() }
        block("Вибір", width = 320) { Choices() }
        block("Повідомлення", width = 452) { Messages() }
    }
    section("Навігація та шари") {
        block("Вкладки", width = 480) { Sections() }
        block("Меню, popover і діалог", width = 520) { Floating() }
    }
    section("Екрани") {
        block("Налаштування мережі", width = 420) { NetworkScreen() }
        block("Панель і сповіщення", width = 640) { ShellScreen() }
    }
}

val shellMockup = canvas("Мокап шелу", category = "Showcase", rowWidth = 1100) {
    block("Панель", width = 640) { ShellBar() }
    block("Сповіщення", width = 400) { Notifications() }
    block("Налаштування мережі", width = 420) { NetworkScreen() }
}

@Composable
private fun Actions() {
    var presses by remember { mutableStateOf(0) }
    Column(spacing = 12) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UButton("Зберегти", onClick = { presses++ }, leadingIcon = Lucide.Check)
            UButton("Скасувати", onClick = { presses = 0 }, variant = UVariant.Outline)
            UButton("Видалити", onClick = {}, color = UColor.Error)
        }
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UButton("Далі", onClick = { presses++ }, variant = UVariant.Soft, trailingIcon = Lucide.ArrowRight)
            UButton("Зберігаю", onClick = {}, loading = true)
            UButton("Недоступна", onClick = {}, disabled = true)
        }
        Label("Натиснуто: $presses", align = 0f)
    }
}

@Composable
private fun Marks() {
    Column(spacing = 12) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UBadge("Нове")
            UBadge("Увага", color = UColor.Warning)
            UBadge("12", color = UColor.Error, variant = UVariant.Solid)
            UBadge("Чернетка", color = UColor.Neutral, variant = UVariant.Outline)
        }
        USeparator(label = "клавіші")
        UKbd(listOf("Ctrl", "K"), modifier = Modifier.align(h = Align.Start))
        USeparator(label = "люди")
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UAvatar("Анна Бойко")
            UAvatar("Олег Петренко")
            UAvatar("Термінал", icon = Lucide.Terminal)
        }
    }
}

@Composable
private fun Fields() {
    var host by remember { mutableStateOf("workstation") }
    var volume by remember { mutableStateOf(60f) }
    var font by remember { mutableStateOf<String?>("Adwaita Sans") }
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        UFormField(
            "Ім'я хоста",
            description = "Лише латиниця.",
            error = "Ім'я не може бути порожнім.".takeIf { host.isBlank() },
        ) {
            UInput(host, { host = it })
        }
        UFormField("Шрифт") {
            USelect(listOf("Adwaita Sans", "JetBrains Mono", "Inter"), font, { font = it }, label = { it })
        }
        USlider(volume, { volume = it }, accessibleLabel = "Гучність")
        Label("Гучність: ${volume.toInt()}", align = 0f)
    }
}

@Composable
private fun Choices() {
    var all by remember { mutableStateOf(true) }
    var bluetooth by remember { mutableStateOf(false) }
    var position by remember { mutableStateOf("top") }
    Column(spacing = 12) {
        UCheckbox(if (all) UChecked.On else UChecked.Off, { all = it }, label = "Усі сповіщення")
        UCheckbox(UChecked.Mixed, {}, label = "Частково")
        USwitch(bluetooth, { bluetooth = it }, label = "Bluetooth")
        URadioGroup(
            listOf(URadioItem("top", "Згори"), URadioItem("bottom", "Знизу")),
            position,
            { position = it },
            legend = "Панель",
        )
    }
}

@Composable
private fun Messages() {
    Column(spacing = 12, modifier = Modifier.hExpand()) {
        UAlert("Мало місця", description = "Лишилось 2 ГБ.", color = UColor.Warning)
        UAlert("Оновлено", color = UColor.Success, onClose = {})
        UProgress(0.62f, accessibleLabel = "Копіювання")
        USkeleton(width = 260)
        USkeleton(width = 180)
    }
}

@Composable
private fun Sections() {
    var tab by remember { mutableStateOf("general") }
    UTabs(
        listOf(
            UTabItem("general", "Загальні"),
            UTabItem("sound", "Звук"),
            UTabItem("network", "Мережа", disabled = true),
            UTabItem("about", "Про систему"),
        ),
        tab,
        { tab = it },
        accessibleLabel = "Налаштування",
    ) { item -> Label("Розділ «${item.label}»", align = 0f) }
}

@Composable
private fun Floating() {
    var chosen by remember { mutableStateOf("нічого") }
    var popover by remember { mutableStateOf(false) }
    var modal by remember { mutableStateOf(false) }
    // The dialog covers the block, so the block takes its room up front.
    OverlayStage(width = 480, height = 260) {
        Row(spacing = 8, modifier = Modifier.align(h = Align.Start)) {
            UDropdownMenu(
                listOf(
                    listOf(
                        UMenuItem("Редагувати", onSelect = { chosen = "редагувати" }, icon = Lucide.Pencil),
                        UMenuItem("Копіювати", onSelect = { chosen = "копіювати" }, icon = Lucide.Copy),
                    ),
                    listOf(UMenuItem("Вийти", onSelect = { chosen = "вийти" }, color = UColor.Error)),
                ),
            ) { trigger ->
                UButton("Меню", onClick = trigger.onClick, modifier = trigger.modifier, variant = UVariant.Outline)
            }
            UPopover(
                popover,
                { popover = it },
                accessibleLabel = "Гучність",
                content = { Label("Тут може бути що завгодно.") },
            ) { trigger ->
                UButton("Popover", onClick = trigger.onClick, modifier = trigger.modifier, variant = UVariant.Outline)
            }
            UTooltip("Копіювати", kbds = listOf("Ctrl", "C")) { trigger ->
                UButton(
                    onClick = trigger.onClick,
                    modifier = trigger.modifier,
                    variant = UVariant.Soft,
                    leadingIcon = Lucide.Copy,
                    accessibleLabel = "Копіювати",
                )
            }
            UButton("Діалог", onClick = { modal = true })
        }
        Label("Вибрано: $chosen", align = 0f)
        UModal(
            modal,
            { modal = it },
            title = "Видалити простір?",
            description = "Вікна переїдуть у перший.",
            footer = {
                UButton("Скасувати", onClick = { modal = false }, variant = UVariant.Outline)
                UButton("Видалити", onClick = { modal = false }, color = UColor.Error)
            },
        )
    }
}
