package br.asthen.essentials.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Owners and ranks (tags with powers). Owners are the only ones who may change anything here; the built-in rank
 * "dono" always exists, has every power and belongs to the owners automatically.
 */
public final class Ranks {
    public static final String OWNER_RANK = "dono";
    public static final String ADM_RANK = "adm";
    public static final List<String> MODES = List.of("survival", "creative", "adventure", "spectator");
    private static final Pattern ID = Pattern.compile("^[a-z0-9_]{2,16}$");
    private static final Pattern NODE = Pattern.compile("^[a-z0-9_.*-]{3,80}$");

    public enum Result {OK, INVALID, EXISTS, NOT_FOUND, PROTECTED, LAST_OWNER, ALREADY, IS_OWNER}

    public record Rank(String id, String tag, int priority, Set<Powers> powers, Set<String> gamemodes,
                       int extraHomes, List<String> extraPerms) {
    }

    private static final class R {
        String tag;
        int priority;
        final Set<Powers> powers = EnumSet.noneOf(Powers.class);
        final Set<String> modes = new LinkedHashSet<>();
        int extraHomes;
        final List<String> perms = new ArrayList<>();
    }

    private final Path file;
    private final Map<String, R> ranks = new LinkedHashMap<>();
    private final Map<UUID, String> holders = new LinkedHashMap<>();
    private final Set<UUID> owners = new LinkedHashSet<>();
    private final Set<String> seeded = new LinkedHashSet<>();

    public Ranks(Path file) {
        this.file = file;
        load();
        ensureOwnerRank();
        seedAdm();
    }

    // ------------------------------------------------------------------ persistence
    @SuppressWarnings("unchecked")
    private void load() {
        Map<String, Object> root = JsonFile.load(file);
        for (Map.Entry<String, Object> e : JsonFile.obj(root.get("ranks")).entrySet()) {
            Map<String, Object> m = JsonFile.obj(e.getValue());
            R r = new R();
            r.tag = m.get("tag") instanceof String s ? s : e.getKey().toUpperCase(Locale.ROOT);
            r.priority = (int) JsonFile.lng(m.get("priority"), 0);
            r.extraHomes = Math.max(0, (int) JsonFile.lng(m.get("extraHomes"), 0));
            if (m.get("powers") instanceof List<?> l) {
                for (Object o : l) {
                    Powers p = o instanceof String s ? Powers.byId(s) : null;
                    if (p != null) r.powers.add(p);
                }
            }
            if (m.get("gamemodes") instanceof List<?> l) {
                for (Object o : l) if (o instanceof String s && MODES.contains(s)) r.modes.add(s);
            }
            if (m.get("perms") instanceof List<?> l) {
                for (Object o : l) if (o instanceof String s && NODE.matcher(s).matches()) r.perms.add(s);
            }
            ranks.put(e.getKey(), r);
        }
        for (Map.Entry<String, Object> e : JsonFile.obj(root.get("players")).entrySet()) {
            try {
                if (e.getValue() instanceof String s) holders.put(UUID.fromString(e.getKey()), s);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (root.get("owners") instanceof List<?> l) {
            for (Object o : l) {
                try {
                    if (o instanceof String s) owners.add(UUID.fromString(s));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        if (root.get("seeded") instanceof List<?> l) {
            for (Object o : l) if (o instanceof String s) seeded.add(s);
        }
        holders.values().removeIf(id -> !ranks.containsKey(id));
    }

    /** The ready-made "adm" rank is created once. After that the owners may edit or delete it for good. */
    private void seedAdm() {
        if (!seeded.add(ADM_RANK)) return;
        if (!ranks.containsKey(ADM_RANK)) {
            R r = new R();
            r.tag = "&c&lADM";
            r.priority = 900;
            r.powers.addAll(EnumSet.of(Powers.PAINEL, Powers.INVULNERABLE, Powers.NO_ITEMS, Powers.KEEP_ROD, Powers.NO_TP_DELAY));
            r.modes.addAll(List.of("survival", "spectator"));
            ranks.put(ADM_RANK, r);
        }
        save();
    }

    private void ensureOwnerRank() {
        R r = ranks.computeIfAbsent(OWNER_RANK, k -> {
            R n = new R();
            n.tag = "&4&lDONO";
            n.priority = 1000;
            return n;
        });
        r.priority = 1000;
        r.powers.removeIf(p -> !p.ownerDefault());
        for (Powers p : Powers.values()) if (p.ownerDefault()) r.powers.add(p);
        r.modes.addAll(MODES);
        save();
    }

    private void save() {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> rs = new LinkedHashMap<>();
        for (Map.Entry<String, R> e : ranks.entrySet()) {
            R r = e.getValue();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tag", r.tag);
            m.put("priority", r.priority);
            m.put("extraHomes", r.extraHomes);
            List<Object> p = new ArrayList<>();
            for (Powers x : r.powers) p.add(x.id());
            m.put("powers", p);
            m.put("gamemodes", new ArrayList<Object>(r.modes));
            m.put("perms", new ArrayList<Object>(r.perms));
            rs.put(e.getKey(), m);
        }
        root.put("ranks", rs);
        Map<String, Object> ps = new LinkedHashMap<>();
        for (Map.Entry<UUID, String> e : holders.entrySet()) ps.put(e.getKey().toString(), e.getValue());
        root.put("players", ps);
        List<Object> os = new ArrayList<>();
        for (UUID u : owners) os.add(u.toString());
        root.put("owners", os);
        root.put("seeded", new ArrayList<Object>(seeded));
        JsonFile.save(file, root);
    }

    // ------------------------------------------------------------------ ranks
    public static boolean validId(String s) {
        return s != null && ID.matcher(s).matches();
    }

    private static Rank snap(String id, R r) {
        return new Rank(id, r.tag, r.priority, Collections.unmodifiableSet(EnumSet.copyOf(r.powers.isEmpty() ? EnumSet.noneOf(Powers.class) : r.powers)),
                Collections.unmodifiableSet(new LinkedHashSet<>(r.modes)), r.extraHomes, List.copyOf(r.perms));
    }

    public synchronized List<Rank> list() {
        List<Rank> out = new ArrayList<>();
        for (Map.Entry<String, R> e : ranks.entrySet()) out.add(snap(e.getKey(), e.getValue()));
        out.sort(Comparator.comparingInt(Rank::priority).reversed().thenComparing(Rank::id));
        return out;
    }

    public synchronized Rank get(String id) {
        R r = id == null ? null : ranks.get(id.toLowerCase(Locale.ROOT));
        return r == null ? null : snap(id.toLowerCase(Locale.ROOT), r);
    }

    public synchronized Result create(String id, String tag) {
        id = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (!validId(id) || !Names.validTag(tag)) return Result.INVALID;
        if (ranks.containsKey(id)) return Result.EXISTS;
        R r = new R();
        r.tag = tag;
        r.modes.addAll(List.of("survival"));
        ranks.put(id, r);
        save();
        return Result.OK;
    }

    public synchronized Result delete(String id) {
        id = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (id.equals(OWNER_RANK)) return Result.PROTECTED;
        if (ranks.remove(id) == null) return Result.NOT_FOUND;
        holders.values().removeIf(id::equals);
        save();
        return Result.OK;
    }

    private R edit(String id) {
        return id == null ? null : ranks.get(id.toLowerCase(Locale.ROOT));
    }

    public synchronized Result setTag(String id, String tag) {
        R r = edit(id);
        if (r == null) return Result.NOT_FOUND;
        if (!Names.validTag(tag)) return Result.INVALID;
        r.tag = tag;
        save();
        return Result.OK;
    }

    public synchronized Result setPriority(String id, int priority) {
        R r = edit(id);
        if (r == null) return Result.NOT_FOUND;
        if (id.equalsIgnoreCase(OWNER_RANK)) return Result.PROTECTED;
        r.priority = Math.max(0, Math.min(999, priority));
        save();
        return Result.OK;
    }

    public synchronized Result setPower(String id, Powers power, boolean on) {
        R r = edit(id);
        if (r == null || power == null) return Result.NOT_FOUND;
        if (id.equalsIgnoreCase(OWNER_RANK)) return Result.PROTECTED;
        if (on) r.powers.add(power);
        else r.powers.remove(power);
        save();
        return Result.OK;
    }

    public synchronized Result setMode(String id, String mode, boolean on) {
        R r = edit(id);
        mode = mode == null ? "" : mode.toLowerCase(Locale.ROOT);
        if (r == null) return Result.NOT_FOUND;
        if (!MODES.contains(mode)) return Result.INVALID;
        if (id.equalsIgnoreCase(OWNER_RANK)) return Result.PROTECTED;
        if (on) r.modes.add(mode);
        else r.modes.remove(mode);
        save();
        return Result.OK;
    }

    public synchronized Result setExtraHomes(String id, int n) {
        R r = edit(id);
        if (r == null) return Result.NOT_FOUND;
        r.extraHomes = Math.max(0, Math.min(500, n));
        save();
        return Result.OK;
    }

    public synchronized Result addPerm(String id, String node) {
        R r = edit(id);
        if (r == null) return Result.NOT_FOUND;
        if (id.equalsIgnoreCase(OWNER_RANK)) return Result.PROTECTED;
        node = node == null ? "" : node.trim().toLowerCase(Locale.ROOT);
        if (!NODE.matcher(node).matches()) return Result.INVALID;
        if (r.perms.contains(node)) return Result.ALREADY;
        r.perms.add(node);
        save();
        return Result.OK;
    }

    public synchronized Result removePerm(String id, String node) {
        R r = edit(id);
        if (r == null) return Result.NOT_FOUND;
        if (id.equalsIgnoreCase(OWNER_RANK)) return Result.PROTECTED;
        if (!r.perms.remove(node)) return Result.NOT_FOUND;
        save();
        return Result.OK;
    }

    // ------------------------------------------------------------------ players
    /** Gives a rank to a player. The owner rank is only given by making someone an owner. */
    public synchronized Result give(UUID player, String id) {
        id = id == null ? "" : id.toLowerCase(Locale.ROOT);
        if (!ranks.containsKey(id)) return Result.NOT_FOUND;
        if (id.equals(OWNER_RANK)) return Result.PROTECTED;
        if (owners.contains(player)) return Result.IS_OWNER; // an owner always shows DONO
        if (id.equals(holders.get(player))) return Result.ALREADY;
        holders.put(player, id);
        save();
        return Result.OK;
    }

    public synchronized Result take(UUID player) {
        if (holders.remove(player) == null) return Result.NOT_FOUND;
        save();
        return Result.OK;
    }

    /** The rank a player shows and uses: the owner rank for owners, otherwise the given one, or null. */
    public synchronized Rank rankOf(UUID player) {
        String id = owners.contains(player) ? OWNER_RANK : holders.get(player);
        R r = id == null ? null : ranks.get(id);
        return r == null ? null : snap(id, r);
    }

    public synchronized List<UUID> holdersOf(String id) {
        List<UUID> out = new ArrayList<>();
        if (OWNER_RANK.equalsIgnoreCase(id)) return new ArrayList<>(owners);
        for (Map.Entry<UUID, String> e : holders.entrySet()) if (e.getValue().equalsIgnoreCase(id)) out.add(e.getKey());
        return out;
    }

    public synchronized Set<Powers> powersOf(UUID player) {
        Rank r = rankOf(player);
        return r == null ? EnumSet.noneOf(Powers.class) : (r.powers().isEmpty() ? EnumSet.noneOf(Powers.class) : EnumSet.copyOf(r.powers()));
    }

    public synchronized boolean has(UUID player, Powers p) {
        return powersOf(player).contains(p);
    }

    /** Game modes the player may switch to with commands; null means no limit (owners and players without a rank). */
    public synchronized Set<String> allowedModes(UUID player) {
        if (owners.contains(player)) return null;
        Rank r = rankOf(player);
        return r == null ? null : r.gamemodes();
    }

    public synchronized int extraHomes(UUID player) {
        Rank r = rankOf(player);
        return r == null ? 0 : r.extraHomes();
    }

    // ------------------------------------------------------------------ owners
    public synchronized boolean isOwner(UUID player) {
        return owners.contains(player);
    }

    public synchronized List<UUID> owners() {
        return new ArrayList<>(owners);
    }

    public synchronized Result addOwner(UUID player) {
        if (!owners.add(player)) return Result.ALREADY;
        holders.remove(player);
        save();
        return Result.OK;
    }

    public synchronized Result removeOwner(UUID player) {
        if (!owners.contains(player)) return Result.NOT_FOUND;
        if (owners.size() <= 1) return Result.LAST_OWNER;
        owners.remove(player);
        save();
        return Result.OK;
    }
}
