# CC Sight (DFG)

A RuneLite plugin for a large clan that runs several clan chats (a main CC plus guest
CCs). Everyone running the plugin can see **who is online, in which channel and on which
world**, the clan's **roster** is managed in a sidebar panel, and there is a small
**clan event planner** with attendance tracking.

The roster can be built straight from a **Discord server** (bot token) or from any JSON
file on the internet. No bot, and no server of your own, is needed for the presence
tracking: that comes from the clan and guest channels the client is already joined to.

![icon](icon.png)

## What it does

### Online tab
- Every online member, grouped by **world**, across the clan CC **and** the guest CC.
- Rank and world per member; the header shows how many are online in total.
- Click a member: set role/note, pin, copy name, copy the client's `::hopto <world>` for them,
  remove from roster.
- Updates live as people join, leave and hop.

### Roster tab
- Add members by name; the plugin also auto-adds anyone it sees in a followed CC, and
  stamps their **last seen** time whenever they are online.
- Activity dot: green (seen recently) → amber → red past the "inactive after N days"
  setting, grey if never seen.
- Filters: All / Online / Inactive / No role, plus the search box.
- Roles, notes and pins per member, stored in the plugin's config.
- **Sync** (a small menu) builds the roster from Discord, from a JSON URL, or both. Local
  roles/notes/pins are never overwritten by a sync.
- `...` menu: copy the whole roster as JSON, prune members inactive beyond the threshold
  (you see the list before anything is removed), and an example of the sync file format.

### Events tab
- Title, date, start, end, location, host, sign-up text and tag.
- Dates typed naturally: `sun`, `next fri`, `14/12`, `2026-12-14`, `dec 14`, `today`,
  `tomorrow`. Times: `19:00`, `7pm`, `630pm`.
- The header shows the next event and a countdown; the card turns red while it is live.
- **Attendance**: tick who turned up; each member's tooltip shows how many events they have
  attended.
- **Copy text** copies the event line (`Raids night - Sat 14 Dec, 19:00 - CoX - maxed`) to
  your clipboard so you can paste it into clan chat yourself.

### In game
- Tile marker and/or a `[C] Name (Rank)` / `[G] Name` tag over every clan or guest CC member
  you can actually see, in two configurable colours.
- "Only tag roster" keeps a 500-member clan readable.

## Linking a Discord server

**Sync** on the Roster tab → *Sync from Discord*, *Sync from URL*, or both. The
*How to link Discord...* item repeats these steps in game.

### Mode A — bot token (reads the whole server)
1. <https://discord.com/developers/applications> → **New Application** → **Bot**.
2. On the Bot page enable **Server Members Intent** (Discord requires it to read members).
3. Invite it with the `bot` scope; it needs no permissions.
4. In the plugin settings fill in:
   - **Discord bot token**
   - **Discord server id** — right-click the server → *Copy Server ID* (Developer Mode on)
   - **Discord roles to import** — e.g. `Clan Member, Trial, Guest CC`. Only members with one
     of those roles are added, and the first matching role becomes their rank. Blank = everyone.
   - **Skip Discord bots** — on by default.
5. Press **Sync → Sync from Discord**.

The plugin pages `GET /guilds/{id}/members` (1000 per page, up to 40 pages), resolves role
ids to names, and uses the member's **server nickname** as the OSRS name (their Discord
username if they have no nickname). Their other roles are kept as the roster note and
`joined_at` becomes the joined date. Existing rows keep their local role, note and pin;
only the rank is refreshed. Failures are reported plainly: 401 token rejected, 403 bot not
in the server or Members intent off, 404 wrong server id, 429 try again in a minute.

### Mode B — any JSON URL (no bot token shared)
Leave the token blank and set **Roster sync URL** to an `https` endpoint returning the
roster JSON below — for example a GitHub raw file your own bot rewrites nightly.

```json
{
  "clan": "DFG",
  "members": [
    { "name": "Zezima",  "rank": "Deputy Owner", "role": "Tank",   "joined": "2024-03-01", "lastSeen": 1733875200000 },
    { "name": "Bob",     "rank": "Administrator","role": "Healer", "joined": "2024-05-12" },
    { "name": "New Guy" }
  ]
}
```

An array `[ {...}, {...} ]` and a `{"name": {...}}` map work too, so a Sheets/Excel export
or a Discord bot dump usually needs no editing. `lastSeen` is epoch **milliseconds**; omit
it and the plugin learns it the first time it sees the player. For a private file, put a
token in **Sync token** and the plugin sends `Authorization: Bearer <token>`.

> Both modes only **read**. The plugin never posts, DMs or changes anything on the server,
> and it never uploads your roster anywhere.

## Install / build

You need Java 11+ and Gradle (the repo includes a wrapper).

```
./gradlew build        # jar in build/libs/
./gradlew run          # launches a developer client with the plugin loaded
```

For `./gradlew run` you log in with the
[Jagex Account plugin](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

To sideload without the Plugin Hub: turn on **Developer mode** in RuneLite's settings and
drop the jar into `%USERPROFILE%\.runelite\sideloaded-plugins`, then restart.

To publish: fork [runelite/plugin-hub](https://github.com/runelite/plugin-hub), add
`plugins/dfg-cc-sight` containing

```
repository=https://github.com/ZealotOG/DFG.git
commit=<full 40-char commit hash>
```

and open a pull request.

## Honest limits

- **Guest channels:** the RuneLite API only exposes *the one* guest clan channel you are
  currently joined to. So "multiple CCs" means your clan CC + your current guest CC, live.
  The `Guest CCs` setting narrows which channels are followed; it cannot invent channels
  the client is not in.
- **Presence is per channel, not per player:** someone in the clan CC shows as online even
  if they are across the map; the tile/name tags only appear for people you can see.
- **World hop** is left to the client: the panel copies the built-in `::hopto <world>` command
  for you to paste, so the plugin never sends a hop itself.
- The roster is stored in your RuneLite config. A bot token in a client-side plugin is
  readable by anything that can read that config — use a bot that lives only in your clan
  server, or use webhook mode instead.
- Copying event text puts it on the clipboard; the plugin never types into the chat box for
  you (RuneLite's rules forbid that).

## Source layout

```
src/main/java/com/dfg/ccsight/
  CcSightPlugin.java      plugin entry: sidebar button, overlay, scheduled panel refresh
  CcSightConfig.java      all settings (config group "dfg-cc-sight")
  ClanDataService.java    clan/guest channel tracking, persistence, world lookups
  ClanData.java           roster + events + attendance model and JSON (de)serialising
  RosterMember.java       one roster row (rank, role, note, last seen, world)
  ClanEvent.java          one event
  RosterFetcher.java      roster file + Discord bot API over OkHttp
  TimeUtil.java           natural-language date/time parsing and formatting
  CcSightPanel.java       the sidebar UI (Online / Roster / Events)
  CcSightOverlay.java     tile markers and name tags in game
src/test/java/com/dfg/ccsight/
  ClanDataTest, TimeUtilTest
```

## License

BSD 2-Clause. See [LICENSE](LICENSE).
