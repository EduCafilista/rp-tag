package com.example.discg;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Links do Spotify. O áudio do Spotify tem DRM e não pode ser baixado; então o DiscG lê
 * só o nome da música e do artista (oEmbed público + título da página) e procura a mesma
 * música no YouTube com o yt-dlp ("ytsearch1:artista - música").
 */
public final class DiscGSpotify {
	public record Track(String id, String title, String artist) {
		/** Busca usada no yt-dlp. */
		public String searchQuery() {
			String q = (artist.isBlank() ? "" : artist + " - ") + title;
			return "ytsearch1:" + q + " audio";
		}

		public String display() {
			return DiscGData.displayTitle(title, artist);
		}
	}

	private static final Pattern TRACK_ID = Pattern.compile("(?:track[/:])([A-Za-z0-9]{22})");
	private static final Pattern PAGE_TITLE = Pattern.compile("<title>(.*?)</title>", Pattern.DOTALL);
	private static final Pattern BY_ARTIST = Pattern.compile("(?:song and lyrics by|song by|música e letra de|canción y letra de)\\s+(.+?)\\s*\\|\\s*Spotify",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern[] EMBED_ARTIST = {
		Pattern.compile("\"artists\"\\s*:\\s*\\[\\s*\\{[^}]*?\"name\"\\s*:\\s*\"([^\"]+)\""),
		Pattern.compile("\"subtitle\"\\s*:\\s*\"([^\"]+)\""),
		Pattern.compile("open\\.spotify\\.com/artist/[A-Za-z0-9]{22}[^\"]*\"[^>]*>(?:<[^>]+>)*([^<]+)<")
	};
	private static final Pattern OG_DESCRIPTION = Pattern.compile("<meta[^>]+property=\"og:description\"[^>]+content=\"([^\"]*)\"");

	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.ALWAYS)
		.connectTimeout(Duration.ofSeconds(15))
		.build();

	private DiscGSpotify() {
	}

	/** open.spotify.com/..., spotify.link/... ou spotify:track:... */
	public static boolean isSpotify(String url) {
		String u = url.strip().toLowerCase(Locale.ROOT);
		if (u.startsWith("spotify:")) {
			return true;
		}
		try {
			String host = URI.create(url.strip()).getHost();
			host = host == null ? "" : host.toLowerCase(Locale.ROOT);
			return host.equals("open.spotify.com") || host.equals("spotify.link") || host.endsWith(".spotify.link")
				|| host.equals("spotify.app.link");
		} catch (Exception e) {
			return false;
		}
	}

	/** Só músicas: playlist, álbum, artista e podcast não são aceitos. */
	public static boolean looksLikeTrack(String url) {
		String u = url.toLowerCase(Locale.ROOT);
		return u.contains("track") || u.contains("spotify.link") || u.contains("spotify.app.link");
	}

	public static Track resolve(String url) throws IOException, InterruptedException {
		String id = trackId(url.strip());
		if (id == null) {
			// link curto (spotify.link): segue o redirecionamento até o link completo
			HttpResponse<Void> r = HTTP.send(request(url.strip()), HttpResponse.BodyHandlers.discarding());
			id = trackId(r.uri().toString());
		}
		if (id == null) {
			throw new IOException("o link do Spotify não é de uma música (track)");
		}
		String canonical = "https://open.spotify.com/track/" + id;

		String title = "";
		HttpResponse<String> oembed = HTTP.send(
			request("https://open.spotify.com/oembed?url=" + URLEncoder.encode(canonical, StandardCharsets.UTF_8)),
			HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (oembed.statusCode() == 200) {
			JsonObject json = JsonParser.parseString(oembed.body()).getAsJsonObject();
			if (json.has("title")) {
				title = json.get("title").getAsString().strip();
			}
		}

		String artist = "";
		HttpResponse<String> page = HTTP.send(request(canonical), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (page.statusCode() == 200) {
			String html = page.body();
			Matcher t = PAGE_TITLE.matcher(html);
			if (t.find()) {
				String pageTitle = unescape(t.group(1)).strip();
				Matcher by = BY_ARTIST.matcher(pageTitle);
				if (by.find()) {
					artist = by.group(1).strip();
				}
				if (title.isBlank()) {
					int dash = pageTitle.indexOf(" - ");
					title = dash > 0 ? pageTitle.substring(0, dash).strip() : pageTitle.replace("| Spotify", "").strip();
				}
			}
			if (artist.isBlank()) {
				Matcher og = OG_DESCRIPTION.matcher(html);
				if (og.find()) {
					String[] parts = unescape(og.group(1)).split("\\s+·\\s+");
					if (parts.length >= 2) {
						artist = parts[0].strip();
					}
				}
			}
		}
		if (artist.isBlank()) {
			// Página do player embutido: o artista aparece no JSON da página ou no link /artist/
			HttpResponse<String> embed = HTTP.send(request("https://open.spotify.com/embed/track/" + id),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (embed.statusCode() == 200) {
				for (Pattern p : EMBED_ARTIST) {
					Matcher m = p.matcher(embed.body());
					if (m.find()) {
						artist = unescape(m.group(1)).strip();
						break;
					}
				}
			}
		}
		if (title.isBlank()) {
			throw new IOException("não consegui ler o nome da música no Spotify");
		}
		DiscG.LOGGER.info("DiscG: Spotify {} -> \"{}\" de \"{}\"", id, title, artist.isBlank() ? "?" : artist);
		return new Track(id, title, artist);
	}

	private static String trackId(String url) {
		Matcher m = TRACK_ID.matcher(url);
		return m.find() ? m.group(1) : null;
	}

	private static HttpRequest request(String url) {
		return HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(20))
			.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36")
			.header("Accept-Language", "en-US,en;q=0.8")
			.GET()
			.build();
	}

	private static String unescape(String s) {
		return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'")
			.replace("&lt;", "<").replace("&gt;", ">");
	}
}
