package com.dfg.ccsight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class TimeUtilTest
{
	@Test
	public void parsesTimes()
	{
		assertEquals(18 * 60 + 30, TimeUtil.parseTime("18:30"));
		assertEquals(18 * 60 + 30, TimeUtil.parseTime("6:30pm"));
		assertEquals(18 * 60 + 30, TimeUtil.parseTime("630pm"));
		assertEquals(18 * 60 + 30, TimeUtil.parseTime("6:30 PM"));
		assertEquals(0, TimeUtil.parseTime("12am"));
		assertEquals(12 * 60, TimeUtil.parseTime("12pm"));
		assertEquals(19 * 60, TimeUtil.parseTime("19"));
		assertEquals(-1, TimeUtil.parseTime(""));
		assertEquals(-1, TimeUtil.parseTime("nonsense"));
		assertEquals(-1, TimeUtil.parseTime("25:00"));
	}

	@Test
	public void parsesIsoAndDayFirstDates()
	{
		long d = TimeUtil.parseDate("2026-12-14", System.currentTimeMillis());
		assertTrue(d > 0);
		java.time.LocalDate date = java.time.Instant.ofEpochMilli(d)
			.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
		assertEquals(java.time.LocalDate.of(2026, 12, 14), date);
	}

	@Test
	public void parsesRelativeWords()
	{
		long now = java.time.LocalDate.of(2026, 12, 12).atStartOfDay(java.time.ZoneId.systemDefault())
			.toInstant().toEpochMilli();
		assertEquals(now, TimeUtil.parseDate("today", now));
		assertEquals(now + 86_400_000L, TimeUtil.parseDate("tomorrow", now));
		// 2026-12-12 is a Saturday, so the next Sunday is the 13th
		java.time.LocalDate sun = java.time.Instant.ofEpochMilli(TimeUtil.parseDate("sun", now))
			.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
		assertEquals(java.time.LocalDate.of(2026, 12, 13), sun);
		java.time.LocalDate nextFri = java.time.Instant.ofEpochMilli(TimeUtil.parseDate("next fri", now))
			.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
		assertEquals(java.time.DayOfWeek.FRIDAY, nextFri.getDayOfWeek());
	}

	@Test
	public void parsesMonthName()
	{
		long now = java.time.LocalDate.of(2026, 12, 12).atStartOfDay(java.time.ZoneId.systemDefault())
			.toInstant().toEpochMilli();
		java.time.LocalDate d = java.time.Instant.ofEpochMilli(TimeUtil.parseDate("dec 14", now))
			.atZone(java.time.ZoneId.systemDefault()).toLocalDate();
		assertEquals(java.time.LocalDate.of(2026, 12, 14), d);
	}

	@Test
	public void rejectsGarbage()
	{
		assertEquals(-1, TimeUtil.parseDate("", System.currentTimeMillis()));
		assertEquals(-1, TimeUtil.parseDate("someday", System.currentTimeMillis()));
	}

	@Test
	public void relativeText()
	{
		long now = System.currentTimeMillis();
		assertEquals("now", TimeUtil.relative(now, now));
		assertEquals("in 2h 0m", TimeUtil.relative(now + 7_200_000L, now));
		assertTrue(TimeUtil.relative(now - 3_600_000L, now).endsWith("ago"));
	}
}
