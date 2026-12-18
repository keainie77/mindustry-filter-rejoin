### Chat filtering & auto-reconnect
### 聊天过滤 & 自动重连

---

Automatically filters server chat messages and server popups; automatically reconnects after a network drop once you have entered a server.
Works on desktop (Windows / Linux / macOS) and Android.

自动过滤服务器聊天消息与服务器弹窗；进入服务器后掉线自动重连。
支持 桌面端（Windows / Linux / macOS）和 Android。

---

## Rules

Open **Settings → Mods → Chat Filter & Rejoin → Edit chat rules / Edit chat whitelist / Edit popup rules**.
Rules are stored inside the game settings and can also be imported/exported as
`rules.txt`, `chat_whitelist.txt`, `popup_rules.txt`, `popup_whitelist.txt` in the mod's config folder.
The whitelist is checked before the rules and wins: a whitelisted chat message is never dropped, and a whitelisted
popup always passes.

**Default rule lists are commented examples only** — nothing is filtered until you write or uncomment a rule.
That is intentional: everyone wants a different filter. The editor's "Restore default rules" button brings
back the commented examples; remove the leading `#` to enable one.

- One Java regex per line; matching is `Pattern.find()`, i.e. a substring match (like JS `RegExp.test()`).
- Lines starting with `#` are comments; empty lines are ignored. Do not paste JS `/.../` literals.
- No length limit (the editor is a full `TextArea`, not the chat field).

Popup rules support field prefixes:

| Prefix | Matches |
|---|---|
| `title:` | menu title (first content line is used when the menu has no title) |
| `content:` | body text (labels, fields, checkboxes) |
| `button:` | button texts |
| `type:` | packet type: `menu`, `info` or `announce` |
| *(none)* | title + content + buttons together |

Chat rules have no prefixes. The popup **whitelist** is checked before the rules, so a matching whitelist
entry always lets a popup through.

Examples:

```text
# chat: hide join / leave notices
# \[CYAN\]\[\+\]来自\[gold\].*?\[\]的 .*?\[goldenrod\]突然出现了

# popup: hide welcome screens
# 欢迎.*来到
# Welcome to this Server
```

---

## Build from source

Requires JDK 17, the Mindustry 160.7 release jar, and R8 (or a standalone `d8`).
The source itself is Java 8-only (no lambdas / method references) because D8 runs with `--no-desugaring`.

```bash
MINDUSTRY_JAR=/path/to/Mindustry-160.7.jar R8_JAR=/path/to/r8.jar ./build.sh
```

Outputs:

- `build/filter-rejoin.jar` — desktop + Android universal archive (mod.hjson + `.class` + `classes.dex` + bundles)
- `build/filter-rejoin.zip` — identical contents, for manual import
- `build/dex/classes.dex` — for merging into an extracted mod directory

Tests (all under `test/netclean/`):

```bash
javac --release 8 -encoding UTF-8 -Xlint:all -cp /path/to/Mindustry-160.7.jar -d /tmp/nc/classes src/netclean/*.java
for t in RulesTest PopupFilterTest PopupUpdateTest NetworkTest SettingsTest SmartExitTest BundleTextTest RuleTextTest MenuParseTest; do
  javac --release 8 -encoding UTF-8 -cp /tmp/nc/classes:/path/to/Mindustry-160.7.jar -d /tmp/nc/test test/netclean/$t.java
  java -Dfile.encoding=UTF-8 -cp /tmp/nc/test:/tmp/nc/classes:/path/to/Mindustry-160.7.jar netclean.$t
done
```

For maintainers and AI agents, read [`AGENTS.md`](AGENTS.md) and [`HANDOVER.md`](HANDOVER.md) — they document
the architecture, hard constraints, known pitfalls and release checklist.

### Publishing a release

Mindustry's mod browser indexes GitHub repositories that carry the **`mindustry-mod`** topic and a valid
`mod.hjson` at the repository root, with `minGameVersion >= 136` and appropriate metadata.
Java mods must attach a **`.jar`** to a GitHub Release; name the release for the game build,
e.g. `Chat Filter & Rejoin v1.5.1 [v160]`. Keep `version` in `mod.hjson` valid semver and bump it for every release.

---
