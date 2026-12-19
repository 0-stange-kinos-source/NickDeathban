package nickdeathban;

import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.ban.BanListType;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.*;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class NickDeathban extends JavaPlugin implements Listener {
    static final LegacyComponentSerializer LS = LegacyComponentSerializer.legacyAmpersand();
    final Map<UUID, String> nicks = new ConcurrentHashMap<>(), realNames = new ConcurrentHashMap<>(), known = new ConcurrentHashMap<>();
    final Set<UUID> bypass = ConcurrentHashMap.newKeySet();
    final Set<String> knownLower = ConcurrentHashMap.newKeySet();
    final Object io = new Object();
    File dataFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        loadMap(y.getConfigurationSection("nicks"), nicks);
        loadMap(y.getConfigurationSection("realNames"), realNames);
        for (String b : y.getStringList("bypass")) try { bypass.add(UUID.fromString(b)); } catch (Exception ignored) {}
        for (OfflinePlayer o : Bukkit.getOfflinePlayers()) if (o.getName() != null) addKnown(o.getUniqueId(), o.getName());
        Bukkit.getPluginManager().registerEvents(this, this);
        NickCommand nc = new NickCommand(this);
        getCommand("nick").setExecutor(nc);
        getCommand("nick").setTabCompleter(nc);
        DeathbanCommand dc = new DeathbanCommand(this);
        getCommand("deathban").setExecutor(dc);
        getCommand("deathban").setTabCompleter(dc);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) new Papi(this).register();
    }

    private void loadMap(ConfigurationSection s, Map<UUID, String> t) {
        if (s != null) for (String k : s.getKeys(false)) try { String v = s.getString(k); if (v != null) t.put(UUID.fromString(k), v); } catch (Exception ignored) {}
    }

    @Override public void onDisable() { save(false); }
    static boolean isBot(Player p) { return p.hasMetadata("NPC") || Bukkit.getPlayer(p.getUniqueId()) == null; }
    void addKnown(UUID u, String n) { known.put(u, n); knownLower.add(n.toLowerCase(Locale.ROOT)); }

    void save(boolean async) {
        Map<UUID, String> n = new HashMap<>(nicks), rn = new HashMap<>(realNames);
        List<String> b = bypass.stream().map(UUID::toString).toList();
        Runnable r = () -> {
            YamlConfiguration y = new YamlConfiguration();
            n.forEach((k, v) -> y.set("nicks." + k, v));
            rn.forEach((k, v) -> y.set("realNames." + k, v));
            y.set("bypass", b);
            synchronized (io) { try { getDataFolder().mkdirs(); y.save(dataFile); } catch (IOException e) { getLogger().warning(e.getMessage()); } }
        };
        if (async) Bukkit.getScheduler().runTaskAsynchronously(this, r); else r.run();
    }

    String raw(String k, String... kv) {
        String s = getConfig().getString("messages." + k, k);
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace(kv[i], kv[i + 1]);
        return s;
    }

    Component comp(String k, String... kv) { return LS.deserialize(raw(k, kv)); }
    void say(CommandSender s, String k, String... kv) { s.sendMessage(LS.deserialize(raw("prefix") + raw(k, kv))); }

    void apply(Player p) {
        UUID u = p.getUniqueId();
        String real = realNames.computeIfAbsent(u, id -> p.getName()), n = nicks.get(u), target = n != null ? n : real;
        if (target != null && !p.getName().equals(target)) {
            PlayerProfile prof = Bukkit.createProfile(u, target);
            prof.setProperties(p.getPlayerProfile().getProperties());
            p.setPlayerProfile(prof);
            for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p)) {
                o.hidePlayer(this, p);
                Bukkit.getScheduler().runTaskLater(this, () -> { if (o.isOnline() && p.isOnline()) o.showPlayer(this, p); }, 2L);
            }
        }
        Component c = n == null ? null : Component.text(n);
        p.displayName(c); p.customName(c); p.playerListName(c);
    }

    void setNick(Player p, String name) {
        realNames.putIfAbsent(p.getUniqueId(), p.getName());
        if (name == null) nicks.remove(p.getUniqueId()); else nicks.put(p.getUniqueId(), name);
        apply(p); save(true);
    }

    boolean taken(String name, Player self) {
        String l = name.toLowerCase(Locale.ROOT);
        if (l.equalsIgnoreCase(realNames.getOrDefault(self.getUniqueId(), self.getName()))) return false;
        if (knownLower.contains(l)) return true;
        for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().equalsIgnoreCase(name) && !o.equals(self)) return true;
        return nicks.entrySet().stream().anyMatch(e -> e.getValue().equalsIgnoreCase(name) && !e.getKey().equals(self.getUniqueId()));
    }

    UUID resolve(String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p != null && !isBot(p)) return p.getUniqueId();
        for (var e : known.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(name);
        if (o != null) return o.getUniqueId();
        try { return UUID.fromString(name); } catch (Exception e) { return null; }
    }

    List<String> match(String pre, Collection<String> opts) {
        String l = pre.toLowerCase(Locale.ROOT);
        return opts.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(l)).sorted().toList();
    }

    static long parse(String s) {
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        long m = 1; char c = s.charAt(s.length() - 1);
        if (!Character.isDigit(c)) {
            m = switch (c) { case 's' -> 1; case 'm' -> 60; case 'h' -> 3600; case 'd' -> 86400; default -> -1; };
            if (m < 0) return -1;
            s = s.substring(0, s.length() - 1);
        }
        try { long v = Long.parseLong(s); return v > 0 && v <= 1_000_000_000L ? v * m : -1; } catch (Exception e) { return -1; }
    }

    static String fmt(long t) {
        long d = t / 86400, h = t % 86400 / 3600, m = t % 3600 / 60, s = t % 60;
        StringBuilder b = new StringBuilder();
        if (d > 0) b.append(d).append("d "); if (h > 0) b.append(h).append("h ");
        if (m > 0) b.append(m).append("m "); if (s > 0 || b.isEmpty()) b.append(s).append("s");
        return b.toString().trim();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        String nick = nicks.get(e.getPlayer().getUniqueId());
        if (nick == null) return;
        String real = realNames.getOrDefault(e.getPlayer().getUniqueId(), e.getPlayer().getName());
        var r = e.renderer();
        e.renderer((src, disp, msg, v) -> r.render(src, Component.text(nick), msg, v).replaceText(TextReplacementConfig.builder().matchLiteral(real).replacement(nick).build()));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (isBot(p)) return;
        realNames.put(p.getUniqueId(), p.getName()); addKnown(p.getUniqueId(), p.getName());
        if (nicks.containsKey(p.getUniqueId())) Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) apply(p); }, 2L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        if (!getConfig().getBoolean("deathban.enabled")) return;
        Player p = e.getPlayer();
        if (isBot(p)) {
            String name = p.getName(), cmd = getConfig().getString("vexbot.remove-command", "");
            Bukkit.broadcast(comp("leave-message", "%player%", name));
            if (!cmd.isBlank()) Bukkit.getScheduler().runTaskLater(this, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%bot%", name)), 1L);
            return;
        }
        Bukkit.broadcast(comp("leave-message", "%player%", nicks.getOrDefault(p.getUniqueId(), p.getName())));
        if (p.hasPermission("nickdeathban.deathban.bypass") || bypass.contains(p.getUniqueId())) return;
        long parsed = parse(getConfig().getString("deathban.duration", "1d")), secs = parsed < 0 ? 86400 : parsed;
        Bukkit.getBanList(BanListType.PROFILE).addBan(p.getPlayerProfile(), raw("ban-reason"), Duration.ofSeconds(secs), "NickDeathban");
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline()) p.kick(comp("kick-message", "%time%", fmt(secs))); });
    }
}
