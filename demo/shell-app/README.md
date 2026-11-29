# shell-app

**Приклад** шелу на `framework` і [`shell-ui-kit`](../shell-ui-kit/README.md), а не частина фреймворку.

Зараз це панель layer-shell угорі екрана з островом посередині (перемикач workspaces). Тема рахується
з поточних шпалер: сервіс теми раз на три секунди питає `awww`, а `palette-core` дістає з картинки
палітру. Без `awww` тема лишається нейтральною.

## Запуск

```bash
./scripts/run.sh                      # release (LTO, лінкується довше)
./scripts/dev.sh                      # debug, лог у термінал і в build/dev.log
./scripts/dev.sh --watch              # перезбірка й перезапуск на кожну зміну .kt і .rs
./gradlew run                         # те саме, що release, під демоном Gradle

KN_SHELL_DEMO=1 ./scripts/run.sh      # ще й вікно з демонстрацією кіта
```

Панелі потрібен композитор із wlr-layer-shell. `hyprctl layers` показує її в шарі `TOP` з namespace
`kn-shell`. Якщо вже запущена інша панель (наприклад waybar), ця стане під нею.

## Де що лежить

Код у `src/linuxX64Main/kotlin/`:

| Шлях | Що там |
|---|---|
| `main.kt` | вікна шелу |
| `dev/knshell/app/ui/bar/` | острів і workspaces |
| `dev/knshell/app/ui/demo/` | вікно-демо кіта |
| `dev/knshell/app/ui/notifications/` | центр сповіщень на картках кіта |
| `dev/knshell/app/theme/` | шпалери, палітра, сервіс теми |
| `dev/knshell/app/ipc/` | сервер Unix-сокета |
| `dev/knshell/app/di/` | Koin |

Як писати власну панель: [`docs/bar-api.md`](../../docs/bar-api.md) і
[`docs/shell-api.md`](../../docs/shell-api.md). Як шпалери стають темою:
[`docs/theme.md`](../../docs/theme.md).
