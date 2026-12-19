package nickdeathban;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class NickDeathban extends JavaPlugin implements Listener {
    static final LegacyComponentSerializer LS = LegacyComponentSerializer.legacyAmpersand();
    final Map<UUID, String> nicks = new ConcurrentHashMap<>();
    final Set<UUID> bypass = ConcurrentHashMap.newKeySet();
    final Map<UUID, String> known = new ConcurrentHashMap<>();
    final Set<String> knownLower = ConcurrentHashMap.newKeySet();
    final Set<String> usedLower = ConcurrentHashMap.newKeySet();
    final Object io = new Object();
    File dataFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection s = y.getConfigurationSection("nicks");
        if (s != null) for (String k : s.getKeys(false)) {
            try {
                String v = s.getString(k);
                if (v != null) { nicks.put(UUID.fromString(k), v); usedLower.add(v.toLowerCase(Locale.ROOT)); }
            } catch (IllegalArgumentException ignored) { }
        }
        for (String b : y.getStringList("bypass")) {
            try { bypass.add(UUID.fromString(b)); } catch (IllegalArgumentException ignored) { }
        }
        for (String u : y.getStringList("used")) usedLower.add(u.toLowerCase(Locale.ROOT));
        for (OfflinePlayer o : Bukkit.getOfflinePlayers()) if (o.getName() != null) addKnown(o.getUniqueId(), o.getName());
        Bukkit.getPluginManager().registerEvents(this, this);
        NickCommand nc = new NickCommand(this);
        getCommand("nick").setExecutor(nc);
        getCommand("nick").setTabCompleter(nc);
        DeathbanCommand dc = new DeathbanCommand(this);
        getCommand("deathban").setExecutor(dc);
        getCommand("deathban").setTabCompleter(dc);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) new Papi(this).register();
        for (Player p : Bukkit.getOnlinePlayers()) if (!isBot(p) && nicks.containsKey(p.getUniqueId())) apply(p);
    }

    @Override
    public void onDisable() {
        if (!Bukkit.isStopping()) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (isBot(p) || !nicks.containsKey(p.getUniqueId())) continue;
                setProfileName(p, realName(p));
                p.displayName(null);
                p.customName(null);
                p.playerListName(null);
            }
        }
        save(false);
    }

    static boolean isBot(Player p) { return p.hasMetadata("NPC") || Bukkit.getPlayer(p.getUniqueId()) == null; }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static BanList profileBans() { return Bukkit.getBanList(BanList.Type.PROFILE); }

    static String targetName(Object t) {
        return t instanceof org.bukkit.profile.PlayerProfile pp ? pp.getName() : null;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void addBan(Object profile, Duration d) {
        profileBans().addBan(profile, raw("ban-reason"), d, "NickDeathban");
    }

    void addKnown(UUID u, String n) { known.put(u, n); knownLower.add(n.toLowerCase(Locale.ROOT)); }

    String realName(Player p) { return known.getOrDefault(p.getUniqueId(), p.getName()); }

    Player findPlayer(String name) {
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (isBot(o)) continue;
            if (o.getName().equalsIgnoreCase(name) || realName(o).equalsIgnoreCase(name) || name.equalsIgnoreCase(nicks.get(o.getUniqueId()))) return o;
        }
        return null;
    }

    void save(boolean async) {
        Map<UUID, String> n = new HashMap<>(nicks);
        List<String> b = bypass.stream().map(UUID::toString).toList();
        List<String> used = new ArrayList<>(usedLower);
        Runnable r = () -> {
            YamlConfiguration y = new YamlConfiguration();
            n.forEach((k, v) -> y.set("nicks." + k, v));
            y.set("bypass", b);
            y.set("used", used);
            synchronized (io) {
                try { getDataFolder().mkdirs(); y.save(dataFile); } catch (IOException e) { getLogger().warning("data.yml: " + e.getMessage()); }
            }
        };
        if (async) Bukkit.getScheduler().runTaskAsynchronously(this, r); else r.run();
    }

    String raw(String key, String... kv) {
        String s = getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace(kv[i], kv[i + 1]);
        return s;
    }

    Component comp(String key, String... kv) { return LS.deserialize(raw(key, kv)); }

    void say(CommandSender s, String key, String... kv) { s.sendMessage(LS.deserialize(raw("prefix") + raw(key, kv))); }

    void setProfileName(Player p, String target) {
        try {
            if (target.equals(p.getPlayerProfile().getName())) return;
            var np = Bukkit.createProfile(p.getUniqueId(), target);
            np.setProperties(p.getPlayerProfile().getProperties());
            p.setPlayerProfile(np);
        } catch (Exception e) {
            getLogger().warning("Nametag update failed: " + e.getMessage());
        }
    }

    void apply(Player p) {
        String n = nicks.get(p.getUniqueId());
        setProfileName(p, n != null ? n : realName(p));
        Component c = n == null ? null : Component.text(n);
        p.displayName(c);
        p.customName(c);
        p.playerListName(c);
    }

    void refreshLater(Player p) {
        if (!nicks.containsKey(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) apply(p); }, 1L);
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) apply(p); }, 20L);
    }

    void setNick(Player p, String name) {
        if (name == null) nicks.remove(p.getUniqueId());
        else { nicks.put(p.getUniqueId(), name); usedLower.add(name.toLowerCase(Locale.ROOT)); }
        apply(p);
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) apply(p); }, 2L);
        save(true);
    }

    boolean taken(String name, Player self) {
        String l = name.toLowerCase(Locale.ROOT);
        if (l.equalsIgnoreCase(realName(self))) return false;
        if (knownLower.contains(l)) return true;
        for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().equalsIgnoreCase(name) && !o.equals(self)) return true;
        for (Map.Entry<UUID, String> e : nicks.entrySet())
            if (e.getValue().equalsIgnoreCase(name) && !e.getKey().equals(self.getUniqueId())) return true;
        return false;
    }

    UUID resolve(String name) {
        Player p = findPlayer(name);
        if (p != null) return p.getUniqueId();
        for (Map.Entry<UUID, String> e : known.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(name);
        if (o != null) return o.getUniqueId();
        try { return UUID.fromString(name); } catch (IllegalArgumentException e) { return null; }
    }

    List<String> match(String prefix, Collection<String> options) {
        String l = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(l)) out.add(o);
        Collections.sort(out);
        return out;
    }

    static long parse(String s) {
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        long m = 1;
        char c = s.charAt(s.length() - 1);
        if (!Character.isDigit(c)) {
            switch (c) {
                case 's' -> m = 1;
                case 'm' -> m = 60;
                case 'h' -> m = 3600;
                case 'd' -> m = 86400;
                default -> { return -1; }
            }
            s = s.substring(0, s.length() - 1);
        }
        try {
            long v = Long.parseLong(s);
            return v > 0 && v <= 1_000_000_000L ? v * m : -1;
        } catch (NumberFormatException e) { return -1; }
    }

    static String fmt(long t) {
        long d = t / 86400, h = t % 86400 / 3600, m = t % 3600 / 60, s = t % 60;
        StringBuilder b = new StringBuilder();
        if (d > 0) b.append(d).append("d ");
        if (h > 0) b.append(h).append("h ");
        if (m > 0) b.append(m).append("m ");
        if (s > 0 || b.isEmpty()) b.append(s).append("s");
        return b.toString().trim();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (isBot(p)) return;
        addKnown(p.getUniqueId(), p.getName());
        refreshLater(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        if (!getConfig().getBoolean("deathban.enabled")) return;
        Player p = e.getPlayer();
        if (isBot(p)) {
            String name = p.getName();
            Bukkit.broadcast(comp("leave-message", "%player%", name));
            String cmd = getConfig().getString("vexbot.remove-command", "");
            if (!cmd.isBlank())
                Bukkit.getScheduler().runTaskLater(this, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%bot%", name)), 1L);
            return;
        }
        Bukkit.broadcast(comp("leave-message", "%player%", nicks.getOrDefault(p.getUniqueId(), p.getName())));
        if (p.hasPermission("nickdeathban.deathban.bypass") || bypass.contains(p.getUniqueId())) return;
        long parsed = parse(getConfig().getString("deathban.duration", "1d"));
        final long secs = parsed < 0 ? 86400 : parsed;
        addBan(Bukkit.createProfile(p.getUniqueId(), realName(p)), Duration.ofSeconds(secs));
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline()) p.kick(comp("kick-message", "%time%", fmt(secs))); });
    }
}
