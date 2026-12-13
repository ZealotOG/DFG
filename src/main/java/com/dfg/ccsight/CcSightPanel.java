package com.dfg.ccsight;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;

/**
 * The sidebar panel: who is online across the clan and guest CCs, the roster, and
 * the clan event planner. All state lives in {@link ClanDataService}; this class
 * only renders it and forwards user actions.
 */
public class CcSightPanel extends PluginPanel implements ClanDataService.Listener
{
	private static final Color ONLINE = new Color(0x22C55E);
	private static final Color OFFLINE = new Color(0x6B7280);
	private static final Color ACCENT = new Color(0x3D7BFF);
	private static final Color LIVE = new Color(0xEF4444);

	private final ClanDataService service;
	private final CcSightConfig config;
	private final RosterFetcher fetcher;

	private final JLabel headerLabel = new JLabel("CC Sight");
	private final JLabel subHeaderLabel = new JLabel("not logged in");
	private final JTabbedPane tabs = new JTabbedPane();
	private final IconTextField search = new IconTextField();

	// online tab
	private final JPanel onlineList = new ScrollPane();
	private final JLabel onlineCount = new JLabel();

	// roster tab
	private final JPanel rosterList = new ScrollPane();
	private final JLabel rosterCount = new JLabel();
	private final JComboBox<String> rosterFilter = new JComboBox<>(new String[]{"All", "Online", "Inactive", "No role"});
	private final JTextField addName = new JTextField();

	// events tab
	private final JPanel eventList = new ScrollPane();
	private final JLabel nextEventLabel = new JLabel("No events yet");
	private final JTextField evTitle = new JTextField();
	private final JTextField evDate = new JTextField();
	private final JTextField evTime = new JTextField();
	private final JTextField evEnd = new JTextField();
	private final JTextField evLocation = new JTextField();
	private final JTextField evHost = new JTextField();
	private final JTextField evRoles = new JTextField();
	private final JTextField evTag = new JTextField();

	private boolean refreshing;

	public CcSightPanel(ClanDataService service, CcSightConfig config, RosterFetcher fetcher)
	{
		this.service = service;
		this.config = config;
		this.fetcher = fetcher;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel top = new JPanel(new BorderLayout(0, 2));
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.setBorder(new EmptyBorder(6, 8, 6, 8));
		headerLabel.setFont(FontManager.getRunescapeBoldFont());
		headerLabel.setForeground(Color.WHITE);
		subHeaderLabel.setFont(FontManager.getRunescapeSmallFont());
		subHeaderLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		top.add(headerLabel, BorderLayout.NORTH);
		top.add(subHeaderLabel, BorderLayout.CENTER);
		add(top, BorderLayout.NORTH);

		search.setIcon(IconTextField.Icon.SEARCH);
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARKER_GRAY_HOVER_COLOR);
		search.addClearListener(this::refresh);

		tabs.setBackground(ColorScheme.DARK_GRAY_COLOR);
		tabs.addTab("Online", buildOnlineTab());
		tabs.addTab("Roster", buildRosterTab());
		tabs.addTab("Events", buildEventsTab());
		tabs.addChangeListener(e -> refresh());
		add(tabs, BorderLayout.CENTER);

		service.setListener(this);
		SwingUtilities.invokeLater(this::refresh);
	}

	// ------------------------------------------------------------ tabs

	private JComponent buildOnlineTab()
	{
		JPanel root = new JPanel(new BorderLayout(0, 4));
		root.setBackground(ColorScheme.DARK_GRAY_COLOR);
		root.setBorder(new EmptyBorder(4, 0, 4, 0));

		JPanel bar = new JPanel(new BorderLayout());
		bar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		bar.setBorder(new EmptyBorder(0, 8, 0, 8));
		onlineCount.setFont(FontManager.getRunescapeSmallFont());
		onlineCount.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		bar.add(onlineCount, BorderLayout.WEST);
		root.add(bar, BorderLayout.NORTH);

		JPanel body = new JPanel();
		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setBackground(ColorScheme.DARK_GRAY_COLOR);
		body.add(search);
		body.add(Box.createVerticalStrut(4));
		body.add(onlineList);
		root.add(body, BorderLayout.CENTER);
		return root;
	}

	private JComponent buildRosterTab()
	{
		JPanel root = new JPanel(new BorderLayout(0, 4));
		root.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.setBorder(new EmptyBorder(4, 8, 4, 8));

		JPanel countRow = new JPanel(new BorderLayout());
		countRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		rosterCount.setFont(FontManager.getRunescapeSmallFont());
		rosterCount.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		countRow.add(rosterCount, BorderLayout.WEST);
		top.add(countRow);

		JPanel addRow = new JPanel(new BorderLayout(4, 0));
		addRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		addName.setToolTipText("Player name to add to the roster");
		addName.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		JButton addBtn = new JButton("Add");
		addBtn.setFont(FontManager.getRunescapeSmallFont());
		addBtn.addActionListener(e -> addRosterMember());
		addName.addActionListener(e -> addRosterMember());
		addRow.add(addName, BorderLayout.CENTER);
		addRow.add(addBtn, BorderLayout.EAST);
		top.add(Box.createVerticalStrut(4));
		top.add(addRow);

		JPanel filterRow = new JPanel(new BorderLayout(4, 0));
		filterRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		rosterFilter.setFont(FontManager.getRunescapeSmallFont());
		rosterFilter.addActionListener(e -> refresh());
		JButton sync = new JButton("Sync");
		sync.setFont(FontManager.getRunescapeSmallFont());
		sync.setToolTipText("Build the roster from Discord, from the sync URL, or both");
		sync.addActionListener(e -> showSyncMenu(sync));
		JButton more = new JButton("...");
		more.setFont(FontManager.getRunescapeSmallFont());
		more.addActionListener(e -> showRosterMenu(more));
		filterRow.add(rosterFilter, BorderLayout.CENTER);
		filterRow.add(sync, BorderLayout.EAST);
		filterRow.add(more, BorderLayout.SOUTH);
		top.add(Box.createVerticalStrut(4));
		top.add(filterRow);

		root.add(top, BorderLayout.NORTH);
		root.add(rosterList, BorderLayout.CENTER);
		return root;
	}

	private JComponent buildEventsTab()
	{
		JPanel root = new JPanel(new BorderLayout(0, 4));
		root.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.setBorder(new EmptyBorder(4, 8, 4, 8));

		nextEventLabel.setFont(FontManager.getRunescapeSmallFont());
		nextEventLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		top.add(nextEventLabel);
		top.add(Box.createVerticalStrut(4));

		top.add(field("Title", evTitle, "Raids night"));
		top.add(field("Date", evDate, "sun / 14/12 / 2026-12-14"));
		top.add(field("Start", evTime, "19:00 or 7pm"));
		top.add(field("End", evEnd, "21:00 (optional)"));
		top.add(field("Where", evLocation, "CoX / clan hall"));
		top.add(field("Host", evHost, "name"));
		top.add(field("Sign-up", evRoles, "roles or note"));
		top.add(field("Tag", evTag, "raids / skilling"));

		JButton add = new JButton("Add event");
		add.setFont(FontManager.getRunescapeSmallFont());
		add.addActionListener(e -> addEvent());
		top.add(Box.createVerticalStrut(4));
		top.add(add);

		root.add(top, BorderLayout.NORTH);
		root.add(eventList, BorderLayout.CENTER);
		return root;
	}

	private JComponent field(String label, JTextField input, String tooltip)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(new EmptyBorder(1, 0, 1, 0));
		JLabel l = new JLabel(label);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		l.setPreferredSize(new Dimension(52, 18));
		input.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		input.setToolTipText(tooltip);
		row.add(l, BorderLayout.WEST);
		row.add(input, BorderLayout.CENTER);
		return row;
	}

	// ------------------------------------------------------------ refresh

	@Override
	public void onDataChanged()
	{
		SwingUtilities.invokeLater(this::refresh);
	}

	public void refresh()
	{
		if (refreshing)
		{
			return;
		}
		refreshing = true;
		try
		{
			updateHeader();
			switch (tabs.getSelectedIndex())
			{
				case 0:
					refreshOnline();
					break;
				case 1:
					refreshRoster();
					break;
				default:
					refreshEvents();
					break;
			}
		}
		finally
		{
			refreshing = false;
		}
	}

	private void updateHeader()
	{
		ClanData data = service.data();
		int online = 0;
		for (RosterMember m : data.members())
		{
			if (m.isOnline())
			{
				online++;
			}
		}
		List<String> channels = service.followedChannels();
		headerLabel.setText("CC Sight");
		subHeaderLabel.setText((channels.isEmpty() ? "not in a clan chat" : String.join(" + ", channels))
			+ " - " + online + " online");
	}

	private String query()
	{
		return search.getText() == null ? "" : search.getText().trim().toLowerCase();
	}

	private void refreshOnline()
	{
		onlineList.removeAll();
		ClanData data = service.data();
		List<RosterMember> online = new ArrayList<>();
		for (RosterMember m : data.members())
		{
			if (m.isOnline() && (query().isEmpty() || m.getName().toLowerCase().contains(query())))
			{
				online.add(m);
			}
		}
		online.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
		onlineCount.setText(online.size() + " online across followed channels");

		if (online.isEmpty())
		{
			onlineList.add(hint(service.followedChannels().isEmpty()
				? "Join your clan chat (or a guest CC) to see who is online."
				: "Nobody online in the followed channels right now."));
		}

		java.util.Map<String, List<RosterMember>> byWorld = new java.util.LinkedHashMap<>();
		for (RosterMember m : online)
		{
			String w = m.getWorld() == null || m.getWorld().isEmpty() ? "?" : m.getWorld();
			byWorld.computeIfAbsent(w, k -> new ArrayList<>()).add(m);
		}
		List<String> worlds = new ArrayList<>(byWorld.keySet());
		worlds.sort((a, b) -> Integer.compare(parseInt(b), parseInt(a)));
		for (String w : worlds)
		{
			List<RosterMember> group = byWorld.get(w);
			JLabel wl = new JLabel("World " + w + "  (" + group.size() + ")");
			wl.setFont(FontManager.getRunescapeSmallFont());
			wl.setForeground(ACCENT);
			wl.setBorder(new EmptyBorder(6, 2, 2, 2));
			onlineList.add(wl);
			for (RosterMember m : group)
			{
				onlineList.add(onlineRow(m));
			}
		}
		onlineList.add(Box.createVerticalStrut(8));
		onlineList.revalidate();
		onlineList.repaint();
	}

	private JComponent onlineRow(RosterMember m)
	{
		JPanel row = row();
		JLabel dot = new JLabel("\u25CF");
		dot.setForeground(ONLINE);
		dot.setPreferredSize(new Dimension(12, 16));
		JLabel name = new JLabel(m.getName());
		name.setFont(FontManager.getRunescapeSmallFont());
		name.setForeground(Color.WHITE);
		JLabel meta = new JLabel((m.getRank().isEmpty() ? "" : m.getRank() + "  ") + "W" + m.getWorld());
		meta.setFont(FontManager.getRunescapeSmallFont());
		meta.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		JPanel left = new JPanel(new BorderLayout(4, 0));
		left.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		left.add(dot, BorderLayout.WEST);
		left.add(name, BorderLayout.CENTER);
		row.add(left, BorderLayout.WEST);
		row.add(meta, BorderLayout.EAST);
		row.setToolTipText("Click for actions");
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				showMemberMenu(row, m, e);
			}
		});
		return row;
	}

	private void refreshRoster()
	{
		rosterList.removeAll();
		ClanData data = service.data();
		int inactiveDays = config.inactiveDays();
		long now = System.currentTimeMillis();
		String filter = (String) rosterFilter.getSelectedItem();

		List<RosterMember> list = new ArrayList<>();
		for (RosterMember m : data.members())
		{
			if (!query().isEmpty() && !m.getName().toLowerCase().contains(query()))
			{
				continue;
			}
			if ("Online".equals(filter) && !m.isOnline())
			{
				continue;
			}
			if ("No role".equals(filter) && !m.getRole().isEmpty())
			{
				continue;
			}
			if ("Inactive".equals(filter))
			{
				long days = m.getLastSeen() <= 0 ? Long.MAX_VALUE : (now - m.getLastSeen()) / 86_400_000L;
				if (days <= inactiveDays)
				{
					continue;
				}
			}
			list.add(m);
		}
		list.sort((a, b) ->
		{
			if (a.isPinned() != b.isPinned())
			{
				return a.isPinned() ? -1 : 1;
			}
			if (a.isOnline() != b.isOnline())
			{
				return a.isOnline() ? -1 : 1;
			}
			return a.getName().compareToIgnoreCase(b.getName());
		});

		int online = 0;
		int stale = 0;
		for (RosterMember m : data.members())
		{
			if (m.isOnline())
			{
				online++;
			}
			else if (m.getLastSeen() > 0 && (now - m.getLastSeen()) / 86_400_000L > inactiveDays)
			{
				stale++;
			}
		}
		rosterCount.setText(data.members().size() + " on roster - " + online + " online - " + stale + " inactive");

		if (list.isEmpty())
		{
			rosterList.add(hint(data.members().isEmpty()
				? "Add names above, or set a sync URL in the plugin config and press Sync."
				: "Nobody matches this filter."));
		}
		for (RosterMember m : list)
		{
			rosterList.add(rosterRow(m, inactiveDays, now));
		}
		rosterList.add(Box.createVerticalStrut(8));
		rosterList.revalidate();
		rosterList.repaint();
	}

	private JComponent rosterRow(RosterMember m, int inactiveDays, long now)
	{
		JPanel row = row();
		JLabel dot = new JLabel(m.isOnline() ? "\u25CF" : "\u25CB");
		dot.setForeground(m.isOnline() ? ONLINE : OFFLINE);
		dot.setPreferredSize(new Dimension(12, 16));

		JPanel left = new JPanel(new BorderLayout(4, 0));
		left.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		left.add(dot, BorderLayout.WEST);
		JLabel name = new JLabel((m.isPinned() ? "\u2605 " : "") + m.getName());
		name.setFont(FontManager.getRunescapeSmallFont());
		name.setForeground(m.isOnline() ? Color.WHITE : ColorScheme.LIGHT_GRAY_COLOR);
		left.add(name, BorderLayout.CENTER);

		JLabel meta = new JLabel(m.isOnline()
			? "W" + m.getWorld()
			: (m.getLastSeen() > 0 ? TimeUtil.relative(m.getLastSeen(), now) : "never seen"));
		meta.setFont(FontManager.getRunescapeSmallFont());
		meta.setForeground(m.activityColor(inactiveDays));

		JPanel right = new JPanel(new BorderLayout(0, 0));
		right.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		right.add(meta, BorderLayout.EAST);
		if (!m.getRole().isEmpty())
		{
			JLabel role = new JLabel(m.getRole());
			role.setFont(FontManager.getRunescapeSmallFont());
			role.setForeground(ACCENT);
			role.setHorizontalAlignment(SwingConstants.RIGHT);
			right.add(role, BorderLayout.SOUTH);
		}

		row.add(left, BorderLayout.WEST);
		row.add(right, BorderLayout.EAST);
		String tip = "<html><b>" + m.getName() + "</b><br/>"
			+ (m.getRank().isEmpty() ? "no rank" : m.getRank())
			+ (m.getRole().isEmpty() ? "" : " - " + m.getRole())
			+ "<br/>joined: " + (m.getJoined().isEmpty() ? "?" : m.getJoined())
			+ "<br/>last seen: " + (m.getLastSeen() > 0 ? TimeUtil.format(m.getLastSeen()) : "never")
			+ "<br/>events attended: " + service.data().attendanceCount(m.getKey())
			+ (m.getNote().isEmpty() ? "" : "<br/>note: " + m.getNote())
			+ "<br/><i>click for actions</i></html>";
		row.setToolTipText(tip);
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				showMemberMenu(row, m, e);
			}
		});
		return row;
	}

	private void refreshEvents()
	{
		eventList.removeAll();
		ClanData data = service.data();
		long now = System.currentTimeMillis();
		List<ClanEvent> events = data.sortedEvents();

		ClanEvent next = null;
		for (ClanEvent e : events)
		{
			if (e.isLive(now))
			{
				next = e;
				break;
			}
			if (e.isUpcoming(now) && next == null)
			{
				next = e;
			}
		}
		nextEventLabel.setText(next == null ? "No events yet - add one below"
			: (next.isLive(now) ? "LIVE: " : "Next: ") + next.getTitle() + " " + TimeUtil.relative(next.getStart(), now));

		if (events.isEmpty())
		{
			eventList.add(hint("No events. Fill in title, date and start time below."));
		}

		for (ClanEvent e : events)
		{
			boolean live = e.isLive(now);
			boolean past = now > e.effectiveEnd() && !live;

			JPanel card = new JPanel(new BorderLayout(0, 2));
			card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			card.setBorder(new EmptyBorder(6, 6, 6, 6));
			card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));

			JPanel head = new JPanel(new BorderLayout(4, 0));
			head.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			JLabel title = new JLabel(e.getTitle());
			title.setFont(FontManager.getRunescapeBoldFont());
			title.setForeground(live ? LIVE : past ? OFFLINE : Color.WHITE);
			JLabel when = new JLabel(TimeUtil.formatShort(e.getStart()));
			when.setFont(FontManager.getRunescapeSmallFont());
			when.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			head.add(title, BorderLayout.WEST);
			head.add(when, BorderLayout.EAST);

			StringBuilder detail = new StringBuilder();
			if (e.getLocation() != null && !e.getLocation().isEmpty())
			{
				detail.append(e.getLocation());
			}
			if (e.getHost() != null && !e.getHost().isEmpty())
			{
				detail.append(detail.length() > 0 ? " - hosted by " : "hosted by ").append(e.getHost());
			}
			if (e.getRoles() != null && !e.getRoles().isEmpty())
			{
				detail.append(detail.length() > 0 ? " - " : "").append(e.getRoles());
			}
			JLabel sub = new JLabel("<html><body style='width:170px'>" + detail + "</body></html>");
			sub.setFont(FontManager.getRunescapeSmallFont());
			sub.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

			JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 0));
			actions.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			JButton chat = small("Copy text");
			chat.setToolTipText("Copies the event text so you can paste it into clan chat yourself");
			chat.addActionListener(ev -> copyToClipboard(eventChatText(e)));
			JButton att = small("Attendance");
			att.addActionListener(ev -> showAttendance(e));
			JButton del = small("x");
			del.setToolTipText("Delete this event");
			del.addActionListener(ev ->
			{
				if (JOptionPane.showConfirmDialog(this, "Delete \"" + e.getTitle() + "\"?",
					"Delete event", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
				{
					data.removeEvent(e.getId());
					service.markDirty();
				}
			});
			actions.add(chat);
			actions.add(att);
			actions.add(del);

			card.add(head, BorderLayout.NORTH);
			card.add(sub, BorderLayout.CENTER);
			card.add(actions, BorderLayout.SOUTH);
			eventList.add(card);
			eventList.add(Box.createVerticalStrut(4));
		}
		eventList.add(Box.createVerticalStrut(8));
		eventList.revalidate();
		eventList.repaint();
	}

	// ------------------------------------------------------------ actions

	private void addRosterMember()
	{
		String name = addName.getText();
		if (name == null || name.trim().isEmpty())
		{
			return;
		}
		if (!service.data().addMember(name))
		{
			JOptionPane.showMessageDialog(this, name.trim() + " is already on the roster.");
			return;
		}
		addName.setText("");
		service.markDirty();
	}

	private void showSyncMenu(JComponent parent)
	{
		JPopupMenu menu = new JPopupMenu();
		boolean discordReady = fetcher.isDiscordConfigured();

		JMenuItem discord = new JMenuItem(discordReady ? "Sync from Discord" : "Sync from Discord (not set up)");
		discord.setEnabled(discordReady);
		discord.addActionListener(e -> syncFromDiscord());
		JMenuItem url = new JMenuItem("Sync from URL");
		url.addActionListener(e -> syncFromUrl());
		JMenuItem both = new JMenuItem("Sync from Discord + URL");
		both.setEnabled(discordReady);
		both.addActionListener(e ->
		{
			syncFromDiscord();
			syncFromUrl();
		});
		JMenuItem help = new JMenuItem("How to link Discord...");
		help.addActionListener(e -> JOptionPane.showMessageDialog(this, RosterFetcher.instructions(),
			"Linking a Discord server", JOptionPane.INFORMATION_MESSAGE));
		menu.add(discord);
		menu.add(url);
		menu.add(both);
		menu.addSeparator();
		menu.add(help);
		menu.show(parent, 0, parent.getHeight());
	}

	/** Pulls the whole server's members through the bot API and merges them in. */
	private void syncFromDiscord()
	{
		if (!fetcher.isDiscordConfigured())
		{
			JOptionPane.showMessageDialog(this, RosterFetcher.instructions(), "Linking a Discord server",
				JOptionPane.INFORMATION_MESSAGE);
			return;
		}
		reportSync("Discord sync");
		fetcher.fetchDiscordRoster((fetched, error) -> SwingUtilities.invokeLater(() ->
		{
			if (error != null)
			{
				JOptionPane.showMessageDialog(this, "Discord sync failed: " + error.getMessage());
				return;
			}
			if (fetched == null || fetched.isEmpty())
			{
				JOptionPane.showMessageDialog(this,
					"Discord returned no members matching the import roles.\n"
						+ "Check 'Discord roles to import' - role names must match exactly.");
				return;
			}
			int added = mergeFetched(fetched);
			JOptionPane.showMessageDialog(this, "Discord sync: " + added + " new, "
				+ (fetched.size() - added) + " already on the roster.");
		}));
	}

	/** Pulls the roster JSON file (GitHub raw, clan site, a bot's webhook output). */
	private void syncFromUrl()
	{
		if (!fetcher.isRosterUrlConfigured())
		{
			JOptionPane.showMessageDialog(this,
				"Set a 'Roster sync URL' in the CC Sight plugin settings first.\n\n"
					+ "It is any https URL returning JSON, e.g. a GitHub raw link.");
			return;
		}
		reportSync("Roster sync");
		fetcher.fetchRosterFile((fetched, error) -> SwingUtilities.invokeLater(() ->
		{
			if (error != null)
			{
				JOptionPane.showMessageDialog(this, "Sync failed: " + error.getMessage());
				return;
			}
			Map<String, RosterMember> map = fetched == null ? java.util.Collections.emptyMap() : fetched;
			int added = mergeFetched(map.values());
			JOptionPane.showMessageDialog(this, "Roster synced: " + added + " added, "
				+ (map.size() - added) + " already on the roster.");
		}));
	}

	/** Shared merge: new names are added, existing rows keep role/note/pin and take the newer rank. */
	private int mergeFetched(java.util.Collection<RosterMember> fetched)
	{
		int added = 0;
		for (RosterMember m : fetched)
		{
			RosterMember local = service.data().get(m.getKey());
			if (local == null)
			{
				service.data().put(m);
				added++;
			}
			else
			{
				service.data().put(new RosterMember(local.getKey(), local.getName(),
					m.getRank().isEmpty() ? local.getRank() : m.getRank(),
					local.getRole().isEmpty() ? m.getRole() : local.getRole(),
					local.getJoined().isEmpty() ? m.getJoined() : local.getJoined(),
					Math.max(local.getLastSeen(), m.getLastSeen()),
					local.isPinned(),
					local.getNote().isEmpty() ? m.getNote() : local.getNote(),
					local.getWorld(), local.isOnline()));
			}
		}
		service.markDirty();
		return added;
	}

	/** Puts "syncing..." on the roster count while a fetch is in flight. */
	private void reportSync(String what)
	{
		rosterCount.setText(what + " in progress...");
	}

	private void copyToClipboard(String text)
	{
		if (text == null || text.isEmpty())
		{
			return;
		}
		java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new java.awt.datatransfer.StringSelection(text), null);
		rosterCount.setText("Copied to clipboard");
	}

	private void showRosterMenu(JComponent parent)
	{
		JPopupMenu menu = new JPopupMenu();
		JMenuItem export = new JMenuItem("Copy roster JSON");
		export.addActionListener(e ->
		{
			java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
				new java.awt.datatransfer.StringSelection(service.data().rosterJson()), null);
		});
		JMenuItem prune = new JMenuItem("Remove members inactive > " + config.inactiveDays() + "d");
		prune.addActionListener(e ->
		{
			long now = System.currentTimeMillis();
			List<String> toRemove = new ArrayList<>();
			for (RosterMember m : service.data().members())
			{
				if (!m.isPinned() && m.getLastSeen() > 0 && (now - m.getLastSeen()) / 86_400_000L > config.inactiveDays())
				{
					toRemove.add(m.getKey());
				}
			}
			if (toRemove.isEmpty())
			{
				JOptionPane.showMessageDialog(this, "Nothing to prune.");
				return;
			}
			String preview = String.join(", ", toRemove.subList(0, Math.min(15, toRemove.size())))
				+ (toRemove.size() > 15 ? ", ... (" + toRemove.size() + " total)" : "");
			if (JOptionPane.showConfirmDialog(this, "Remove from roster:\n" + preview,
				"Prune roster", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
			{
				toRemove.forEach(service.data()::removeMember);
				service.markDirty();
			}
		});
		JMenuItem sample = new JMenuItem("Show sync file example");
		sample.addActionListener(e -> JOptionPane.showMessageDialog(this, exampleRosterJson(),
			"Roster JSON format", JOptionPane.INFORMATION_MESSAGE));
		menu.add(export);
		menu.add(prune);
		menu.add(sample);
		menu.show(parent, 0, parent.getHeight());
	}

	private void showMemberMenu(Component parent, RosterMember m, MouseEvent e)
	{
		JPopupMenu menu = new JPopupMenu();
		JMenuItem note = new JMenuItem("Set note / role...");
		note.addActionListener(ev ->
		{
			String current = m.getRole() + (m.getNote().isEmpty() ? "" : " | " + m.getNote());
			String input = JOptionPane.showInputDialog(this,
				"Role and note for " + m.getName() + "\nformat: role | note", current);
			if (input == null)
			{
				return;
			}
			String[] parts = input.split("\\|", 2);
			RosterMember updated = m.withRole(parts[0].trim())
				.withNote(parts.length > 1 ? parts[1].trim() : m.getNote());
			service.data().put(updated);
			service.markDirty();
		});
		JMenuItem pin = new JMenuItem(m.isPinned() ? "Unpin" : "Pin to top");
		pin.addActionListener(ev ->
		{
			service.data().put(m.withPinned(!m.isPinned()));
			service.markDirty();
		});
		JMenuItem copy = new JMenuItem("Copy name");
		copy.addActionListener(ev -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
			new java.awt.datatransfer.StringSelection(m.getName()), null));
		JMenuItem hop = new JMenuItem(m.isOnline() ? "Copy ::hopto " + m.getWorld() : "Copy ::hopto (offline)");
		hop.setToolTipText("Copies the client's built-in world hop command to paste into chat");
		hop.setEnabled(m.isOnline());
		hop.addActionListener(ev -> copyToClipboard("::hopto " + m.getWorld()));
		JMenuItem remove = new JMenuItem("Remove from roster");
		remove.addActionListener(ev ->
		{
			if (JOptionPane.showConfirmDialog(this, "Remove " + m.getName() + " from the roster?",
				"Remove member", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
			{
				service.data().removeMember(m.getKey());
				service.markDirty();
			}
		});
		menu.add(note);
		menu.add(pin);
		menu.add(copy);
		menu.add(hop);
		menu.addSeparator();
		menu.add(remove);
		menu.show(parent, e == null ? 0 : e.getX(), e == null ? 0 : e.getY());
	}

	private void addEvent()
	{
		String title = evTitle.getText() == null ? "" : evTitle.getText().trim();
		if (title.isEmpty())
		{
			JOptionPane.showMessageDialog(this, "Give the event a title.");
			return;
		}
		long now = System.currentTimeMillis();
		long date = TimeUtil.parseDate(evDate.getText(), now);
		if (date < 0)
		{
			JOptionPane.showMessageDialog(this, "Could not read the date. Try 'sun', '14/12' or '2026-12-14'.");
			return;
		}
		int startMin = TimeUtil.parseTime(evTime.getText());
		if (startMin < 0)
		{
			JOptionPane.showMessageDialog(this, "Could not read the start time. Try '19:00' or '7pm'.");
			return;
		}
		ZonedDateTime start = Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault())
			.withHour(startMin / 60).withMinute(startMin % 60);
		long startMillis = start.toInstant().toEpochMilli();
		long endMillis = 0;
		int endMin = TimeUtil.parseTime(evEnd.getText());
		if (endMin >= 0)
		{
			ZonedDateTime end = Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault())
				.withHour(endMin / 60).withMinute(endMin % 60);
			if (end.isBefore(start))
			{
				end = end.plusDays(1);
			}
			endMillis = end.toInstant().toEpochMilli();
		}

		String id = String.valueOf(System.currentTimeMillis());
		ClanEvent event = new ClanEvent(id, title, "", startMillis, endMillis,
			text(evLocation), text(evHost), text(evRoles), text(evTag));
		service.data().events.put(id, event);
		service.markDirty();

		evTitle.setText("");
		evDate.setText("");
		evTime.setText("");
		evEnd.setText("");
		evLocation.setText("");
		evHost.setText("");
		evRoles.setText("");
		evTag.setText("");
	}

	private void showAttendance(ClanEvent e)
	{
		List<RosterMember> members = service.data().sortedRoster(true);
		if (members.isEmpty())
		{
			JOptionPane.showMessageDialog(this, "The roster is empty - add members first.");
			return;
		}
		JPanel panel = new JPanel();
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		List<JCheckBox> boxes = new ArrayList<>();
		for (RosterMember m : members)
		{
			JCheckBox box = new JCheckBox(m.getName() + (m.getRank().isEmpty() ? "" : "  (" + m.getRank() + ")"),
				service.data().attended(e.getId(), m.getKey()));
			box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			box.setForeground(Color.WHITE);
			boxes.add(box);
			panel.add(box);
		}
		JScrollPane scroll = new JScrollPane(panel);
		scroll.setPreferredSize(new Dimension(260, 400));
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		int result = JOptionPane.showConfirmDialog(this, scroll, "Attendance - " + e.getTitle(),
			JOptionPane.OK_CANCEL_OPTION);
		if (result == JOptionPane.OK_OPTION)
		{
			java.util.Set<String> set = new java.util.HashSet<>();
			for (int i = 0; i < boxes.size(); i++)
			{
				if (boxes.get(i).isSelected())
				{
					set.add(members.get(i).getKey());
				}
			}
			service.data().attendance.put(e.getId(), set);
			service.markDirty();
			JOptionPane.showMessageDialog(this, set.size() + " marked for " + e.getTitle()
				+ ".\nUse 'Copy to chat' to post the roster, or read attendance from each member's tooltip.");
		}
	}

	private String eventChatText(ClanEvent e)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(e.getTitle()).append(" - ").append(TimeUtil.format(e.getStart()));
		if (e.getLocation() != null && !e.getLocation().isEmpty())
		{
			sb.append(" - ").append(e.getLocation());
		}
		if (e.getRoles() != null && !e.getRoles().isEmpty())
		{
			sb.append(" - ").append(e.getRoles());
		}
		return sb.toString();
	}

	// ------------------------------------------------------------ helpers

	private static String text(JTextField f)
	{
		return f.getText() == null ? "" : f.getText().trim();
	}

	private static int parseInt(String s)
	{
		try
		{
			return Integer.parseInt(s.trim().split("\\s+")[0]);
		}
		catch (Exception ex)
		{
			return 0;
		}
	}

	private static String exampleRosterJson()
	{
		return "{\n  \"members\": [\n"
			+ "    { \"name\": \"Zezima\", \"rank\": \"Deputy Owner\", \"role\": \"Tank\",\n"
			+ "      \"joined\": \"2024-03-01\", \"lastSeen\": 1733875200000 },\n"
			+ "    { \"name\": \"New Guy\" }\n"
			+ "  ]\n}\n\n"
			+ "An array [ {...}, {...} ] or a {\"name\": {...}} map also works.";
	}

	private static JPanel row()
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(BorderFactory.createCompoundBorder(
			new EmptyBorder(2, 4, 2, 4),
			BorderFactory.createLineBorder(ColorScheme.DARK_GRAY_COLOR)));
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		return row;
	}

	private static JLabel hint(String text)
	{
		JLabel l = new JLabel("<html><body style='width:170px'>" + text + "</body></html>");
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		l.setBorder(new EmptyBorder(8, 4, 8, 4));
		return l;
	}

	private static JButton small(String text)
	{
		JButton b = new JButton(text);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setMargin(new java.awt.Insets(1, 4, 1, 4));
		return b;
	}

	/** Vertical stack that scrolls properly inside a JScrollPane. */
	private static class ScrollPane extends JPanel implements Scrollable
	{
		ScrollPane()
		{
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			setBackground(ColorScheme.DARK_GRAY_COLOR);
			setBorder(new EmptyBorder(2, 6, 2, 6));
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
		{
			return 100;
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}
	}
}
