package com.dfg.ccsight;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Plain-Java container for everything the plugin persists, plus (de)serialisation.
 * Deliberately free of RuneLite types so it can be unit tested and so the format
 * stays readable if someone wants to hand-edit their saved roster.
 *
 * <p>The Gson instance is handed in (the plugin passes the client's own Gson derived
 * with {@code newBuilder()}); there is no Gson created in here.</p>
 */
public class ClanData
{
	private final Gson gson;
	private final JsonParser parser;

	public ClanData(Gson gson)
	{
		this.gson = gson;
		this.parser = new JsonParser();
	}

	/** key -> member */
	public final Map<String, RosterMember> roster = new LinkedHashMap<>();
	/** event id -> event */
	public final Map<String, ClanEvent> events = new LinkedHashMap<>();
	/** event id -> (member key -> attended) */
	public final Map<String, Set<String>> attendance = new HashMap<>();

	public boolean addMember(String name)
	{
		String k = RosterMember.key(name);
		if (k.isEmpty() || roster.containsKey(k))
		{
			return false;
		}
		roster.put(k, RosterMember.fresh(name.trim()));
		return true;
	}

	public boolean removeMember(String key)
	{
		return roster.remove(RosterMember.key(key)) != null;
	}

	public RosterMember get(String key)
	{
		return roster.get(RosterMember.key(key));
	}

	public void put(RosterMember m)
	{
		roster.put(m.getKey(), m);
	}

	/** Marks a member as seen now, adding them to the roster if they are new. */
	public void markSeen(String name, String rank, String world)
	{
		String k = RosterMember.key(name);
		if (k.isEmpty())
		{
			return;
		}
		long now = System.currentTimeMillis();
		RosterMember existing = roster.get(k);
		if (existing == null)
		{
			roster.put(k, new RosterMember(k, name.trim(), rank == null ? "" : rank, "", RosterMember.today(),
				now, false, "", world == null ? "" : world, true));
		}
		else
		{
			RosterMember updated = existing.withLastSeen(now).withPresence(true, world == null ? "" : world);
			if (rank != null && !rank.isEmpty())
			{
				updated = new RosterMember(updated.getKey(), updated.getName(), rank, updated.getRole(),
					updated.getJoined(), updated.getLastSeen(), updated.isPinned(), updated.getNote(),
					updated.getWorld(), true);
			}
			roster.put(k, updated);
		}
	}

	public void clearPresence()
	{
		List<String> keys = new ArrayList<>(roster.keySet());
		for (String k : keys)
		{
			RosterMember m = roster.get(k);
			if (m.isOnline())
			{
				roster.put(k, m.withPresence(false, m.getWorld()));
			}
		}
	}

	public boolean toggleAttendance(String eventId, String memberKey)
	{
		Set<String> set = attendance.computeIfAbsent(eventId, k -> new HashSet<>());
		String k = RosterMember.key(memberKey);
		if (!set.remove(k))
		{
			set.add(k);
		}
		return set.contains(k);
	}

	public boolean attended(String eventId, String memberKey)
	{
		Set<String> set = attendance.get(eventId);
		return set != null && set.contains(RosterMember.key(memberKey));
	}

	public int attendanceCount(String memberKey)
	{
		String k = RosterMember.key(memberKey);
		int n = 0;
		for (Set<String> set : attendance.values())
		{
			if (set.contains(k))
			{
				n++;
			}
		}
		return n;
	}

	public void removeEvent(String id)
	{
		events.remove(id);
		attendance.remove(id);
	}

	// ---------------------------------------------------------------- json

	public String rosterJson()
	{
		return gson.toJson(roster);
	}

	public String eventsJson()
	{
		return gson.toJson(events);
	}

	public String attendanceJson()
	{
		JsonObject root = new JsonObject();
		for (Map.Entry<String, Set<String>> e : attendance.entrySet())
		{
			JsonArray arr = new JsonArray();
			e.getValue().forEach(arr::add);
			root.add(e.getKey(), arr);
		}
		return gson.toJson(root);
	}

	public void loadRoster(String json)
	{
		roster.clear();
		if (json == null || json.trim().isEmpty())
		{
			return;
		}
		try
		{
			JsonElement el = parser.parse(json);
			mergeRoster(el);
		}
		catch (RuntimeException ex)
		{
			// corrupt config: start empty rather than crash the client
		}
	}

	public void loadEvents(String json)
	{
		events.clear();
		if (json == null || json.trim().isEmpty())
		{
			return;
		}
		try
		{
			JsonElement el = parser.parse(json);
			if (!el.isJsonObject())
			{
				return;
			}
			for (Map.Entry<String, JsonElement> e : el.getAsJsonObject().entrySet())
			{
				ClanEvent ev = gson.fromJson(e.getValue(), ClanEvent.class);
				if (ev != null && ev.getTitle() != null)
				{
					events.put(ev.getId() == null ? e.getKey() : ev.getId(), ev);
				}
			}
		}
		catch (RuntimeException ex)
		{
			events.clear();
		}
	}

	public void loadAttendance(String json)
	{
		attendance.clear();
		if (json == null || json.trim().isEmpty())
		{
			return;
		}
		try
		{
			JsonElement el = parser.parse(json);
			if (!el.isJsonObject())
			{
				return;
			}
			for (Map.Entry<String, JsonElement> e : el.getAsJsonObject().entrySet())
			{
				Set<String> set = new HashSet<>();
				for (JsonElement v : e.getValue().getAsJsonArray())
				{
					set.add(RosterMember.key(v.getAsString()));
				}
				attendance.put(e.getKey(), set);
			}
		}
		catch (RuntimeException ex)
		{
			attendance.clear();
		}
	}

	/**
	 * Accepts either {"key": {...}, ...} or [ {...}, ... ] - the two shapes people
	 * naturally produce in a sheet export or by hand. Entries the local roster already
	 * has keep their local role/note/pinned values; lastSeen takes the newer of the two.
	 */
	public int mergeRoster(JsonElement el)
	{
		List<JsonObject> rows = new ArrayList<>();
		if (el == null || el.isJsonNull())
		{
			return 0;
		}
		if (el.isJsonArray())
		{
			for (JsonElement e : el.getAsJsonArray())
			{
				if (e.isJsonObject())
				{
					rows.add(e.getAsJsonObject());
				}
			}
		}
		else if (el.isJsonObject())
		{
			JsonObject obj = el.getAsJsonObject();
			if (obj.has("members") && obj.get("members").isJsonArray())
			{
				return mergeRoster(obj.get("members"));
			}
			for (Map.Entry<String, JsonElement> e : obj.entrySet())
			{
				if (!e.getValue().isJsonObject())
				{
					continue;
				}
				JsonObject row = e.getValue().getAsJsonObject();
				if (!row.has("name"))
				{
					row.addProperty("name", e.getKey());
				}
				rows.add(row);
			}
		}

		int merged = 0;
		for (JsonObject row : rows)
		{
			String name = str(row, "name");
			if (name == null || name.trim().isEmpty())
			{
				continue;
			}
			String k = RosterMember.key(name);
			RosterMember local = roster.get(k);
			String rank = str(row, "rank");
			String role = str(row, "role");
			String note = str(row, "note");
			long lastSeen = num(row, "lastSeen");
			String joined = str(row, "joined");
			boolean pinned = row.has("pinned") && row.get("pinned").isJsonPrimitive() && row.get("pinned").getAsBoolean();

			if (local == null)
			{
				roster.put(k, new RosterMember(k, name.trim(), nz(rank), nz(role), nz(joined), lastSeen, pinned,
					nz(note), "", false));
			}
			else
			{
				roster.put(k, new RosterMember(k, local.getName(),
					rank != null && !rank.isEmpty() ? rank : local.getRank(),
					local.getRole().isEmpty() ? nz(role) : local.getRole(),
					local.getJoined().isEmpty() ? nz(joined) : local.getJoined(),
					Math.max(local.getLastSeen(), lastSeen),
					local.isPinned() || pinned,
					local.getNote().isEmpty() ? nz(note) : local.getNote(),
					local.getWorld(), local.isOnline()));
			}
			merged++;
		}
		return merged;
	}

	public List<RosterMember> sortedRoster(boolean onlineFirst)
	{
		List<RosterMember> list = new ArrayList<>(roster.values());
		list.sort((a, b) ->
		{
			if (a.isPinned() != b.isPinned())
			{
				return a.isPinned() ? -1 : 1;
			}
			if (onlineFirst && a.isOnline() != b.isOnline())
			{
				return a.isOnline() ? -1 : 1;
			}
			return a.getName().compareToIgnoreCase(b.getName());
		});
		return list;
	}

	public List<ClanEvent> sortedEvents()
	{
		List<ClanEvent> list = new ArrayList<>(events.values());
		list.sort((a, b) -> Long.compare(a.getStart(), b.getStart()));
		return list;
	}

	public Collection<RosterMember> members()
	{
		return roster.values();
	}

	private static String str(JsonObject o, String field)
	{
		JsonElement e = o.get(field);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	private static long num(JsonObject o, String field)
	{
		JsonElement e = o.get(field);
		if (e == null || e.isJsonNull())
		{
			return 0;
		}
		try
		{
			return e.getAsLong();
		}
		catch (RuntimeException ex)
		{
			return 0;
		}
	}

	private static String nz(String s)
	{
		return s == null ? "" : s;
	}
}
