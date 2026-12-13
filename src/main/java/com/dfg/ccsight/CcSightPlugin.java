package com.dfg.ccsight;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;
import okhttp3.OkHttpClient;

/**
 * CC Sight: multi-channel clan roster, presence and event planner.
 *
 * <p>Who is online is read straight from the clan and guest clan channels the client
 * is already in, so it needs no server and no bot: every member running RuneLite sees
 * everyone else in every CC they follow, cross-referenced with a roster that can be
 * synced from a clan-maintained JSON file.</p>
 */
@Slf4j
@PluginDescriptor(
	name = "CC Sight",
	description = "Multi-CC clan roster, live presence across clan and guest channels, and a clan event planner",
	tags = {"clan", "clan chat", "cc", "roster", "guest", "events", "panel", "overlay", "multi"}
)
public class CcSightPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ConfigManager configManager;

	@Inject
	private EventBus eventBus;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private CcSightConfig config;

	@Inject
	private OkHttpClient okHttpClient;

	@Inject
	private Gson gson;

	@Inject
	private ScheduledExecutorService executor;

	private ClanDataService dataService;
	private CcSightOverlay overlay;
	private RosterFetcher fetcher;
	/** The client's Gson, derived once with the formatting this plugin wants. */
	private Gson pluginGson;

	private CcSightPanel panel;
	private NavigationButton navButton;
	private ScheduledFuture<?> refreshFuture;

	@Provides
	CcSightConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(CcSightConfig.class);
	}

	@Override
	protected void startUp()
	{
		pluginGson = gson.newBuilder()
			.setPrettyPrinting()
			.disableHtmlEscaping()
			.create();
		dataService = new ClanDataService(client, configManager, config, clientThread, pluginGson);
		fetcher = new RosterFetcher(okHttpClient, pluginGson, config);
		overlay = new CcSightOverlay(client, config, this);
		panel = new CcSightPanel(dataService, config, fetcher);
		final BufferedImage icon = ImageUtil.loadImageResource(getClass(), "icon.png");

		navButton = NavigationButton.builder()
			.tooltip("CC Sight - DFG")
			.icon(icon)
			.priority(7)
			.panel(panel)
			.build();

		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
		eventBus.register(dataService);
		dataService.start();

		// repaint the panel once a second so "in 2h 15m" and presence stay honest
		refreshFuture = executor.scheduleWithFixedDelay(() ->
		{
			if (panel != null)
			{
				panel.onDataChanged();
			}
		}, 1, 1, TimeUnit.SECONDS);
	}

	@Override
	protected void shutDown()
	{
		if (refreshFuture != null)
		{
			refreshFuture.cancel(false);
			refreshFuture = null;
		}
		overlayManager.remove(overlay);
		eventBus.unregister(dataService);
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		panel = null;
		overlay = null;
		fetcher = null;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!CcSightConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		if (event.getKey().equals("roster") || event.getKey().equals("events") || event.getKey().equals("attendance"))
		{
			// written by us on save; reloading here would fight the in-memory copy
			return;
		}
		if (event.getKey().startsWith("discord") || event.getKey().equals("rosterSyncUrl")
			|| event.getKey().equals("rosterSyncToken"))
		{
			// the fetcher snapshots these, so rebuild it
			fetcher = new RosterFetcher(okHttpClient, pluginGson, config);
		}
		clientThread.invokeLater(() -> dataService.syncPresence());
		if (panel != null)
		{
			panel.onDataChanged();
		}
	}

	/** True when the name is on the roster. */
	public boolean isRosterTracked(String name)
	{
		return dataService != null && dataService.data().get(name) != null;
	}

	/** "Name (Rank)" for the overlay tag; clan members get a "C" prefix, guests a "G". */
	public String tagFor(String name, boolean clan)
	{
		RosterMember member = dataService == null ? null : dataService.data().get(name);
		StringBuilder sb = new StringBuilder();
		sb.append(clan ? "[C] " : "[G] ");
		sb.append(name);
		if (member != null && !member.getRank().isEmpty())
		{
			sb.append(" (").append(member.getRank()).append(')');
		}
		return sb.toString();
	}

	/** Used by the overlay and by anything that needs the live member list. */
	public List<String> onlineNames()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return new ArrayList<>();
		}
		List<String> names = new ArrayList<>();
		ClanChannel clan = client.getClanChannel();
		if (clan != null)
		{
			for (ClanChannelMember m : clan.getMembers())
			{
				names.add(Text.removeTags(m.getName()));
			}
		}
		ClanChannel guest = client.getGuestClanChannel();
		if (guest != null)
		{
			for (ClanChannelMember m : guest.getMembers())
			{
				names.add(Text.removeTags(m.getName()));
			}
		}
		return names;
	}
}
