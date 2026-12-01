package br.asthen.essentials.core;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mochila permanente: one per account (UUID), bought once. The contents live in this file, never in the
 * player's inventory, so dying cannot lose them and there is no item that could be dropped or duplicated.
 * The contents are an opaque Base64 string made by the Paper layer (ItemStack#serializeItemsAsBytes).
 */
public final class Backpacks {

    public enum Grant { GRANTED, ALREADY_OWNED }

    public static final int MIN_SIZE = 9;
    public static final int MAX_SIZE = 54;

    private record Entry(long grantedAt, int size, String data) {
    }

    private final Path file;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    public Backpacks(Path file) {
        this.file = file;
        Map<String, Object> root = JsonFile.load(file);
        for (Map.Entry<String, Object> e : JsonFile.obj(root.get("backpacks")).entrySet()) {
            try {
                UUID id = UUID.fromString(e.getKey());
                Map<String, Object> m = JsonFile.obj(e.getValue());
                String data = m.get("data") instanceof String s ? s : "";
                entries.put(id, new Entry(JsonFile.lng(m.get("granted_at"), 0L),
                        clamp((int) JsonFile.lng(m.get("size"), 27)), data));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    /** Rows of a chest: a multiple of 9 between 9 and 54. */
    public static int clamp(int size) {
        int s = Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
        return (s + 8) / 9 * 9;
    }

    private synchronized void save() {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> all = new LinkedHashMap<>();
        entries.forEach((id, e) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("granted_at", e.grantedAt());
            m.put("size", e.size());
            m.put("data", e.data());
            all.put(id.toString(), m);
        });
        root.put("backpacks", all);
        JsonFile.save(file, root);
    }

    public synchronized boolean owns(UUID id) {
        return entries.containsKey(id);
    }

    /** A second grant to the same account is refused and changes nothing. */
    public synchronized Grant grant(UUID id, int size, long now) {
        if (entries.containsKey(id)) return Grant.ALREADY_OWNED;
        entries.put(id, new Entry(now, clamp(size), ""));
        save();
        return Grant.GRANTED;
    }

    /** Slots of this player's backpack, or 0 if they have none. */
    public synchronized int size(UUID id) {
        Entry e = entries.get(id);
        return e == null ? 0 : e.size();
    }

    /** Stored contents (Base64), "" when empty or when the player has no backpack. */
    public synchronized String data(UUID id) {
        Entry e = entries.get(id);
        return e == null ? "" : e.data();
    }

    /** Replaces the contents. Returns false (and writes nothing) when the player has no backpack. */
    public synchronized boolean setData(UUID id, String data) {
        Entry e = entries.get(id);
        if (e == null) return false;
        String d = data == null ? "" : data;
        if (d.equals(e.data())) return true; // nothing changed: no disk write
        entries.put(id, new Entry(e.grantedAt(), e.size(), d));
        save();
        return true;
    }

    public synchronized int count() {
        return entries.size();
    }
}
