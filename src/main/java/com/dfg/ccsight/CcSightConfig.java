package com.dfg.ccsight;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup(CcSightConfig.GROUP)
public interface CcSightConfig extends Config
{
	String GROUP = "dfg-cc-sight";

	/**
	 * Shown on every setting that talks to a server we do not control (Discord, or the
	 * clan's own roster file). RuneLite requires these features to be opt-in and labelled.
	 */
	String THIRD_PARTY_WARNING =
		"This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers";

	@ConfigSection(
		name = "Clan channels",
		description = "Which clan and guest clan channels the panel follows",
		position = 0
	)
	String channelsSection = "channels";

	@ConfigSection(
		name = "Visibility",
		description = "How clan and guest clan members are highlighted in game",
		position = 1
	)
	String visibilitySection = "visibility";

	@ConfigSection(
		name = "Roster and events",
		description = "Roster sync and clan event helpers",
		position = 2
	)
	String rosterSection = "roster";

	@ConfigItem(
		keyName = "clanChatFilter",
		name = "Clan chat",
		description = "The clan chat (CC) name to follow. Leave blank to follow whichever clan chat you are in.",
		section = channelsSection,
		position = 0
	)
	default String clanChatFilter()
	{
		return "";
	}

	@ConfigItem(
		keyName = "guestChatFilters",
		name = "Guest CCs",
		description = "Guest clan channels to follow, comma separated (e.g. CcSight Aux, CcSight Iron). Leave blank to follow whichever guest channel you are in.",
		section = channelsSection,
		position = 1
	)
	default String guestChatFilters()
	{
		return "";
	}

	@ConfigItem(
		keyName = "showTiles",
		name = "Tile markers",
		description = "Draw a tile under every clan/guest CC member you can see",
		section = visibilitySection,
		position = 0
	)
	default boolean showTiles()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNames",
		name = "Name tags",
		description = "Draw a name + rank tag above every clan/guest CC member you can see",
		section = visibilitySection,
		position = 1
	)
	default boolean showNames()
	{
		return true;
	}

	@ConfigItem(
		keyName = "clanColor",
		name = "Clan colour",
		description = "Colour for members of the clan chat",
		section = visibilitySection,
		position = 2
	)
	default Color clanColor()
	{
		return new Color(0x3D7BFF);
	}

	@ConfigItem(
		keyName = "guestColor",
		name = "Guest CC colour",
		description = "Colour for members of guest clan channels",
		section = visibilitySection,
		position = 3
	)
	default Color guestColor()
	{
		return new Color(0x22C55E);
	}

	@ConfigItem(
		keyName = "onlyTagListed",
		name = "Only tag roster",
		description = "Only highlight players who are on your roster (keeps a 500-member clan readable)",
		section = visibilitySection,
		position = 4
	)
	default boolean onlyTagListed()
	{
		return false;
	}

	@ConfigItem(
		keyName = "rosterSyncUrl",
		name = "Roster sync URL",
		description = "A JSON file on the internet holding the clan roster (see the README). Blank = roster kept locally only.",
		warning = THIRD_PARTY_WARNING,
		section = rosterSection,
		position = 0
	)
	default String rosterSyncUrl()
	{
		return "";
	}

	@ConfigItem(
		keyName = "rosterSyncToken",
		name = "Sync token",
		description = "Optional token sent as 'Authorization: Bearer <token>' when fetching the roster",
		section = rosterSection,
		position = 1
	)
	default String rosterSyncToken()
	{
		return "";
	}

	@ConfigItem(
		keyName = "discordToken",
		name = "Discord bot token",
		description = "Bot token with the Server Members intent, to build the roster from your Discord server. Blank = use the sync URL instead.",
		warning = THIRD_PARTY_WARNING,
		section = rosterSection,
		position = 2,
		secret = true
	)
	default String discordToken()
	{
		return "";
	}

	@ConfigItem(
		keyName = "discordGuildId",
		name = "Discord server id",
		description = "The server (guild) id to read members from - right-click the server, Copy Server ID",
		section = rosterSection,
		position = 3
	)
	default String discordGuildId()
	{
		return "";
	}

	@ConfigItem(
		keyName = "discordRoles",
		name = "Discord roles to import",
		description = "Comma separated role names; only members holding one are added, and the first matching role becomes their rank. Blank = everyone in the server.",
		section = rosterSection,
		position = 4
	)
	default String discordRoles()
	{
		return "";
	}

	@ConfigItem(
		keyName = "discordSkipBots",
		name = "Skip Discord bots",
		description = "Leave bot accounts out of the roster",
		section = rosterSection,
		position = 5
	)
	default boolean discordSkipBots()
	{
		return true;
	}

	@ConfigItem(
		keyName = "inactiveDays",
		name = "Inactive after (days)",
		description = "Roster members not seen online in the clan/guest channels for this many days are flagged inactive",
		section = rosterSection,
		position = 6
	)
	@Range(min = 1, max = 365)
	default int inactiveDays()
	{
		return 30;
	}

	@ConfigItem(
		keyName = "prefillEventText",
		name = "Event text to chat",
		description = "Turns a two-click event into a one-click 'copy to chat box' (text is placed in your chat, never sent)",
		section = rosterSection,
		position = 7
	)
	default boolean prefillEventText()
	{
		return true;
	}

	@ConfigItem(
		keyName = "roster",
		name = "",
		description = "",
		section = rosterSection,
		hidden = true
	)
	default String rosterData()
	{
		return "";
	}

	@ConfigItem(
		keyName = "events",
		name = "",
		description = "",
		section = rosterSection,
		hidden = true
	)
	default String eventsData()
	{
		return "";
	}

	@ConfigItem(
		keyName = "attendance",
		name = "",
		description = "",
		section = rosterSection,
		hidden = true
	)
	default String attendanceData()
	{
		return "";
	}

	@ConfigItem(
		keyName = "notes",
		name = "",
		description = "",
		section = rosterSection,
		hidden = true
	)
	default String notesData()
	{
		return "";
	}

	@ConfigItem(
		keyName = "lastSync",
		name = "",
		description = "",
		section = rosterSection,
		hidden = true
	)
	default String lastSync()
	{
		return "";
	}
}
