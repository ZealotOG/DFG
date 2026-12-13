package com.dfg.ccsight;

import java.awt.Color;
import lombok.Value;

/**
 * One row of the roster. Immutable; the store replaces rows on change.
 */
@Value
public class RosterMember
{
	/** Lower-cased, spaces kept - this is the key used everywhere. */
	String key;
	String name;
	String rank;
	String role;
	String joined;
	long lastSeen;
	boolean pinned;
	String note;
	String world;
	boolean online;

	public RosterMember withLastSeen(long when)
	{
		return new RosterMember(key, name, rank, role, joined, Math.max(lastSeen, when), pinned, note, world, online);
	}

	public RosterMember withRole(String newRole)
	{
		return new RosterMember(key, name, rank, newRole, joined, lastSeen, pinned, note, world, online);
	}

	public RosterMember withNote(String newNote)
	{
		return new RosterMember(key, name, rank, role, joined, lastSeen, pinned, newNote, world, online);
	}

	public RosterMember withPinned(boolean newPinned)
	{
		return new RosterMember(key, name, rank, role, joined, lastSeen, newPinned, note, world, online);
	}

	public RosterMember withPresence(boolean isOnline, String currentWorld)
	{
		return new RosterMember(key, name, rank, role, joined, lastSeen, pinned, note, currentWorld, isOnline);
	}

	public static RosterMember fresh(String name)
	{
		return new RosterMember(key(name), name, "", "", today(), 0L, false, "", "", false);
	}

	public static String key(String name)
	{
		return name == null ? "" : name.trim().replace('\u00a0', ' ').toLowerCase();
	}

	public static String today()
	{
		return java.time.LocalDate.now().toString();
	}

	/** 0x22C55E green -> 0xEAB308 amber -> 0xEF4444 red. */
	public Color activityColor(int inactiveDays)
	{
		if (lastSeen <= 0)
		{
			return new Color(0x6B7280);
		}
		long days = (System.currentTimeMillis() - lastSeen) / 86_400_000L;
		if (days <= inactiveDays / 3)
		{
			return new Color(0x22C55E);
		}
		if (days <= inactiveDays)
		{
			return new Color(0xEAB308);
		}
		return new Color(0xEF4444);
	}
}
