package com.dfg.ccsight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ClanDataTest
{
	/** Mirrors what the plugin builds from the injected Gson. */
	private static final Gson GSON = new GsonBuilder()
		.setPrettyPrinting()
		.disableHtmlEscaping()
		.create();

	@Test
	public void addMemberIsCaseInsensitiveAndIdempotent()
	{
		ClanData data = new ClanData(GSON);
		assertTrue(data.addMember("Zezima"));
		assertFalse(data.addMember("zezima"));
		assertEquals(1, data.members().size());
		assertNotNull(data.get("ZEZIMA"));
	}

	@Test
	public void markSeenAddsNewMemberAndStampsTime()
	{
		ClanData data = new ClanData(GSON);
		long before = System.currentTimeMillis();
		data.markSeen("New Guy", "Deputy Owner", "512");
		RosterMember m = data.get("new guy");
		assertNotNull(m);
		assertEquals("New Guy", m.getName());
		assertEquals("Deputy Owner", m.getRank());
		assertEquals("512", m.getWorld());
		assertTrue(m.isOnline());
		assertTrue(m.getLastSeen() >= before);
	}

	@Test
	public void markSeenTwiceKeepsSingleEntry()
	{
		ClanData data = new ClanData(GSON);
		data.markSeen("Bob", "Rank 100", "302");
		data.markSeen("bob", "Rank 100", "308");
		assertEquals(1, data.members().size());
		assertEquals("308", data.get("bob").getWorld());
	}

	@Test
	public void clearPresenceKeepsRoster()
	{
		ClanData data = new ClanData(GSON);
		data.markSeen("Bob", "", "302");
		data.clearPresence();
		assertEquals(1, data.members().size());
		assertFalse(data.get("bob").isOnline());
	}

	@Test
	public void roundTripsThroughJson()
	{
		ClanData data = new ClanData(GSON);
		data.markSeen("Alice", "Owner", "330");
		data.get("alice").withRole("Tank");
		data.put(data.get("alice").withRole("Tank").withPinned(true).withNote("main tank"));
		data.toggleAttendance("ev1", "alice");

		ClanData copy = new ClanData(GSON);
		copy.loadRoster(data.rosterJson());
		copy.loadAttendance(data.attendanceJson());

		RosterMember a = copy.get("alice");
		assertEquals("Tank", a.getRole());
		assertEquals("main tank", a.getNote());
		assertTrue(a.isPinned());
		assertTrue(copy.attended("ev1", "Alice"));
		assertEquals(1, copy.attendanceCount("alice"));
	}

	@Test
	public void mergeAcceptsArrayOfRows()
	{
		ClanData data = new ClanData(GSON);
		int n = data.mergeRoster(new JsonParser().parse(
			"[{\"name\":\"Row One\",\"rank\":\"Admin\"},{\"name\":\"Row Two\"}]"));
		assertEquals(2, n);
		assertEquals("Admin", data.get("row one").getRank());
	}

	@Test
	public void mergeAcceptsWrappedMembers()
	{
		ClanData data = new ClanData(GSON);
		int n = data.mergeRoster(new JsonParser().parse(
			"{\"clan\":\"CC Sight\",\"members\":[{\"name\":\"Wrapped\"}]}"));
		assertEquals(1, n);
		assertNotNull(data.get("wrapped"));
	}

	@Test
	public void mergeDoesNotClobberLocalRoleOrNote()
	{
		ClanData data = new ClanData(GSON);
		data.markSeen("Local", "", "");
		data.put(data.get("local").withRole("Healer").withNote("keep me"));
		data.mergeRoster(new JsonParser().parse("[{\"name\":\"Local\",\"role\":\"Remote\"}]"));
		assertEquals("Healer", data.get("local").getRole());
		assertEquals("keep me", data.get("local").getNote());
	}

	@Test
	public void corruptJsonDoesNotThrow()
	{
		ClanData data = new ClanData(GSON);
		data.loadRoster("not json at all {{{");
		assertEquals(0, data.members().size());
		data.loadEvents("[1,2,3]");
		assertEquals(0, data.events.size());
	}

	@Test
	public void eventsRoundTripAndSort()
	{
		ClanData data = new ClanData(GSON);
		long now = System.currentTimeMillis();
		data.events.put("b", new ClanEvent("b", "Later", "", now + 7_200_000, 0, "CoX", "Bob", "maxed", "raids"));
		data.events.put("a", new ClanEvent("a", "Sooner", "", now + 3_600_000, 0, "", "", "", ""));

		ClanData copy = new ClanData(GSON);
		copy.loadEvents(data.eventsJson());
		assertEquals(2, copy.events.size());
		assertEquals("Sooner", copy.sortedEvents().get(0).getTitle());
		assertNull(copy.get("nobody"));
	}

	@Test
	public void removeEventDropsAttendance()
	{
		ClanData data = new ClanData(GSON);
		data.events.put("e", new ClanEvent("e", "T", "", 1, 0, "", "", "", ""));
		data.toggleAttendance("e", "alice");
		data.removeEvent("e");
		assertEquals(0, data.events.size());
		assertEquals(0, data.attendanceCount("alice"));
	}
}
