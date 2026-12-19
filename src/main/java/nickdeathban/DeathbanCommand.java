package nickdeathban;

import java.util.*;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.ban.ProfileBanList;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.ban.BanListType;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class DeathbanCommand implements TabExecutor {
    private final NickDeathban pl;

    DeathbanCommand(NickDeathban pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!s.hasPermission("nickdeathban.deathban.admin")) { pl.say(s, "no-permission"); return true; }
        if (a.length == 0) { pl.say(s, "usage"); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "enable", "disable" -> {
                boolean en = a[0].equalsIgnoreCase("enable");
                pl.getConfig().set("deathban.enabled", en);
                pl.saveConfig();
                pl.say(s, en ? "deathban-enabled" : "deathban-disabled");
            }
            case "time" -> {
                long t = a.length > 1 ? NickDeathban.parse(a[1]) : -1;
                if (t < 0) { pl.say(s, "time-invalid"); return true; }
                pl.getConfig().set("deathban.duration", a[1].toLowerCase(Locale.ROOT));
                pl.saveConfig();
                pl.say(s, "time-set", "%time%", NickDeathban.fmt(t));
            }
            case "status" -> {
                long t = NickDeathban.parse(pl.getConfig().getString("deathban.duration", "1d"));
                String state = pl.raw(pl.getConfig().getBoolean("deathban.enabled") ? "state-on" : "state-off");
                pl.say(s, "status", "%state%", state, "%time%", NickDeathban.fmt(t < 0 ? 86400 : t), "%count%", String.valueOf(pl.bypass.size()));
            }
            case "unban" -> {
                if (a.length < 2) { pl.say(s, "usage"); return true; }
                if (unban(a[1])) pl.say(s, "unbanned", "%player%", a[1]); else pl.say(s, "not-banned", "%player%", a[1]);
            }
            case "bypass" -> bypass(s, a);
            default -> pl.say(s, "usage");
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean unban(String name) {
        boolean done = false;
        ProfileBanList bans = Bukkit.getBanList(BanListType.PROFILE);
        for (BanEntry<PlayerProfile> en : new ArrayList<>((Set<BanEntry<PlayerProfile>>) (Set<?>) bans.getEntries())) {
            String n = en.getBanTarget().getName();
            if (n != null && n.equalsIgnoreCase(name)) { bans.pardon(en.getBanTarget()); done = true; }
        }
        if (!done) {
            UUID u = pl.resolve(name);
            if (u != null && bans.isBanned(Bukkit.createProfile(u, name))) { bans.pardon(Bukkit.createProfile(u, name)); done = true; }
        }
        return pardonName(name) || done;
    }

    @SuppressWarnings({"deprecation", "unchecked", "rawtypes"})
    private boolean pardonName(String name) {
        try {
            BanList list = Bukkit.getBanList(BanList.Type.NAME);
            if (list.isBanned(name)) { list.pardon(name); return true; }
        } catch (Throwable ignored) { }
        return false;
    }

    private List<String> bypassNames() {
        List<String> out = new ArrayList<>();
        for (UUID u : pl.bypass) out.add(pl.known.getOrDefault(u, u.toString()));
        Collections.sort(out);
        return out;
    }

    private void bypass(CommandSender s, String[] a) {
        if (a.length < 2) { pl.say(s, "usage"); return; }
        String sub = a[1].toLowerCase(Locale.ROOT);
        if (sub.equals("list")) {
            List<String> n = bypassNames();
            pl.say(s, "bypass-list", "%list%", n.isEmpty() ? "-" : String.join(", ", n));
            return;
        }
        if (a.length < 3 || !(sub.equals("add") || sub.equals("remove"))) { pl.say(s, "usage"); return; }
        UUID u = pl.resolve(a[2]);
        if (u == null) { pl.say(s, "unknown-player", "%player%", a[2]); return; }
        String nm = pl.known.getOrDefault(u, a[2]);
        if (sub.equals("add")) {
            if (pl.bypass.add(u)) { pl.save(true); pl.say(s, "bypass-added", "%player%", nm); }
            else pl.say(s, "bypass-already", "%player%", nm);
        } else {
            if (pl.bypass.remove(u)) { pl.save(true); pl.say(s, "bypass-removed", "%player%", nm); }
            else pl.say(s, "bypass-not", "%player%", nm);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (!s.hasPermission("nickdeathban.deathban.admin")) return List.of();
        if (a.length == 1) return pl.match(a[0], List.of("enable", "disable", "time", "status", "unban", "bypass"));
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (a.length == 2) {
            switch (sub) {
                case "time": return pl.match(a[1], List.of("30s", "15m", "2h", "1d"));
                case "bypass": return pl.match(a[1], List.of("add", "remove", "list"));
                case "unban": {
                    List<String> names = new ArrayList<>();
                    ProfileBanList bans = Bukkit.getBanList(BanListType.PROFILE);
                    for (BanEntry<PlayerProfile> en : (Set<BanEntry<PlayerProfile>>) (Set<?>) bans.getEntries()) {
                        String n = en.getBanTarget().getName();
                        if (n != null) names.add(n);
                    }
                    return pl.match(a[1], names);
                }
                default: return List.of();
            }
        }
        if (a.length == 3 && sub.equals("bypass")) {
            if (a[1].equalsIgnoreCase("add")) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) if (!NickDeathban.isBot(p)) names.add(p.getName());
                return pl.match(a[2], names);
            }
            if (a[1].equalsIgnoreCase("remove")) return pl.match(a[2], bypassNames());
        }
        return List.of();
    }
}
