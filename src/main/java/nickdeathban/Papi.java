package nickdeathban;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

final class Papi extends PlaceholderExpansion {
    private final NickDeathban pl;

    Papi(NickDeathban pl) { this.pl = pl; }

    @Override public String getIdentifier() { return "nickdeathban"; }
    @Override public String getAuthor() { return "NickDeathban"; }
    @Override public String getVersion() { return pl.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer o, String params) {
        if (o == null) return "";
        String real = pl.known.getOrDefault(o.getUniqueId(), o.getName() == null ? "" : o.getName());
        return switch (params.toLowerCase()) {
            case "nick" -> pl.nicks.getOrDefault(o.getUniqueId(), real);
            case "realname" -> real;
            default -> null;
        };
    }
}
