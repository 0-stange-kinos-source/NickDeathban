package nickdeathban;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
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
        if (!(s instanceof Player p)) { pl.say(s, "player-only"); return true; }
        if (a.length != 1) { pl.say(s, "nick-usage"); return true; }
        String n = a[0];
        if (n.equalsIgnoreCase("random")) {
            if (!p.hasPermission("nickdeathban.nick.random")) { pl.say(s, "no-permission"); return true; }
            random(p);
        } else if (n.equalsIgnoreCase("off") || n.equalsIgnoreCase("reset")) {
            pl.setNick(p, null);
            pl.say(s, "nick-reset");
        } else if (!n.matches("[A-Za-z0-9_]{3,16}")) {
            pl.say(s, "nick-invalid");
        } else if (pl.taken(n, p)) {
            pl.say(s, "nick-taken");
        } else {
            pl.setNick(p, n);
            pl.say(s, "nick-set", "%nick%", n);
        }
        return true;
    }

    private void random(Player p) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 1000; i++) {
            String cand = gen(r);
            if (cand.length() < 3 || pl.usedLower.contains(cand.toLowerCase(Locale.ROOT)) || pl.taken(cand, p)) continue;
            pl.setNick(p, cand);
            pl.say(p, "nick-set", "%nick%", cand);
            return;
        }
        pl.say(p, "nick-none");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length != 1) return List.of();
        List<String> o = new ArrayList<>(List.of("off", "reset"));
        if (s.hasPermission("nickdeathban.nick.random")) o.add("random");
        return pl.match(a[0], o);
    }
}
