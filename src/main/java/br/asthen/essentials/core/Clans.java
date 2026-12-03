package br.asthen.essentials.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Clans: leader, members, invites, join requests, tag, bio and clan warps. A player is in at most one clan,
 * and can open a new clan only once per cooldown (a week by default), even after deleting the old one.
 * No Bukkit types, so it is testable; saved after every change.
 */
public final class Clans {

    public enum Result {
        OK, INVALID_NAME, INVALID_TAG, NAME_TAKEN, TAG_TAKEN, ALREADY_IN_CLAN, WEEK_LIMIT, NOT_IN_CLAN, NOT_LEADER,
        NOT_FOUND, FULL, TARGET_IN_CLAN, TARGET_NOT_MEMBER, NO_INVITE, NO_REQUEST, ALREADY_PENDING, SELF,
        LEADER_CANNOT_LEAVE, WARP_LIMIT, INVALID_WARP, WARP_NOT_FOUND
    }

    public static final int MAX_BIO = 100;

    /** Read-only snapshot of a clan. */
    public record Info(String name, String tag, String bio, UUID leader, List<UUID> members, long createdAt,
                       List<String> warps) {
    }

    private static final class Clan {
        String name;
        UUID leader;
        String tag = "";
        String bio = "";
        long createdAt;
        final Set<UUID> members = new LinkedHashSet<>();
        final Set<UUID> invites = new LinkedHashSet<>();
        final Set<UUID> requests = new LinkedHashSet<>();
        final Map<String, Loc> warps = new TreeMap<>();
    }

    private final Path file;
    private final LongSupplier clock;
    private final Map<String, Clan> clans = new LinkedHashMap<>(); // key: lower-case name
    private final Map<UUID, Long> lastCreated = new LinkedHashMap<>();

    public Clans(Path file) {
        this(file, System::currentTimeMillis);
    }

    public Clans(Path file, LongSupplier clock) {
        this.file = file;
        this.clock = clock;
        load();
    }

    // ------------------------------------------------------------------ persistence
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static Set<UUID> uuids(Object o) {
        Set<UUID> out = new LinkedHashSet<>();
        if (o instanceof List<?> l) {
            for (Object x : l) {
                try {
                    out.add(UUID.fromString(String.valueOf(x)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return out;
    }

    private static List<String> strings(Set<UUID> ids) {
        List<String> out = new ArrayList<>();
        for (UUID id : ids) out.add(id.toString());
        return out;
    }

    private void load() {
        Map<String, Object> root = JsonFile.load(file);
        for (Map.Entry<String, Object> e : JsonFile.obj(root.get("clans")).entrySet()) {
            Map<String, Object> m = JsonFile.obj(e.getValue());
            try {
                Clan c = new Clan();
                c.name = e.getKey();
                c.leader = UUID.fromString(String.valueOf(m.get("leader")));
                c.tag = m.get("tag") instanceof String s ? s : "";
                c.bio = m.get("bio") instanceof String s ? s : "";
                c.createdAt = JsonFile.lng(m.get("createdAt"), 0);
                c.members.addAll(uuids(m.get("members")));
                c.members.add(c.leader);
                c.invites.addAll(uuids(m.get("invites")));
                c.requests.addAll(uuids(m.get("requests")));
                for (Map.Entry<String, Object> w : JsonFile.obj(m.get("warps")).entrySet()) {
                    Loc l = Loc.fromMap(JsonFile.obj(w.getValue()));
                    if (l != null) c.warps.put(w.getKey().toLowerCase(Locale.ROOT), l);
                }
                clans.put(key(c.name), c);
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (Map.Entry<String, Object> e : JsonFile.obj(root.get("lastCreated")).entrySet()) {
            try {
                lastCreated.put(UUID.fromString(e.getKey()), JsonFile.lng(e.getValue(), 0));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private synchronized void save() {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> all = new LinkedHashMap<>();
        for (Clan c : clans.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("leader", c.leader.toString());
            m.put("tag", c.tag);
            m.put("bio", c.bio);
            m.put("createdAt", c.createdAt);
            m.put("members", strings(c.members));
            m.put("invites", strings(c.invites));
            m.put("requests", strings(c.requests));
            Map<String, Object> w = new LinkedHashMap<>();
            c.warps.forEach((n, l) -> w.put(n, l.toMap()));
            m.put("warps", w);
            all.put(c.name, m);
        }
        root.put("clans", all);
        Map<String, Object> last = new LinkedHashMap<>();
        lastCreated.forEach((id, t) -> last.put(id.toString(), t));
        root.put("lastCreated", last);
        JsonFile.save(file, root);
    }

    // ------------------------------------------------------------------ lookups
    private Clan byName(String name) {
        return name == null ? null : clans.get(key(name));
    }

    private Clan byMember(UUID id) {
        for (Clan c : clans.values()) if (c.members.contains(id)) return c;
        return null;
    }

    private static Info info(Clan c) {
        return new Info(c.name, c.tag, c.bio, c.leader, new ArrayList<>(c.members), c.createdAt,
                new ArrayList<>(c.warps.keySet()));
    }

    /** Name of the clan the player is in, or null. */
    public synchronized String clanOf(UUID id) {
        Clan c = byMember(id);
        return c == null ? null : c.name;
    }

    public synchronized Info info(String clanName) {
        Clan c = byName(clanName);
        return c == null ? null : info(c);
    }

    public synchronized Info infoOf(UUID id) {
        Clan c = byMember(id);
        return c == null ? null : info(c);
    }

    public synchronized List<String> names() {
        List<String> out = new ArrayList<>();
        for (Clan c : clans.values()) out.add(c.name);
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Names of the clans that invited this player. */
    public synchronized List<String> invitesFor(UUID id) {
        List<String> out = new ArrayList<>();
        for (Clan c : clans.values()) if (c.invites.contains(id)) out.add(c.name);
        return out;
    }

    /** Pending join requests of the player's clan (empty unless the player leads it). */
    public synchronized List<UUID> requestsOf(UUID leader) {
        Clan c = byMember(leader);
        return c == null || !c.leader.equals(leader) ? List.of() : new ArrayList<>(c.requests);
    }

    // ------------------------------------------------------------------ create / delete
    /** Milliseconds until this player may open another clan (0 = may open one now). */
    public synchronized long millisUntilCanCreate(UUID id, long cooldownMs) {
        Long last = lastCreated.get(id);
        if (last == null) return 0;
        return Math.max(0, last + cooldownMs - clock.getAsLong());
    }

    public static String cleanBio(String bio) {
        if (bio == null) return "";
        String s = bio.replaceAll("[\\p{Cntrl}§]", " ").trim();
        return s.length() > MAX_BIO ? s.substring(0, MAX_BIO).trim() : s;
    }

    public synchronized Result create(UUID id, String name, String tag, String bio, long cooldownMs) {
        if (byMember(id) != null) return Result.ALREADY_IN_CLAN;
        if (millisUntilCanCreate(id, cooldownMs) > 0) return Result.WEEK_LIMIT;
        if (!Names.validClan(name)) return Result.INVALID_NAME;
        String t = Names.normalizeTag(tag);
        if (!t.isEmpty() && !Names.validTag(t)) return Result.INVALID_TAG;
        if (byName(name) != null) return Result.NAME_TAKEN;
        if (!t.isEmpty() && tagTaken(t, null)) return Result.TAG_TAKEN;
        Clan c = new Clan();
        c.name = name;
        c.leader = id;
        c.tag = t;
        c.bio = cleanBio(bio);
        c.createdAt = clock.getAsLong();
        c.members.add(id);
        clans.put(key(name), c);
        lastCreated.put(id, c.createdAt);
        save();
        return Result.OK;
    }

    private boolean tagTaken(String tag, Clan except) {
        for (Clan c : clans.values()) if (c != except && Names.plainTag(c.tag).equalsIgnoreCase(Names.plainTag(tag))) return true;
        return false;
    }

    private Result asLeader(UUID id) {
        Clan c = byMember(id);
        if (c == null) return Result.NOT_IN_CLAN;
        return c.leader.equals(id) ? Result.OK : Result.NOT_LEADER;
    }

    public synchronized Result delete(UUID leader) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        clans.remove(key(byMember(leader).name));
        save();
        return Result.OK;
    }

    public synchronized Result setTag(UUID leader, String tag) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        Clan c = byMember(leader);
        String t = Names.normalizeTag(tag);
        if (!t.isEmpty() && !Names.validTag(t)) return Result.INVALID_TAG;
        if (!t.isEmpty() && tagTaken(t, c)) return Result.TAG_TAKEN;
        c.tag = t;
        save();
        return Result.OK;
    }

    public synchronized Result setBio(UUID leader, String bio) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        byMember(leader).bio = cleanBio(bio);
        save();
        return Result.OK;
    }

    // ------------------------------------------------------------------ invites and requests
    public synchronized Result invite(UUID leader, UUID target, int max) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        Clan c = byMember(leader);
        if (leader.equals(target)) return Result.SELF;
        if (c.members.size() >= max) return Result.FULL;
        if (byMember(target) != null) return Result.TARGET_IN_CLAN;
        if (!c.invites.add(target)) return Result.ALREADY_PENDING;
        save();
        return Result.OK;
    }

    private void join(Clan c, UUID id) {
        for (Clan o : clans.values()) {
            o.invites.remove(id);
            o.requests.remove(id);
        }
        c.members.add(id);
    }

    public synchronized Result accept(UUID id, String clanName, int max) {
        if (byMember(id) != null) return Result.ALREADY_IN_CLAN;
        Clan c = byName(clanName);
        if (c == null) return Result.NOT_FOUND;
        if (!c.invites.contains(id)) return Result.NO_INVITE;
        if (c.members.size() >= max) return Result.FULL;
        join(c, id);
        save();
        return Result.OK;
    }

    public synchronized Result decline(UUID id, String clanName) {
        Clan c = byName(clanName);
        if (c == null) return Result.NOT_FOUND;
        if (!c.invites.remove(id)) return Result.NO_INVITE;
        save();
        return Result.OK;
    }

    public synchronized Result request(UUID id, String clanName, int max) {
        if (byMember(id) != null) return Result.ALREADY_IN_CLAN;
        Clan c = byName(clanName);
        if (c == null) return Result.NOT_FOUND;
        if (c.members.size() >= max) return Result.FULL;
        if (!c.requests.add(id)) return Result.ALREADY_PENDING;
        save();
        return Result.OK;
    }

    public synchronized Result cancelRequest(UUID id, String clanName) {
        Clan c = byName(clanName);
        if (c == null) return Result.NOT_FOUND;
        if (!c.requests.remove(id)) return Result.NO_REQUEST;
        save();
        return Result.OK;
    }

    public synchronized Result acceptRequest(UUID leader, UUID target, int max) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        Clan c = byMember(leader);
        if (!c.requests.contains(target)) return Result.NO_REQUEST;
        if (byMember(target) != null) {
            c.requests.remove(target);
            save();
            return Result.TARGET_IN_CLAN;
        }
        if (c.members.size() >= max) return Result.FULL;
        join(c, target);
        save();
        return Result.OK;
    }

    public synchronized Result declineRequest(UUID leader, UUID target) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        if (!byMember(leader).requests.remove(target)) return Result.NO_REQUEST;
        save();
        return Result.OK;
    }

    // ------------------------------------------------------------------ leaving
    public synchronized Result leave(UUID id) {
        Clan c = byMember(id);
        if (c == null) return Result.NOT_IN_CLAN;
        if (c.leader.equals(id)) return Result.LEADER_CANNOT_LEAVE;
        c.members.remove(id);
        save();
        return Result.OK;
    }

    public synchronized Result kick(UUID leader, UUID target) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        Clan c = byMember(leader);
        if (leader.equals(target)) return Result.SELF;
        if (!c.members.remove(target)) return Result.TARGET_NOT_MEMBER;
        save();
        return Result.OK;
    }

    // ------------------------------------------------------------------ warps
    public synchronized Result setWarp(UUID leader, String name, Loc loc, int max) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        if (!Names.validPlace(name)) return Result.INVALID_WARP;
        Clan c = byMember(leader);
        String k = name.toLowerCase(Locale.ROOT);
        if (!c.warps.containsKey(k) && c.warps.size() >= max) return Result.WARP_LIMIT;
        c.warps.put(k, loc);
        save();
        return Result.OK;
    }

    public synchronized Result delWarp(UUID leader, String name) {
        Result r = asLeader(leader);
        if (r != Result.OK) return r;
        if (byMember(leader).warps.remove(name.toLowerCase(Locale.ROOT)) == null) return Result.WARP_NOT_FOUND;
        save();
        return Result.OK;
    }

    /** A warp of the clan the player is in, or null. */
    public synchronized Loc warp(UUID id, String name) {
        Clan c = byMember(id);
        return c == null ? null : c.warps.get(name.toLowerCase(Locale.ROOT));
    }

    public synchronized List<String> warpNames(UUID id) {
        Clan c = byMember(id);
        return c == null ? List.of() : new ArrayList<>(c.warps.keySet());
    }
}
