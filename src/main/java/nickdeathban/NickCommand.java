package nickdeathban;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class NickCommand implements TabExecutor {
    static final String[] POOL = {
        "Notch", "jeb_", "Dinnerbone", "Grumm", "Searge", "C418", "Dream", "Technoblade", "GeorgeNotFound", "Sapnap",
        "TommyInnit", "Tubbo_", "Ph1LzA", "WilburSoot", "Ranboo", "Skeppy", "BadBoyHalo", "Antfrost", "Punz", "Quackity",
        "Fundy", "Eret", "Callahan", "Nihachu", "Awesamdude", "Jschlatt", "CaptainSparklez", "DanTDM", "Stampylonghead", "SSundee",
        "PopularMMOs", "Aphmau", "Grian", "MumboJumbo", "Etho", "Xisuma", "Iskall85", "BdoubleO100", "Docm77", "Pearlescent_Moon",
        "Smajor1995", "Vikkstar123", "Rendog", "ZombieCleo", "Bajan_Canadian"
    };
    private final NickDeathban pl;

    NickCommand(NickDeathban pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length < 1 || a.length > 2) { pl.say(s, "nick-usage"); return true; }
        Player target;
        if (a.length == 2) {
            target = Bukkit.getPlayerExact(a[1]);
            if (target == null) { pl.say(s, "unknown-player", "%player%", a[1]); return true; }
        } else {
            if (!(s instanceof Player p)) { pl.say(s, "player-only"); return true; }
            target = p;
        }
        String n = a[0];
        if (n.equalsIgnoreCase("off") || n.equalsIgnoreCase("reset")) {
            pl.setNick(target, null);
            pl.say(s, "nick-reset", "%player%", target.getName());
            if (!target.equals(s)) pl.say(target, "nick-reset");
        } else if (n.equalsIgnoreCase("random")) {
            if (!s.hasPermission("nickdeathban.nick.random")) { pl.say(s, "no-permission"); return true; }
            random(s, target);
        } else if (!n.matches("[A-Za-z0-9_]{3,16}")) {
            pl.say(s, "nick-invalid");
        } else if (pl.taken(n, target)) {
            pl.say(s, "nick-taken");
        } else {
            pl.setNick(target, n);
            pl.say(s, "nick-set", "%nick%", n, "%player%", target.getName());
            if (!target.equals(s)) pl.say(target, "nick-set", "%nick%", n);
        }
        return true;
    }

    private void random(CommandSender s, Player target) {
        Set<String> ex = new HashSet<>(pl.knownLower);
        for (Player o : Bukkit.getOnlinePlayers()) ex.add(o.getName().toLowerCase(Locale.ROOT));
        for (String v : pl.nicks.values()) ex.add(v.toLowerCase(Locale.ROOT));
        List<String> pool = new ArrayList<>(Arrays.asList(POOL));
        pool.removeIf(x -> ex.contains(x.toLowerCase(Locale.ROOT)));
        Collections.shuffle(pool);
        pl.say(s, "nick-searching");
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            String found = null;
            for (String cand : pool) {
                try { if (Bukkit.createProfile(cand).complete(false)) { found = cand; break; } } catch (Exception ignored) { }
            }
            String f = found;
            Bukkit.getScheduler().runTask(pl, () -> {
                if (!target.isOnline()) return;
                if (f == null) { pl.say(s, "nick-none"); return; }
                if (pl.taken(f, target)) { pl.say(s, "nick-taken"); return; }
                pl.setNick(target, f);
                pl.say(s, "nick-set", "%nick%", f, "%player%", target.getName());
                if (!target.equals(s)) pl.say(target, "nick-set", "%nick%", f);
            });
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) {
            List<String> o = new ArrayList<>(List.of("off", "reset"));
            if (s.hasPermission("nickdeathban.nick.random")) o.add("random");
            return pl.match(a[0], o);
        }
        if (a.length == 2) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            return pl.match(a[1], names);
        }
        return List.of();
    }
}
