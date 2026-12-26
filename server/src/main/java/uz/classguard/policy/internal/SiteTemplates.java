package uz.classguard.policy.internal;

import java.util.List;
import java.util.Optional;

/**
 * Ready-made starting lists for website rule sets (POL-01 "policy authoring and templates", web filtering map 8.7 to
 * 8.10). A template only fills the draft of a new rule set in mode {@code block}; the administrator edits it like any
 * other draft, and nothing changes on a computer before it is published and assigned. The lists name the large, well
 * known sites of each kind and are a starting point, not category filtering (WEB-04, R2, needs a data supplier). Every
 * domain covers its subdomains ({@link SiteEntries}).
 */
public final class SiteTemplates {

    /** One template; {@code domains} are already in the normalized form of {@link SiteEntries#domain}. */
    public record Template(String id, String name, String description, List<String> domains) {
    }

    public static final List<Template> ALL = List.of(
            new Template("social", "Social networks",
                    "Social networks and short-video feeds.",
                    List.of("facebook.com", "fb.com", "fbcdn.net", "instagram.com", "cdninstagram.com", "tiktok.com",
                            "tiktokcdn.com", "twitter.com", "x.com", "twimg.com", "threads.net", "snapchat.com",
                            "pinterest.com", "reddit.com", "redd.it", "vk.com", "vk.me", "userapi.com", "ok.ru",
                            "tumblr.com", "likee.video", "triller.co", "bsky.app")),
            new Template("messengers", "Messengers",
                    "Chat programs in the browser.",
                    List.of("telegram.org", "t.me", "whatsapp.com",
                            "discord.com", "discord.gg", "discordapp.com", "messenger.com", "viber.com",
                            "imo.im")),
            new Template("games", "Games",
                    "Online games, game stores and game streaming.",
                    List.of("roblox.com", "rbxcdn.com", "minecraft.net", "steampowered.com", "steamcommunity.com",
                            "epicgames.com", "fortnite.com", "battle.net", "blizzard.com", "ea.com", "garena.com",
                            "pubg.com", "supercell.com", "miniclip.com", "poki.com", "crazygames.com", "y8.com",
                            "friv.com", "kizi.com", "agame.com", "addictinggames.com", "armorgames.com", "kongregate.com",
                            "itch.io", "gamejolt.com", "silvergames.com", "twitch.tv", "kick.com", "wargaming.net",
                            "worldoftanks.com")),
            new Template("video", "Video and films",
                    "Video sharing and film sites. YouTube is often needed in lessons: remove it from the list"
                            + " where teachers use it.",
                    List.of("youtube.com", "youtu.be", "ytimg.com", "googlevideo.com", "vimeo.com", "dailymotion.com",
                            "rutube.ru", "netflix.com", "kinopoisk.ru", "ivi.ru", "okko.tv",
                            "mover.uz", "itv.uz")),
            new Template("gambling", "Gambling and betting",
                    "Betting, casino and poker sites.",
                    List.of("1xbet.com", "melbet.com", "mostbet.com", "betwinner.com", "parimatch.com", "pin-up.com",
                            "fonbet.ru", "leonbets.com", "bet365.com", "betway.com", "williamhill.com", "pinnacle.com",
                            "pokerstars.com", "888casino.com", "888poker.com", "stake.com", "ggbet.com", "vulkan.casino",
                            "linebet.com", "22bet.com")),
            new Template("adult", "Adult content",
                    "The largest adult sites. No list is complete: combine it with an allow-only rule set where"
                            + " pupils must not browse freely.",
                    List.of("pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com", "youporn.com",
                            "tube8.com", "spankbang.com", "eporner.com", "onlyfans.com", "chaturbate.com",
                            "stripchat.com", "bongacams.com", "livejasmin.com", "cam4.com", "brazzers.com",
                            "rule34.xxx", "e-hentai.org", "nhentai.net")));

    private SiteTemplates() {
    }

    public static Optional<Template> find(String id) {
        return ALL.stream().filter(t -> t.id().equals(id)).findFirst();
    }
}
