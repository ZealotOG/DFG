package com.dfg.ccsight;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Reads roster data over https: either the clan's roster JSON file, or a Discord server's
 * member list.
 *
 * <p>Discord does not hand out a member list without a bot, so there are two modes:</p>
 * <ul>
 *   <li><b>Bot mode</b> - a bot token with the Server Members intent can page
 *   {@code GET /guilds/{id}/members} for the whole server (1000 per page).</li>
 *   <li><b>Webhook mode</b> - point the plugin at any URL returning the roster JSON (a
 *   GitHub raw file your own bot rewrites, a Google Apps Script, ...).</li>
 * </ul>
 *
 * <p>Every request runs on the OkHttp thread pool and hands its result back through a
 * callback; nothing here touches the client thread.</p>
 */
@Slf4j
public class RosterFetcher
{
	private static final String DISCORD_API = "https://discord.com/api/v10";
	/** 40 pages of 1000 is 40k members - far past any clan, and a hard stop on runaway loops. */
	private static final int MAX_PAGES = 40;

	public interface Callback<T>
	{
		void done(T result, Throwable error);
	}

	private final OkHttpClient httpClient;
	private final Gson gson;
	private final JsonParser parser = new JsonParser();
	private final String rosterUrl;
	private final String rosterToken;
	private final String discordToken;
	private final String guildId;
	private final String includeRoles;
	private final boolean skipBots;

	public RosterFetcher(OkHttpClient httpClient, Gson gson, CcSightConfig config)
	{
		this.httpClient = httpClient;
		this.gson = gson;
		this.rosterUrl = trimmed(config.rosterSyncUrl());
		this.rosterToken = trimmed(config.rosterSyncToken());
		this.discordToken = trimmed(config.discordToken());
		this.guildId = trimmed(config.discordGuildId());
		this.includeRoles = trimmed(config.discordRoles());
		this.skipBots = config.discordSkipBots();
	}

	private static String trimmed(String s)
	{
		return s == null ? "" : s.trim();
	}

	public boolean isRosterUrlConfigured()
	{
		return !rosterUrl.isEmpty();
	}

	public boolean isDiscordConfigured()
	{
		return !discordToken.isEmpty() && !guildId.isEmpty();
	}

	// ------------------------------------------------------------ roster file

	/** Fetches the roster file. Only members with a "name" are kept. */
	public void fetchRosterFile(Callback<Map<String, RosterMember>> cb)
	{
		if (!isRosterUrlConfigured())
		{
			cb.done(null, new IOException("no roster sync URL set"));
			return;
		}
		HttpUrl url = HttpUrl.parse(rosterUrl);
		if (url == null || !"https".equals(url.scheme()))
		{
			cb.done(null, new IOException("the roster URL must be an https:// link"));
			return;
		}

		Request.Builder request = new Request.Builder().url(url)
			.header("Accept", "application/json")
			.header("User-Agent", "dfg-cc-sight");
		if (!rosterToken.isEmpty())
		{
			request.header("Authorization", "Bearer " + rosterToken);
		}

		enqueue(request.build(), (body, error) ->
		{
			if (error != null)
			{
				cb.done(null, error);
				return;
			}
			try
			{
				ClanData tmp = new ClanData(gson);
				tmp.mergeRoster(parser.parse(body));
				Map<String, RosterMember> out = new LinkedHashMap<>();
				for (RosterMember m : tmp.members())
				{
					out.put(m.getKey(), m);
				}
				if (out.isEmpty())
				{
					cb.done(null, new IOException("the roster file had no members with a \"name\""));
					return;
				}
				cb.done(out, null);
			}
			catch (RuntimeException ex)
			{
				cb.done(null, new IOException("the roster file is not valid JSON: " + ex.getMessage()));
			}
		});
	}

	// ------------------------------------------------------------ discord

	/** Pulls the whole guild: role names first, then every page of members. */
	public void fetchDiscordRoster(Callback<List<RosterMember>> cb)
	{
		if (!isDiscordConfigured())
		{
			cb.done(null, new IOException("set a Discord bot token and server id first"));
			return;
		}

		fetchDiscordJson(DISCORD_API + "/guilds/" + guildId + "/roles", (rolesBody, rolesError) ->
		{
			if (rolesError != null)
			{
				cb.done(null, rolesError);
				return;
			}
			Map<String, String> roleNames = new LinkedHashMap<>();
			for (JsonElement e : rolesBody)
			{
				JsonObject r = e.getAsJsonObject();
				if (r.has("id") && r.has("name"))
				{
					roleNames.put(r.get("id").getAsString(), r.get("name").getAsString());
				}
			}
			fetchDiscordMembers(roleNames, new ArrayList<>(), "0", 0, cb);
		});
	}

	private void fetchDiscordMembers(Map<String, String> roleNames, List<JsonObject> collected,
		String after, int page, Callback<List<RosterMember>> cb)
	{
		if (page >= MAX_PAGES)
		{
			cb.done(toRoster(collected, roleNames), null);
			return;
		}
		String url = DISCORD_API + "/guilds/" + guildId + "/members?limit=1000&after=" + after;
		fetchDiscordJson(url, (body, error) ->
		{
			if (error != null)
			{
				cb.done(null, error);
				return;
			}
			if (body.size() == 0)
			{
				cb.done(toRoster(collected, roleNames), null);
				return;
			}

			String next = after;
			for (JsonElement e : body)
			{
				JsonObject member = e.getAsJsonObject();
				collected.add(member);
				JsonObject user = member.has("user") && member.get("user").isJsonObject()
					? member.getAsJsonObject("user") : null;
				if (user != null && user.has("id"))
				{
					next = user.get("id").getAsString();
				}
			}

			if (body.size() < 1000 || next.equals(after))
			{
				cb.done(toRoster(collected, roleNames), null);
				return;
			}
			fetchDiscordMembers(roleNames, collected, next, page + 1, cb);
		});
	}

	private void fetchDiscordJson(String url, Callback<JsonArray> cb)
	{
		HttpUrl parsed = HttpUrl.parse(url);
		if (parsed == null)
		{
			cb.done(null, new IOException("bad Discord API URL"));
			return;
		}
		Request request = new Request.Builder().url(parsed)
			.header("Authorization", "Bot " + discordToken.replaceFirst("^Bot\\s+", ""))
			.header("User-Agent", "DiscordBot (dfg-cc-sight, 1.0)")
			.header("Accept", "application/json")
			.get()
			.build();

		enqueue(request, (body, error) ->
		{
			if (error != null)
			{
				cb.done(null, error);
				return;
			}
			try
			{
				JsonElement el = parser.parse(body);
				cb.done(el.isJsonArray() ? el.getAsJsonArray() : new JsonArray(), null);
			}
			catch (RuntimeException ex)
			{
				cb.done(null, new IOException("Discord sent something that is not JSON"));
			}
		});
	}

	/** Turns Discord members into roster rows, honouring the include-role filter. */
	public List<RosterMember> toRoster(List<JsonObject> members, Map<String, String> roleNames)
	{
		List<String> wanted = splitList(includeRoles);
		List<RosterMember> out = new ArrayList<>();
		for (JsonObject member : members)
		{
			JsonObject user = member.has("user") && member.get("user").isJsonObject()
				? member.getAsJsonObject("user") : null;
			if (user == null)
			{
				continue;
			}
			if (skipBots && user.has("bot") && !user.get("bot").isJsonNull() && user.get("bot").getAsBoolean())
			{
				continue;
			}

			// a server nickname is usually the OSRS name; fall back to the account name
			String name = "";
			if (member.has("nick") && !member.get("nick").isJsonNull())
			{
				name = member.get("nick").getAsString();
			}
			else if (user.has("global_name") && !user.get("global_name").isJsonNull())
			{
				name = user.get("global_name").getAsString();
			}
			else if (user.has("username") && !user.get("username").isJsonNull())
			{
				name = user.get("username").getAsString();
			}
			if (name.trim().isEmpty())
			{
				continue;
			}

			List<String> roles = new ArrayList<>();
			if (member.has("roles") && member.get("roles").isJsonArray())
			{
				for (JsonElement r : member.getAsJsonArray("roles"))
				{
					String id = r.getAsString();
					roles.add(roleNames.containsKey(id) ? roleNames.get(id) : id);
				}
			}

			if (!wanted.isEmpty() && !hasAny(roles, wanted))
			{
				continue;
			}

			String joined = "";
			if (member.has("joined_at") && !member.get("joined_at").isJsonNull())
			{
				String iso = member.get("joined_at").getAsString();
				joined = iso.length() >= 10 ? iso.substring(0, 10) : iso;
			}

			String key = RosterMember.key(name);
			out.add(new RosterMember(key, name.trim(), highestWanted(roles, wanted), "", joined, 0L, false,
				String.join(", ", roles), "", false));
		}
		return out;
	}

	private static boolean hasAny(List<String> roles, List<String> wanted)
	{
		for (String w : wanted)
		{
			for (String r : roles)
			{
				if (r.equalsIgnoreCase(w))
				{
					return true;
				}
			}
		}
		return false;
	}

	private static String highestWanted(List<String> roles, List<String> wanted)
	{
		if (wanted.isEmpty())
		{
			return roles.isEmpty() ? "" : roles.get(0);
		}
		for (String w : wanted)
		{
			for (String r : roles)
			{
				if (r.equalsIgnoreCase(w))
				{
					return r;
				}
			}
		}
		return "";
	}

	private static List<String> splitList(String csv)
	{
		List<String> out = new ArrayList<>();
		if (csv == null)
		{
			return out;
		}
		for (String s : csv.split(","))
		{
			if (!s.trim().isEmpty())
			{
				out.add(s.trim());
			}
		}
		return out;
	}

	// ------------------------------------------------------------ plumbing

	private interface BodyCallback
	{
		void done(String body, Throwable error);
	}

	private void enqueue(Request request, BodyCallback cb)
	{
		httpClient.newCall(request).enqueue(new okhttp3.Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("request failed: {}", request.url(), e);
				cb.done(null, e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (ResponseBody body = response.body())
				{
					int code = response.code();
					if (code == 401)
					{
						cb.done(null, new IOException("rejected (401) - check the token"));
						return;
					}
					if (code == 403)
					{
						cb.done(null, new IOException(
							"forbidden (403) - the bot is not in that server, or the Server Members intent is off"));
						return;
					}
					if (code == 404)
					{
						cb.done(null, new IOException("not found (404) - check the server id / URL"));
						return;
					}
					if (code == 429)
					{
						cb.done(null, new IOException("rate limited (429) - try again in a minute"));
						return;
					}
					if (!response.isSuccessful() || body == null)
					{
						cb.done(null, new IOException("server answered HTTP " + code));
						return;
					}
					cb.done(body.string(), null);
				}
				catch (IOException ex)
				{
					cb.done(null, ex);
				}
			}
		});
	}

	/** The exact steps shown in the panel's "How to link Discord" dialog. */
	public static String instructions()
	{
		return "Discord mode A - bot token (reads the whole server)\n"
			+ "1. discord.com/developers/applications -> New Application -> Bot.\n"
			+ "2. On the Bot page enable 'Server Members Intent'.\n"
			+ "3. Invite it with the 'bot' scope (no permissions needed) to your server.\n"
			+ "4. Paste the bot token and the server id into CC Sight's settings.\n"
			+ "   (server id: right-click the server -> Copy Server ID, Developer Mode on)\n"
			+ "5. Press Sync on the Roster tab.\n\n"
			+ "Discord mode B - any JSON URL (no bot token shared)\n"
			+ "Set 'Roster sync URL' instead to an https link returning\n"
			+ "{ \"members\": [ { \"name\": \"...\", \"rank\": \"...\" } ] }\n"
			+ "- a GitHub raw file your own bot rewrites, or a small script of your own.\n\n"
			+ "Only members holding one of the roles in 'Discord roles to import' are\n"
			+ "imported, so 'Clan Member', 'Trial', 'Guest CC' etc. become roster ranks.";
	}
}
