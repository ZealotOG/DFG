package com.dfg.ccsight;

import java.util.ArrayList;
import java.util.List;

/**
 * Small date helpers. Everything the user types is in the machine's local time
 * (America/Chicago on this machine), everything stored is epoch millis.
 */
public final class TimeUtil
{
	private static final String[] MONTHS = {
		"jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"
	};

	private TimeUtil()
	{
	}

	/** "18:30" / "6:30pm" / "630pm" -> minutes since midnight, or -1. */
	public static int parseTime(String raw)
	{
		if (raw == null)
		{
			return -1;
		}
		String s = raw.trim().toLowerCase().replace(" ", "").replace(".", ":");
		boolean pm = s.endsWith("pm") || s.endsWith("p");
		boolean am = s.endsWith("am") || s.endsWith("a");
		if (pm || am)
		{
			s = s.substring(0, s.length() - (s.endsWith("m") ? 2 : 1));
		}
		int h;
		int m = 0;
		try
		{
			if (s.contains(":"))
			{
				String[] parts = s.split(":", 2);
				h = Integer.parseInt(parts[0]);
				m = parts.length > 1 && !parts[1].isEmpty() ? Integer.parseInt(parts[1]) : 0;
			}
			else if (s.length() <= 2)
			{
				h = Integer.parseInt(s);
			}
			else if (s.length() == 3 || s.length() == 4)
			{
				h = Integer.parseInt(s.substring(0, s.length() - 2));
				m = Integer.parseInt(s.substring(s.length() - 2));
			}
			else
			{
				return -1;
			}
		}
		catch (NumberFormatException ex)
		{
			return -1;
		}
		if (pm && h < 12)
		{
			h += 12;
		}
		if (am && h == 12)
		{
			h = 0;
		}
		if (h < 0 || h > 23 || m < 0 || m > 59)
		{
			return -1;
		}
		return h * 60 + m;
	}

	/**
	 * Parses a date as typed: "2026-12-14", "14/12", "14/12/2026", "dec 14",
	 * "dec 14 2026", "today", "tomorrow", "fri", "next fri".
	 * Returns epoch millis at local midnight, or -1.
	 */
	public static long parseDate(String raw, long now)
	{
		if (raw == null || raw.trim().isEmpty())
		{
			return -1;
		}
		String s = raw.trim().toLowerCase().replace(",", "").replace(".", "");
		java.time.LocalDate today = java.time.Instant.ofEpochMilli(now)
			.atZone(java.time.ZoneId.systemDefault()).toLocalDate();

		if (s.equals("today") || s.equals("tdy"))
		{
			return today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		}
		if (s.equals("tomorrow") || s.equals("tmr"))
		{
			return today.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		}

		try
		{
			if (s.matches("\\d{4}-\\d{1,2}-\\d{1,2}"))
			{
				return java.time.LocalDate.parse(s).atStartOfDay(java.time.ZoneId.systemDefault())
					.toInstant().toEpochMilli();
			}
			if (s.matches("\\d{1,2}/\\d{1,2}(/\\d{2,4})?"))
			{
				String[] p = s.split("/");
				int d = Integer.parseInt(p[0]);
				int mo = Integer.parseInt(p[1]);
				int y = p.length > 2 ? Integer.parseInt(p[2]) : today.getYear();
				if (y < 100)
				{
					y += 2000;
				}
				return java.time.LocalDate.of(y, mo, d).atStartOfDay(java.time.ZoneId.systemDefault())
					.toInstant().toEpochMilli();
			}
		}
		catch (RuntimeException ex)
		{
			return -1;
		}

		// weekday, optionally prefixed with "next"
		boolean next = s.startsWith("next ");
		String wd = next ? s.substring(5).trim() : s;
		java.time.DayOfWeek day = weekday(wd);
		if (day != null)
		{
			// the next time that weekday comes round; "next fri" always skips to the
			// following week's Friday even if today is Friday
			java.time.LocalDate d = today;
			int guard = 0;
			do
			{
				d = d.plusDays(1);
				guard++;
			}
			while ((d.getDayOfWeek() != day || (next && guard < 7)) && guard < 14);
			return d.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		}

		// "dec 14" / "dec 14 2026"
		String[] p = s.split("\\s+");
		if (p.length >= 2)
		{
			int mo = month(p[0]);
			if (mo > 0)
			{
				try
				{
					int d = Integer.parseInt(p[1]);
					int y = p.length > 2 ? Integer.parseInt(p[2]) : today.getYear();
					if (y < 100)
					{
						y += 2000;
					}
					java.time.LocalDate date = java.time.LocalDate.of(y, mo, d);
					if (p.length == 2 && date.isBefore(today))
					{
						date = date.plusYears(1);
					}
					return date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
				}
				catch (RuntimeException ex)
				{
					return -1;
				}
			}
		}
		return -1;
	}

	private static java.time.DayOfWeek weekday(String s)
	{
		switch (s)
		{
			case "mon": case "monday": return java.time.DayOfWeek.MONDAY;
			case "tue": case "tues": case "tuesday": return java.time.DayOfWeek.TUESDAY;
			case "wed": case "weds": case "wednesday": return java.time.DayOfWeek.WEDNESDAY;
			case "thu": case "thur": case "thurs": case "thursday": return java.time.DayOfWeek.THURSDAY;
			case "fri": case "friday": return java.time.DayOfWeek.FRIDAY;
			case "sat": case "saturday": return java.time.DayOfWeek.SATURDAY;
			case "sun": case "sunday": return java.time.DayOfWeek.SUNDAY;
			default: return null;
		}
	}

	private static int month(String s)
	{
		for (int i = 0; i < MONTHS.length; i++)
		{
			if (MONTHS[i].equals(s) || (s.length() >= 3 && MONTHS[i].startsWith(s)))
			{
				return i + 1;
			}
		}
		return -1;
	}

	/** "Sat 14 Dec, 18:30" */
	public static String format(long millis)
	{
		java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(millis)
			.atZone(java.time.ZoneId.systemDefault());
		return String.format("%s %d %s, %02d:%02d",
			t.getDayOfWeek().toString().substring(0, 3).charAt(0)
				+ t.getDayOfWeek().toString().substring(1, 3).toLowerCase(),
			t.getDayOfMonth(),
			MONTHS[t.getMonthValue() - 1].substring(0, 1).toUpperCase() + MONTHS[t.getMonthValue() - 1].substring(1),
			t.getHour(), t.getMinute());
	}

	/** "Sat 18:30" for this week's events. */
	public static String formatShort(long millis)
	{
		java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(millis)
			.atZone(java.time.ZoneId.systemDefault());
		String dow = t.getDayOfWeek().toString();
		return dow.charAt(0) + dow.substring(1, 3).toLowerCase() + " " + String.format("%02d:%02d", t.getHour(), t.getMinute());
	}

	/** "in 2h 15m" / "in 3d" / "now" / "12m ago" */
	public static String relative(long target, long now)
	{
		long diff = target - now;
		boolean past = diff < 0;
		diff = Math.abs(diff);
		String text;
		if (diff < 60_000)
		{
			text = "now";
		}
		else if (diff < 3_600_000)
		{
			text = (diff / 60_000) + "m";
		}
		else if (diff < 86_400_000)
		{
			text = (diff / 3_600_000) + "h " + ((diff % 3_600_000) / 60_000) + "m";
		}
		else
		{
			text = (diff / 86_400_000) + "d";
		}
		if (text.equals("now"))
		{
			return text;
		}
		return past ? text + " ago" : "in " + text;
	}

	/** "14:30" for a duration field ("90" -> "1h 30m"). */
	public static String duration(long millis)
	{
		long mins = Math.max(0, millis / 60_000);
		if (mins < 60)
		{
			return mins + "m";
		}
		return (mins / 60) + "h" + (mins % 60 == 0 ? "" : " " + (mins % 60) + "m");
	}

	public static List<String> suggestions()
	{
		return new ArrayList<>(List.of("18:30", "8pm", "sun 19:00"));
	}
}
