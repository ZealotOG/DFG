package com.dfg.ccsight;

import java.util.Objects;
import lombok.Value;

/**
 * A clan event (raids night, skill of the week, ...). Times are epoch millis.
 */
@Value
public class ClanEvent
{
	String id;
	String title;
	String description;
	long start;
	long end;
	String location;
	String host;
	String roles;
	String tag;

	public boolean isLive(long now)
	{
		return now >= start && now <= (end > 0 ? end : start + 3_600_000L);
	}

	public boolean isUpcoming(long now)
	{
		return now < start;
	}

	public long effectiveEnd()
	{
		return end > 0 ? end : start + 3_600_000L;
	}

	public ClanEvent withTitle(String v)
	{
		return new ClanEvent(id, v, description, start, end, location, host, roles, tag);
	}

	public ClanEvent withDescription(String v)
	{
		return new ClanEvent(id, title, v, start, end, location, host, roles, tag);
	}

	public ClanEvent withTimes(long s, long e)
	{
		return new ClanEvent(id, title, description, s, e, location, host, roles, tag);
	}

	public ClanEvent withDetails(String loc, String h, String r, String t)
	{
		return new ClanEvent(id, title, description, start, end, loc, h, r, t);
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof ClanEvent))
		{
			return false;
		}
		ClanEvent e = (ClanEvent) o;
		return Objects.equals(id, e.id) && Objects.equals(title, e.title) && start == e.start && end == e.end
			&& Objects.equals(description, e.description) && Objects.equals(location, e.location)
			&& Objects.equals(host, e.host) && Objects.equals(roles, e.roles) && Objects.equals(tag, e.tag);
	}

	@Override
	public int hashCode()
	{
		return Objects.hash(id, title, start, end);
	}
}
