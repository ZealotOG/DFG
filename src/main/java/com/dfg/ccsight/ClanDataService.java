package com.dfg.ccsight;

import java.util.Map;
import com.google.gson.Gson;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.World;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanID;
import net.runelite.api.clan.ClanRank;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.clan.ClanTitle;
import net.runelite.api.events.ClanChannelChanged;
import net.runelite.api.events.ClanMemberJoined;
import net.runelite.api.events.ClanMemberLeft;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Keeps the roster and the "who is where" snapshot up to date. The panel reads
 * {@link #data()}; changes are announced to listeners so the panel can repaint.
 */
@Slf4j
public class ClanDataService
{
	public interface Listener
	{
		void onDataChanged();
	}

	private final Client client;
	private final ConfigManager configManager;
	private final CcSightConfig config;
	private final ClientThread clientThread;

	private final ClanData data;
	private volatile boolean dirty;
	private Listener listener;

	public ClanDataService(Client client, ConfigManager configManager, CcSightConfig config,
		ClientThread clientThread, Gson gson)
	{
		this.client = client;
		this.configManager = configManager;
		this.config = config;
		this.clientThread = clientThread;
		this.data = new ClanData(gson);
	}

	public ClanData data()
	{
		return data;
	}

	public void start()
	{
		clientThread.invokeLater(this::reload);
	}

	public void setListener(Listener listener)
	{
		this.listener = listener;
	}

	private void fire()
	{
		Listener l = listener;
		if (l != null)
		{
			l.onDataChanged();
		}
	}

	// ------------------------------------------------------------ persistence

	public void reload()
	{
		data.loadRoster(config.rosterData());
		data.loadEvents(config.eventsData());
		data.loadAttendance(config.attendanceData());
		syncPresence();
		fire();
	}

	public void save()
	{
		configManager.setConfiguration(CcSightConfig.GROUP, "roster", data.rosterJson());
		configManager.setConfiguration(CcSightConfig.GROUP, "events", data.eventsJson());
		configManager.setConfiguration(CcSightConfig.GROUP, "attendance", data.attendanceJson());
	}

	/** Marks the roster/events as changed; the save happens on the next game tick. */
	public void markDirty()
	{
		dirty = true;
		fire();
	}

	// ------------------------------------------------------------ presence

	private static boolean matches(String filter, String channelName)
	{
		if (filter == null || filter.trim().isEmpty())
		{
			return true;
		}
		String needle = filter.trim().toLowerCase();
		String have = channelName == null ? "" : channelName.toLowerCase();
		// the client gives the channel name without its "Clan Chat" prefix
		return have.contains(needle) || needle.contains(have);
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (dirty)
		{
			dirty = false;
			save();
		}
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			syncPresence();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			syncPresence();
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING
			|| event.getGameState() == GameState.CONNECTION_LOST)
		{
			clientThread.invokeLater(() ->
			{
				data.clearPresence();
				fire();
			});
		}
	}

	@Subscribe
	public void onClanChannelChanged(ClanChannelChanged event)
	{
		syncPresence();
	}

	@Subscribe
	public void onClanMemberJoined(ClanMemberJoined event)
	{
		syncPresence();
	}

	@Subscribe
	public void onClanMemberLeft(ClanMemberLeft event)
	{
		syncPresence();
	}

	/**
	 * Rebuilds "who is online and on which world" from the clan and guest channels, and
	 * stamps last-seen on everyone seen. A few hundred map lookups at worst, so running it
	 * on a tick is fine; the world map is only rebuilt when something actually changed.
	 */
	public void syncPresence()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		boolean changed = false;
		java.util.Set<String> online = new java.util.HashSet<>();

		ClanChannel clan = client.getClanChannel();
		if (clan != null && matches(config.clanChatFilter(), clan.getName()))
		{
			for (ClanChannelMember m : clan.getMembers())
			{
				changed |= track(m, online);
			}
		}

		ClanChannel guest = client.getGuestClanChannel();
		if (guest != null && matches(config.guestChatFilters(), guest.getName()))
		{
			for (ClanChannelMember m : guest.getMembers())
			{
				changed |= track(m, online);
			}
		}

		for (RosterMember m : new java.util.ArrayList<>(data.members()))
		{
			if (m.isOnline() && !online.contains(m.getKey()))
			{
				data.put(m.withPresence(false, m.getWorld()));
				changed = true;
			}
		}

		if (changed)
		{
			markDirty();
		}
	}

	private boolean track(ClanChannelMember member, java.util.Set<String> online)
	{
		String name = Text.removeTags(member.getName());
		String key = RosterMember.key(name);
		String world = String.valueOf(member.getWorld());

		RosterMember before = data.get(key);
		boolean changed = before == null || !before.isOnline() || !world.equals(before.getWorld());

		data.markSeen(name, titleFor(member.getRank()), world);
		online.add(key);
		return changed;
	}

	private String titleFor(ClanRank rank)
	{
		if (rank == null)
		{
			return "";
		}
		try
		{
			ClanSettings settings = client.getClanSettings(ClanID.CLAN);
			if (settings != null)
			{
				ClanTitle title = settings.titleForRank(rank);
				if (title != null && title.getName() != null && !title.getName().isEmpty())
				{
					return title.getName();
				}
			}
		}
		catch (RuntimeException ex)
		{
			log.debug("clan settings not available yet", ex);
		}
		if (rank.getRank() == ClanRank.OWNER.getRank())
		{
			return "Owner";
		}
		if (rank.getRank() == ClanRank.DEPUTY_OWNER.getRank())
		{
			return "Deputy Owner";
		}
		if (rank.getRank() == ClanRank.ADMINISTRATOR.getRank())
		{
			return "Administrator";
		}
		if (rank.getRank() == ClanRank.GUEST.getRank())
		{
			return "Guest";
		}
		return "Rank " + rank.getRank();
	}

	// ------------------------------------------------------------ world helpers

	public String currentWorldString()
	{
		int world = client.getWorld();
		if (world <= 0)
		{
			return "";
		}
		String activity = worldActivity(world);
		return world + (activity.isEmpty() ? "" : " " + activity);
	}

	public String worldActivity(int worldId)
	{
		World[] worlds = client.getWorldList();
		if (worlds == null)
		{
			return "";
		}
		for (World w : worlds)
		{
			if (w.getId() == worldId)
			{
				String act = w.getActivity();
				return act == null ? "" : act;
			}
		}
		return "";
	}

	/** Where the member is right now, if they are close enough to see. */
	public String nearbyLocation(String name)
	{
		String key = RosterMember.key(name);
		for (Player p : client.getPlayers())
		{
			if (p.getName() != null && RosterMember.key(Text.removeTags(p.getName())).equals(key))
			{
				if (p.getWorldLocation() == null)
				{
					return "visible";
				}
				return "visible (" + p.getWorldLocation().getX() + ", " + p.getWorldLocation().getY() + ")";
			}
		}
		return "";
	}

	public boolean isOnlineInChannel(String name)
	{
		ClanChannel clan = client.getClanChannel();
		if (clan != null && clan.findMember(name) != null)
		{
			return true;
		}
		ClanChannel guest = client.getGuestClanChannel();
		return guest != null && guest.findMember(name) != null;
	}

	/** "Clan: X" / "Guest: Y" for the panel header. */
	public java.util.List<String> followedChannels()
	{
		java.util.List<String> out = new java.util.ArrayList<>();
		ClanChannel clan = client.getClanChannel();
		if (clan != null && matches(config.clanChatFilter(), clan.getName()))
		{
			out.add("Clan: " + clan.getName());
		}
		ClanChannel guest = client.getGuestClanChannel();
		if (guest != null && matches(config.guestChatFilters(), guest.getName()))
		{
			out.add("Guest: " + guest.getName());
		}
		return out;
	}

	// ------------------------------------------------------------ client actions

	public void addChatMessage(String text)
	{
		clientThread.invokeLater(() ->
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, null));
	}

	/**
	 * Hops to a world. The world object has to come from the client's world list; an id
	 * that is not in it (wrong game mode, member/league world) is simply ignored.
	 */
	public void hopTo(int worldId)
	{
		clientThread.invokeLater(() ->
		{
			World[] worlds = client.getWorldList();
			if (worlds == null)
			{
				return;
			}
			for (World w : worlds)
			{
				if (w.getId() == worldId)
				{
					try
					{
						client.hopToWorld(w);
					}
					catch (RuntimeException ex)
					{
						log.debug("hop failed", ex);
					}
					return;
				}
			}
		});
	}

	/** Discord role names seen on the roster, for the "roles to import" hint. */
	public java.util.Map<String, Integer> roleCounts()
	{
		java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
		for (RosterMember m : data.members())
		{
			String rank = m.getRank();
			if (rank != null && !rank.isEmpty())
			{
				counts.merge(rank, 1, Integer::sum);
			}
		}
		return counts;
	}

	static Map<String, String> emptyMap()
	{
		return java.util.Collections.emptyMap();
	}
}
