package com.dfg.ccsight;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws a tile marker and/or a rank name tag over every clan or guest clan member you can
 * actually see. Members on other worlds are handled by the panel instead.
 */
public class CcSightOverlay extends Overlay
{
	private final Client client;
	private final CcSightConfig config;
	private final CcSightPlugin plugin;

	public CcSightOverlay(Client client, CcSightConfig config, CcSightPlugin plugin)
	{
		this.client = client;
		this.config = config;
		this.plugin = plugin;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// nothing to draw until the player is logged in
		if (client.getLocalPlayer() == null)
		{
			return null;
		}

		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

		final Color clanColor = config.clanColor() == null ? Color.CYAN : config.clanColor();
		final Color guestColor = config.guestColor() == null ? Color.GREEN : config.guestColor();
		final boolean onlyRoster = config.onlyTagListed();
		final boolean tiles = config.showTiles();
		final boolean names = config.showNames();

		for (Player player : client.getPlayers())
		{
			if (player == null || player.getName() == null)
			{
				continue;
			}

			final boolean clan = player.isClanMember();
			final boolean guest = !clan && player.isFriendsChatMember();
			if (!clan && !guest)
			{
				continue;
			}

			final String name = player.getName();
			if (onlyRoster && !plugin.isRosterTracked(name))
			{
				continue;
			}

			Color color = clan ? clanColor : guestColor;
			if (plugin.isRosterTracked(name))
			{
				// roster members get a brighter outline so they stand out
				color = color.brighter();
			}

			if (tiles)
			{
				Polygon poly = player.getCanvasTilePoly();
				if (poly != null)
				{
					graphics.setColor(color);
					graphics.draw(poly);
					graphics.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 30));
					graphics.fill(poly);
				}
			}

			if (names)
			{
				renderTag(graphics, player, plugin.tagFor(name, clan), color);
			}
		}
		return null;
	}

	private void renderTag(Graphics2D graphics, Player player, String text, Color color)
	{
		if (text == null || text.isEmpty())
		{
			return;
		}
		Point point = player.getCanvasTextLocation(graphics, text, player.getLogicalHeight() + 45);
		if (point == null)
		{
			return;
		}

		FontMetrics fm = graphics.getFontMetrics();
		int x = point.getX();
		int y = point.getY();
		Rectangle2D bounds = fm.getStringBounds(text, graphics);
		int w = (int) bounds.getWidth();
		int h = fm.getHeight();

		graphics.setColor(new Color(0, 0, 0, 160));
		graphics.fillRoundRect(x - w / 2 - 4, y - h + 2, w + 8, h + 2, 8, 8);
		graphics.setColor(color);
		graphics.drawRoundRect(x - w / 2 - 4, y - h + 2, w + 8, h + 2, 8, 8);
		graphics.setColor(Color.WHITE);
		graphics.drawString(text, x - w / 2, y);
	}

	/** Every member of the channels the client is in, for diagnostics. */
	public List<String> onlineNames()
	{
		List<String> names = new ArrayList<>();
		ClanChannel clan = client.getClanChannel();
		if (clan != null)
		{
			for (ClanChannelMember m : clan.getMembers())
			{
				names.add(m.getName());
			}
		}
		ClanChannel guest = client.getGuestClanChannel();
		if (guest != null)
		{
			for (ClanChannelMember m : guest.getMembers())
			{
				names.add(m.getName());
			}
		}
		return names;
	}
}
