package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A video link: a YouTube video or Short, a TikTok video or an Instagram Reel, read from the address a
 * member pastes. Only the video's own number is kept and the address is written back in one form ({@link #url()}),
 * so nothing else the member typed (tracking parameters, other paths) is stored or shown. The page plays it in a
 * frame of that site ({@link #embedUrl()}, allowed by the page's frame policy) and links to the address. TikTok's phone
 * app shares a short address without the video's number ({@link #shortAddress}); {@code TiktokShortLinks} finds the
 * video behind it.
 *
 * @param site     where the video is
 * @param id       the video's number on that site
 * @param owner    the TikTok account in its address (empty where a shared address leaves it out), else null
 * @param vertical a tall video (Shorts, TikTok, Reels) rather than a wide one
 */
public record VideoLink(Site site, String id, String owner, boolean vertical) {

    /** The sites a comment may link to, with the name shown on the link to the video. */
    public enum Site {
        YOUTUBE("유튜브", "youtube.com", "youtu.be"), TIKTOK("틱톡", "tiktok.com"), INSTAGRAM("인스타그램", "instagram.com");

        private final String label;
        private final List<String> hosts;

        Site(String label, String... hosts) {
            this.label = label;
            this.hosts = List.of(hosts);
        }

        public String label() {
            return label;
        }

        /** The hosts of every site, subdomains left out. */
        public static List<String> allHosts() {
            return Arrays.stream(values()).flatMap(site -> site.hosts.stream()).toList();
        }
    }

    /** The longest address taken (the column's size). */
    public static final int MAX_LENGTH = 300;

    /** A YouTube video's id and a TikTok video's number, whole; the web editor (editor.js) lets the same through. */
    public static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    public static final Pattern TIKTOK_ID = Pattern.compile("\\d{1,25}");
    private static final Pattern TIKTOK_PATH = Pattern.compile("/@([A-Za-z0-9._]{0,40})/video/(\\d{1,25})/?");
    private static final Pattern TIKTOK_SHORT_PATH = Pattern.compile("/([A-Za-z0-9]{5,20})/?");
    private static final Pattern TIKTOK_T_PATH = Pattern.compile("/t/([A-Za-z0-9]{5,20})/?");
    private static final Pattern INSTAGRAM_PATH = Pattern.compile("/(?:[A-Za-z0-9._]{1,40}/)?(?:reel|reels|p)/([A-Za-z0-9_-]{5,40})/?");
    private static final Pattern YOUTUBE_PATH = Pattern.compile("/(shorts|live|embed)/([A-Za-z0-9_-]{11})/?");

    /** The video at this address, or empty when it is not one of these sites' videos. */
    public static Optional<VideoLink> parse(String address) {
        return webAddress(address).flatMap(VideoLink::parse);
    }

    private static Optional<VideoLink> parse(URI uri) {
        var host = uri.getHost().toLowerCase(Locale.ROOT);
        var path = uri.getPath() == null ? "" : uri.getPath();
        return switch (host) {
            case "youtube.com", "www.youtube.com", "m.youtube.com" -> youtube(path, uri.getRawQuery());
            case "youtu.be" -> matched(YOUTUBE_ID, path.replaceFirst("^/", "").replaceFirst("/$", ""))
                    .map(id -> new VideoLink(Site.YOUTUBE, id, null, false));
            case "tiktok.com", "www.tiktok.com", "m.tiktok.com" -> tiktok(path);
            case "instagram.com", "www.instagram.com" -> group(INSTAGRAM_PATH, path)
                    .map(id -> new VideoLink(Site.INSTAGRAM, id, null, true));
            default -> Optional.empty();
        };
    }

    /**
     * The short address TikTok's phone app shares ({@code vt.tiktok.com/<code>}, {@code vm.tiktok.com/<code>},
     * {@code www.tiktok.com/t/<code>}), written anew from its host and code; empty when the address is not one.
     */
    public static Optional<URI> shortAddress(String address) {
        return webAddress(address).flatMap(uri -> {
            var host = uri.getHost().toLowerCase(Locale.ROOT);
            var path = uri.getPath() == null ? "" : uri.getPath();
            return switch (host) {
                case "vm.tiktok.com", "vt.tiktok.com" -> group(TIKTOK_SHORT_PATH, path)
                        .map(code -> URI.create("https://" + host + "/" + code + "/"));
                case "tiktok.com", "www.tiktok.com", "m.tiktok.com" -> group(TIKTOK_T_PATH, path)
                        .map(code -> URI.create("https://www.tiktok.com/t/" + code + "/"));
                default -> Optional.empty();
            };
        });
    }

    private static Optional<URI> webAddress(String address) {
        if (address == null || address.isBlank() || address.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        try {
            var uri = new URI(address.strip());
            var scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return (scheme.equals("https") || scheme.equals("http")) && uri.getHost() != null && uri.getPort() == -1
                    && uri.getUserInfo() == null ? Optional.of(uri) : Optional.empty();
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** The video's address on its site, in one form (what is stored, and the link under the video). */
    @JsonProperty
    public String url() {
        return switch (site) {
            case YOUTUBE -> vertical ? "https://www.youtube.com/shorts/" + id : "https://www.youtube.com/watch?v=" + id;
            case TIKTOK -> "https://www.tiktok.com/@" + owner + "/video/" + id;
            case INSTAGRAM -> "https://www.instagram.com/reel/" + id + "/";
        };
    }

    /** The site's player for the video, shown in a frame (YouTube's privacy-enhanced address). */
    @JsonProperty
    public String embedUrl() {
        return switch (site) {
            case YOUTUBE -> youtubePlayer(id);
            case TIKTOK -> tiktokPlayer(id);
            case INSTAGRAM -> "https://www.instagram.com/reel/" + id + "/embed/";
        };
    }

    /** YouTube's privacy-enhanced player for a video id. */
    public static String youtubePlayer(String id) {
        return "https://www.youtube-nocookie.com/embed/" + id;
    }

    /** TikTok's player for a video number. The video repeats: at its end the player would cover it with "watch on TikTok". */
    public static String tiktokPlayer(String id) {
        return "https://www.tiktok.com/player/v1/" + id + "?loop=1";
    }

    /** "유튜브에서 보기" and the like, on the link under the video. */
    @JsonProperty
    public String linkText() {
        return site.label() + "에서 보기";
    }

    private static Optional<VideoLink> youtube(String path, String query) {
        var short_ = YOUTUBE_PATH.matcher(path);
        if (short_.matches()) {
            return Optional.of(new VideoLink(Site.YOUTUBE, short_.group(2), null, short_.group(1).equals("shorts")));
        }
        if ((path.equals("/watch") || path.equals("/watch/")) && query != null) {
            for (var pair : query.split("&")) {
                if (pair.startsWith("v=")) {
                    return matched(YOUTUBE_ID, pair.substring(2)).map(id -> new VideoLink(Site.YOUTUBE, id, null, false));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<VideoLink> tiktok(String path) {
        var matcher = TIKTOK_PATH.matcher(path);
        return matcher.matches() ? Optional.of(new VideoLink(Site.TIKTOK, matcher.group(2), matcher.group(1), true))
                : Optional.empty();
    }

    private static Optional<String> matched(Pattern pattern, String text) {
        return pattern.matcher(text).matches() ? Optional.of(text) : Optional.empty();
    }

    private static Optional<String> group(Pattern pattern, String text) {
        var matcher = pattern.matcher(text);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }
}
