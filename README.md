# WinZen Tab 1.0.0
Animated, configurable tab list for **Paper 26.3** (api-version `26.3`, Java 25). Folia and Spigot are not supported.

## Build
- `./scripts/build-jar.sh` (Maven 3.9+, JDK 25, internet) gives `target/WinZenTab-1.0.0.jar`
- or `python3 package_jar.py /path/to/server/libraries`

## Install
Put the jar in `plugins/`, **remove other tab plugins**, restart. Edit with `/wzt editor`,
or edit `plugins/WinZenTab/config.yml` and run `/wzt reload`.

## Commands (`/winzentab`, `/wzt`, `/wztab`)
| Command | Permission (prefix `winzentab.command.`) | Default |
|---|---|---|
| help | help | everyone |
| toggle / toggle <player> | toggle / toggle.others | everyone / op |
| editor, reload, info, fonts, preview | same name | op |
| set, get, line, layout, group, anim | same name | op |

`winzentab.admin` grants all. Group membership: `winzentab.group.<name>`.

## Notes
- Fonts are Unicode look-alikes (no resource pack). Bold, sans, mono and script may be missing
  in some clients; check them with `/wzt fonts`.
- `toggle` hides header and footer for that player. Name formats are visible to everyone.
- `scroll`, `typewriter` and `shine` drop formatting tags and draw plain characters.
- Optional: PlaceholderAPI (placeholders), Vault (`%balance%`), LuckPerms (group permissions).
- In-game edits are written to config.yml; keep a backup of hand-formatted files.
