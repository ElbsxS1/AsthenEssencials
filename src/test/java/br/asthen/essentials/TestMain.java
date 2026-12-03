package br.asthen.essentials;

import br.asthen.essentials.core.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** JDK-only tests for the pure core (no Paper needed). */
public final class TestMain {
    static int pass, fail;

    static void check(String name, boolean ok) {
        if (ok) pass++;
        else {
            fail++;
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("ae-test");
        places(dir);
        legacyWarps(dir);
        settings(dir);
        tpa();
        pickups(dir);
        cooldowns();
        punish(dir);
        clans(dir);
        reports(dir);
        tags();
        System.out.println(pass + " ok, " + fail + " falhas");
        if (fail > 0) System.exit(1);
    }

    static void places(Path d) {
        Path f = d.resolve("places.json");
        Places p = new Places(f);
        UUID u = UUID.randomUUID();
        Loc l = new Loc("world", 1.5, 64, -3, 90f, 10f);
        check("sethome", p.setHome(u, "Casa", l, 2) == Places.Result.OK);
        check("home case-insens", p.home(u, "casa").equals(l));
        check("sethome same name overwrites at limit", p.setHome(u, "casa", l, 1) == Places.Result.OK);
        check("home limit", p.setHome(u, "outra", l, 1) == Places.Result.LIMIT);
        check("invalid names", p.setHome(u, "../x", l, 5) == Places.Result.INVALID_NAME
                && p.setHome(u, "a b", l, 5) == Places.Result.INVALID_NAME
                && p.setHome(u, "", l, 5) == Places.Result.INVALID_NAME
                && p.setHome(u, "x".repeat(25), l, 5) == Places.Result.INVALID_NAME);
        check("accented names", Names.validPlace("Mineração") && Names.validPlace("casa_do-zé") && !Names.validPlace("casa!"));
        Places again = new Places(f);
        check("persisted", again.home(u, "casa").equals(l));
        check("accented home persisted", again.setHome(u, "Cabeça", l, 5) == Places.Result.OK
                && new Places(f).home(u, "cabeça") != null);
        check("delhome", again.delHome(u, "casa") == Places.Result.OK && again.delHome(u, "casa") == Places.Result.NOT_FOUND);
        check("homeNames", again.homeNames(u).equals(java.util.List.of("cabeça")));
    }

    static void settings(Path d) throws Exception {
        Path f = d.resolve("settings.json");
        UUID u = UUID.randomUUID();
        PlayerSettings s = new PlayerSettings(f);
        check("tpa window on by default", s.tpaWindow(u));
        s.setTpaWindow(u, false);
        check("tpa window off", !s.tpaWindow(u) && s.tpaWindow(UUID.randomUUID()));
        check("tpa window off persisted", !new PlayerSettings(f).tpaWindow(u));
        s.setTpaWindow(u, true);
        check("tpa window back on persisted", new PlayerSettings(f).tpaWindow(u));
        Files.writeString(f, "{\"tpaWindowOff\":{\"nao-e-uuid\":true}}");
        check("bad key ignored", new PlayerSettings(f).tpaWindow(u));
    }

    static void legacyWarps(Path d) throws Exception {
        Path f = d.resolve("old-places.json");
        UUID u = UUID.randomUUID();
        Files.writeString(f, "{\"homes\":{\"" + u + "\":{\"casa\":{\"world\":\"w\",\"x\":1,\"y\":2,\"z\":3,\"yaw\":0,\"pitch\":0}}},"
                + "\"warps\":{\"loja\":{\"world\":\"w\",\"x\":9,\"y\":9,\"z\":9,\"yaw\":0,\"pitch\":0}}}");
        Places p = new Places(f);
        check("legacy file: homes still load", p.home(u, "casa") != null);
        p.setHome(u, "outra", p.home(u, "casa"), 5);
        check("legacy file: warps dropped on save", !Files.readString(f).contains("warps"));
    }

    static void tpa() {
        AtomicLong now = new AtomicLong(0);
        TpaManager t = new TpaManager(60, now::get);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        t.create(a, b);
        check("take live", t.take(b) != null && t.take(b) == null);
        t.create(a, b);
        now.set(61_000);
        check("expired", t.take(b) == null);
        t.create(a, b);
        t.create(c, b);
        check("newer replaces older", t.take(b).from().equals(c));
        t.create(a, b);
        t.forget(a);
        check("forget on quit", t.take(b) == null);
    }

    static void cooldowns() {
        AtomicLong now = new AtomicLong(0);
        Cooldowns c = new Cooldowns(now::get);
        c.start("x", 10);
        check("cooldown active", c.remaining("x") == 10);
        now.set(9_500);
        check("cooldown rounds up", c.remaining("x") == 1);
        now.set(10_001);
        check("cooldown over", c.remaining("x") == 0);
    }

    static void punish(Path d) {
        AtomicLong now = new AtomicLong(1_000);
        Path f = d.resolve("pun.json");
        Punishments p = new Punishments(f, now::get);
        UUID u = UUID.randomUUID();
        p.add(Punishments.Kind.BAN, u, "Zed", "grief", "Admin", 60_000);
        check("ban active", p.active(Punishments.Kind.BAN, u) != null);
        check("kinds separate", p.active(Punishments.Kind.MUTE, u) == null);
        now.set(62_000);
        check("ban expires", p.active(Punishments.Kind.BAN, u) == null);
        p.add(Punishments.Kind.MUTE, u, "Zed", "", "Admin", 0);
        now.set(999_999_999);
        check("perm mute stays", p.active(Punishments.Kind.MUTE, u).permanent());
        check("default reason", p.active(Punishments.Kind.MUTE, u).reason().equals("Sem motivo"));
        Punishments again = new Punishments(f, now::get);
        check("persisted", again.active(Punishments.Kind.MUTE, u) != null && u.equals(again.findByName(Punishments.Kind.MUTE, "zed")));
        check("list active", again.list(Punishments.Kind.MUTE).size() == 1 && again.list(Punishments.Kind.BAN).isEmpty());
        UUID u2 = UUID.randomUUID();
        again.add(Punishments.Kind.BAN, u2, "Temp", "x", "Admin", 1_000);
        check("list keeps unexpired ban", again.list(Punishments.Kind.BAN).size() == 1);
        now.set(now.get() + 5_000);
        check("list drops expired ban", again.list(Punishments.Kind.BAN).isEmpty());
        check("remove", again.remove(Punishments.Kind.MUTE, u) && !again.remove(Punishments.Kind.MUTE, u));
        check("duration parse", Punishments.parseDuration("30m") == 1_800_000 && Punishments.parseDuration("1w") == 604_800_000L);
        check("duration invalid", Punishments.parseDuration("0m") == -1 && Punishments.parseDuration("5x") == -1
                && Punishments.parseDuration("999d") == -1 && Punishments.parseDuration("m") == -1);
        check("duration format", Punishments.formatDuration(90_000).equals("1min") && Punishments.formatDuration(3_700_000).equals("1h 1min"));
    }

    static void pickups(Path d) {
        Path f = d.resolve("pickups.json");
        Pickups p = new Pickups(f);
        check("pickup empty", !p.has("survival", 1, 2, 3));
        check("pickup add", p.add("lobby", 10, 64, -5) && !p.add("lobby", 10, 64, -5));
        check("pickup has", p.has("lobby", 10, 64, -5) && !p.has("lobby", 10, 65, -5) && !p.has("other", 10, 64, -5));
        check("pickup world case-insens", p.has("LOBBY", 10, 64, -5));
        Pickups again = new Pickups(f);
        check("pickup persisted", again.has("lobby", 10, 64, -5) && again.count() == 1);
        check("pickup remove", again.remove("lobby", 10, 64, -5) && !again.remove("lobby", 10, 64, -5) && again.count() == 0);
    }

    static void clans(Path d) {
        Path f = d.resolve("clans.json");
        AtomicLong now = new AtomicLong(1_000_000L);
        long week = 7L * 24 * 3600 * 1000;
        Clans c = new Clans(f, now::get);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), x = UUID.randomUUID();
        check("clan create", c.create(a, "Lobos", "LB", "Bio", week) == Clans.Result.OK && "Lobos".equals(c.clanOf(a)));
        check("clan name taken (case-insens)", c.create(b, "lobos", "", "", week) == Clans.Result.NAME_TAKEN);
        check("clan tag taken", c.create(b, "Outro", "lb", "", week) == Clans.Result.TAG_TAKEN);
        check("clan invalid name/tag", c.create(b, "a b", "", "", week) == Clans.Result.INVALID_NAME
                && c.create(b, "Ok", "toolongtag", "", week) == Clans.Result.INVALID_TAG
                && c.create(b, "x".repeat(26), "", "", week) == Clans.Result.INVALID_NAME);
        check("one clan per player", c.create(a, "Segundo", "", "", week) == Clans.Result.ALREADY_IN_CLAN);
        check("invite not leader", c.invite(b, x, 10) == Clans.Result.NOT_IN_CLAN);
        check("invite self", c.invite(a, a, 10) == Clans.Result.SELF);
        check("invite ok + dup", c.invite(a, b, 10) == Clans.Result.OK && c.invite(a, b, 10) == Clans.Result.ALREADY_PENDING);
        check("invites list", c.invitesFor(b).equals(java.util.List.of("Lobos")));
        check("accept", c.accept(b, "lobos", 10) == Clans.Result.OK && "Lobos".equals(c.clanOf(b)) && c.invitesFor(b).isEmpty());
        check("invite full", c.invite(a, x, 2) == Clans.Result.FULL);
        check("invite target in clan", c.invite(a, b, 10) == Clans.Result.TARGET_IN_CLAN);
        check("leader cannot leave", c.leave(a) == Clans.Result.LEADER_CANNOT_LEAVE);
        check("kick not leader", c.kick(b, a) == Clans.Result.NOT_LEADER);
        check("request + accept", c.request(x, "Lobos", 10) == Clans.Result.OK && c.request(x, "Lobos", 10) == Clans.Result.ALREADY_PENDING
                && c.requestsOf(a).equals(java.util.List.of(x)) && c.requestsOf(b).isEmpty()
                && c.acceptRequest(a, x, 10) == Clans.Result.OK && "Lobos".equals(c.clanOf(x)));
        check("kick", c.kick(a, x) == Clans.Result.OK && c.clanOf(x) == null && c.kick(a, x) == Clans.Result.TARGET_NOT_MEMBER);
        check("leave", c.leave(b) == Clans.Result.OK && c.clanOf(b) == null);
        Loc l = new Loc("survival", 1, 2, 3, 0f, 0f);
        check("warp leader only", c.setWarp(b, "base", l, 5) == Clans.Result.NOT_IN_CLAN && c.setWarp(a, "base", l, 5) == Clans.Result.OK);
        check("warp limit", c.setWarp(a, "dois", l, 1) == Clans.Result.WARP_LIMIT && c.setWarp(a, "base", l, 1) == Clans.Result.OK);
        check("warp invalid", c.setWarp(a, "a b", l, 5) == Clans.Result.INVALID_WARP);
        check("warp read", c.warp(a, "BASE").equals(l) && c.warp(b, "base") == null && c.warpNames(a).equals(java.util.List.of("base")));
        check("weekly limit", c.millisUntilCanCreate(a, week) == week && c.create(b, "Novo", "", "", week) == Clans.Result.OK);
        Clans again = new Clans(f, now::get);
        check("clan persisted", "Lobos".equals(again.clanOf(a)) && again.info("Lobos").tag().equals("LB")
                && again.warp(a, "base").equals(l) && "Novo".equals(again.clanOf(b)));
        check("delete not leader / ok", again.delete(x) == Clans.Result.NOT_IN_CLAN && again.delete(a) == Clans.Result.OK && again.clanOf(a) == null);
        check("weekly limit survives delete", again.create(a, "Lobos2", "", "", week) == Clans.Result.WEEK_LIMIT);
        now.addAndGet(week - 1);
        check("weekly limit still blocked 1ms before", again.create(a, "Lobos2", "", "", week) == Clans.Result.WEEK_LIMIT);
        now.addAndGet(1);
        check("weekly limit freed after a week", again.create(a, "Lobos2", "", "", week) == Clans.Result.OK);
        check("bio clean", Clans.cleanBio("a\nb§c").equals("a b c") && Clans.cleanBio("x".repeat(300)).length() == 100);
    }

    static void tags() {
        check("tag codes", Names.validTag("§6OTG") && Names.validTag("&6O&cTG") && Names.validTag("OTG") && !Names.validTag("§6")
                && !Names.validTag("TOOLONGX") && !Names.validTag("§6TOOLONGX") && !Names.validTag("a§"));
        check("tag plain/normalize", Names.plainTag(Names.normalizeTag("&6O&cTG")).equals("OTG") && Names.normalizeTag("&6OTG").equals("§6OTG"));
    }

    static void reports(Path d) {
        Reports r = new Reports(d.resolve("reports.log"));
        check("reports empty", r.list().isEmpty());
        r.add("Ana", "Bruno", "usou x-ray | MOTIVO: falso");
        r.add("Caio", "Dani", "spam");
        var l = r.list();
        check("reports newest first", l.size() == 2 && l.get(0).suspeito().equals("Dani") && l.get(0).denunciante().equals("Caio")
                && l.get(0).motivo().equals("spam") && l.get(1).suspeito().equals("Bruno"));
        check("reports reason keeps separators", l.get(1).motivo().equals("usou x-ray | MOTIVO: falso") && l.get(1).quando().length() == 19);
    }
}
