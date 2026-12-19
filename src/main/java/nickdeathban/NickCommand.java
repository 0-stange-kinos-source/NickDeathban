package nickdeathban;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

final class NickCommand implements TabExecutor {
    static final String[] ADJ = {"Swift", "Dark", "Silent", "Brave", "Lucky", "Frost", "Crimson", "Wild", "Iron", "Mystic", "Shadow", "Golden", "Storm", "Cosmic", "Rapid", "Toxic", "Pixel", "Lunar", "Solar", "Rusty"};
    static final String[] NOUN = {"Wolf", "Fox", "Raven", "Knight", "Tiger", "Ghost", "Falcon", "Viper", "Golem", "Ranger", "Bear", "Hawk", "Panda", "Dragon", "Miner", "Archer", "Wizard", "Nomad", "Pirate", "Samurai"};
    static final String[] SYL = {"ka", "ro", "mi", "ta", "ve", "lu", "zo", "ni", "ra", "do", "fi", "su", "be", "xa", "li", "mo", "ge", "pu", "sa", "he", "jo", "ki", "wa", "ty", "no", "ze", "bo", "da", "vi", "ru"};
    private final NickDeathban pl;

    NickCommand(NickDeathban pl) { this.pl = pl; }

    static String gen(ThreadLocalRandom r) {
        String g;
        if (r.nextBoolean()) {
            g = ADJ[r.nextInt(ADJ.length)] + (r.nextBoolean() ? "_" : "") + NOUN[r.nextInt(NOUN.length)];
            if (r.nextBoolean()) g += r.nextInt(1, 100);
        } else {
            StringBuilder b = new StringBuilder();
            int n = r.nextInt(2, 5);
            for (int i = 0; i < n; i++) b.append(SYL[r.nextInt(SYL.length)]);
            b.setCharAt(0, Character.toUpperCase(b.charAt(0)));
            if (r.nextInt(3) == 0) b.append(r.nextInt(1, 100));
            g = b.toString();
        }
        return g.length() > 16 ? g.substring(0, 16) : g;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length < 1 || a.length > 2) { pl.say(s, "nick-usage"); return true; }
        Player t;
        if (a.length == 2) {
            if (!s.hasPermission("nickdeathban.nick.others")) { pl.say(s, "no-permission"); return true; }
            t = pl.findPlayer(a[1]);
            if (t == null) { pl.say(s, "player-not-found", "%player%", a[1]); return true; }
        } else if (s instanceof Player p) {
            t = p;
        } else {
            pl.say(s, "player-only");
            return true;
        }
        boolean other = !t.equals(s);
        String n = a[0];
        if (n.equalsIgnoreCase("random")) {
            if (!s.hasPermission("nickdeathban.nick.random")) { pl.say(s, "no-permission"); return true; }
            random(s, t, other);
        } else if (n.equalsIgnoreCase("off") || n.equalsIgnoreCase("reset")) {
            pl.setNick(t, null);
            pl.say(s, other ? "nick-reset-other" : "nick-reset", "%player%", pl.realName(t));
            if (other) pl.say(t, "nick-reset");
        } else if (!n.matches("[A-Za-z0-9_]{3,16}")) {
            pl.say(s, "nick-invalid");
        } else if (pl.taken(n, t)) {
            pl.say(s, "nick-taken");
        } else {
            set(s, t, n, other);
        }
        return true;
    }

    private void set(CommandSender s, Player t, String nick, boolean other) {
        pl.setNick(t, nick);
        pl.say(s, other ? "nick-set-other" : "nick-set", "%nick%", nick, "%player%", pl.realName(t));
        if (other) pl.say(t, "nick-set", "%nick%", nick);
    }

    private void random(CommandSender s, Player t, boolean other) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 1000; i++) {
            String cand = gen(r);
            if (cand.length() < 3 || pl.usedLower.contains(cand.toLowerCase(Locale.ROOT)) || pl.taken(cand, t)) continue;
            set(s, t, cand, other);
            return;
        }
        pl.say(s, "nick-none");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) {
            List<String> o = new ArrayList<>(List.of("off", "reset"));
            if (s.hasPermission("nickdeathban.nick.random")) o.add("random");
            return pl.match(a[0], o);
        }
        if (a.length == 2 && s.hasPermission("nickdeathban.nick.others")) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (!NickDeathban.isBot(p)) names.add(pl.realName(p));
            return pl.match(a[1], names);
        }
        return List.of();
    }
}
