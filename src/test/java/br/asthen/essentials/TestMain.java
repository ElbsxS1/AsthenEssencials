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
        clans2(dir);
        reports(dir);
        ranks(dir);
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
        check("kick by plain member refused", c.kick(b, a) == Clans.Result.NO_PERMISSION);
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
        // Floodgate gives Bedrock players new UUID(0, xuid): each one still needs a team of their own
        UUID one = new UUID(0L, 2535400000000001L), two = new UUID(0L, 2535400000000002L);
        check("team per bedrock player", !Names.teamName(one).equals(Names.teamName(two)));
        check("team names recognised", Names.isOwnTeam(Names.teamName(one)) && Names.isOwnTeam("ae000000000000")
                && !Names.isOwnTeam("aeroporto") && !Names.isOwnTeam("admins"));
    }

    static void ranks(Path d) {
        Path f = d.resolve("ranks.json");
        Ranks r = new Ranks(f);
        UUID boss = UUID.randomUUID(), ana = UUID.randomUUID(), bia = UUID.randomUUID();
        check("ranks owner rank exists", r.get("dono") != null && r.get("dono").powers().size() == java.util.Arrays.stream(Powers.values()).filter(Powers::ownerDefault).count()
                && !r.has(UUID.randomUUID(), Powers.NO_ITEMS));
        Ranks.Rank adm = r.get("adm");
        check("ranks adm ready-made", adm != null && adm.tag().equals("&c&lADM") && adm.powers().contains(Powers.INVULNERABLE)
                && adm.powers().contains(Powers.NO_ITEMS) && adm.powers().contains(Powers.KEEP_ROD) && adm.powers().contains(Powers.PAINEL)
                && !adm.powers().contains(Powers.GIVE) && !adm.powers().contains(Powers.TELEPORT)
                && adm.gamemodes().equals(java.util.Set.of("survival", "spectator")) && adm.priority() == 900);
        check("ranks owner has no restriction powers", !r.get("dono").powers().contains(Powers.NO_ITEMS)
                && !r.get("dono").powers().contains(Powers.INVULNERABLE) && !r.get("dono").powers().contains(Powers.KEEP_ROD));
        check("ranks owner rank protected", r.delete("dono") == Ranks.Result.PROTECTED
                && r.setPower("dono", Powers.GIVE, false) == Ranks.Result.PROTECTED
                && r.give(ana, "dono") == Ranks.Result.PROTECTED);
        check("ranks create", r.create("Staff", "&b&lSTAFF") == Ranks.Result.OK && r.get("staff") != null
                && r.create("staff", "X") == Ranks.Result.EXISTS && r.create("a", "X") == Ranks.Result.INVALID
                && r.create("bad name", "X") == Ranks.Result.INVALID && r.create("ok1", "TAGGRANDE") == Ranks.Result.INVALID);
        check("ranks powers and modes", r.setPower("staff", Powers.TELEPORT, true) == Ranks.Result.OK
                && r.setMode("staff", "spectator", true) == Ranks.Result.OK && r.setMode("staff", "foo", true) == Ranks.Result.INVALID
                && r.setExtraHomes("staff", 3) == Ranks.Result.OK && r.setPriority("staff", 50) == Ranks.Result.OK);
        check("ranks perms", r.addPerm("staff", "minecraft.command.kill") == Ranks.Result.OK
                && r.addPerm("staff", "minecraft.command.kill") == Ranks.Result.ALREADY
                && r.addPerm("staff", "Bad Node!") == Ranks.Result.INVALID
                && r.get("staff").extraPerms().size() == 1);
        check("ranks give and read", r.give(ana, "staff") == Ranks.Result.OK && r.give(ana, "staff") == Ranks.Result.ALREADY
                && r.rankOf(ana).id().equals("staff") && r.has(ana, Powers.TELEPORT) && !r.has(ana, Powers.GIVE)
                && r.extraHomes(ana) == 3 && r.rankOf(bia) == null && r.powersOf(bia).isEmpty());
        check("ranks modes limit", r.allowedModes(ana).equals(java.util.Set.of("survival", "spectator"))
                && r.allowedModes(bia) == null);
        check("ranks owners", r.addOwner(boss) == Ranks.Result.OK && r.addOwner(boss) == Ranks.Result.ALREADY
                && r.isOwner(boss) && r.rankOf(boss).id().equals("dono") && r.allowedModes(boss) == null
                && r.has(boss, Powers.PAINEL) && r.removeOwner(boss) == Ranks.Result.LAST_OWNER);
        check("ranks owner takes over rank", r.addOwner(ana) == Ranks.Result.OK && r.rankOf(ana).id().equals("dono")
                && r.removeOwner(ana) == Ranks.Result.OK && r.rankOf(ana) == null);
        check("ranks owner cannot get another rank", r.give(boss, "staff") == Ranks.Result.IS_OWNER && r.rankOf(boss).id().equals("dono"));
        r.give(bia, "staff");
        Ranks again = new Ranks(f);
        check("ranks persist", again.rankOf(bia).id().equals("staff") && again.isOwner(boss) && again.get("staff").priority() == 50
                && again.get("staff").tag().equals("&b&lSTAFF") && again.get("staff").gamemodes().contains("spectator")
                && again.holdersOf("staff").equals(java.util.List.of(bia)));
        check("ranks list order", again.list().get(0).id().equals("dono") && again.list().get(1).id().equals("adm") && again.list().get(2).id().equals("staff"));
        check("ranks adm deleted stays deleted", again.delete("adm") == Ranks.Result.OK && new Ranks(f).get("adm") == null);
        check("ranks delete clears holders", again.delete("staff") == Ranks.Result.OK && again.rankOf(bia) == null
                && again.delete("staff") == Ranks.Result.NOT_FOUND);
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

    static void clans2(Path d) {
        Path f = d.resolve("clans2.json");
        AtomicLong now = new AtomicLong(5_000_000L);
        long week = 7L * 24 * 3600 * 1000;
        Clans c = new Clans(f, now::get);
        UUID l1 = UUID.randomUUID(), l2 = UUID.randomUUID(), m1 = UUID.randomUUID(), m2 = UUID.randomUUID(),
                m3 = UUID.randomUUID(), adm = UUID.randomUUID();
        // global limit: one clan per week for the whole server
        check("global create", c.create(l1, "Alfa", "", "", week, true, false) == Clans.Result.OK);
        check("global blocks another player", c.create(l2, "Beta", "", "", week, true, false) == Clans.Result.WEEK_LIMIT
                && c.millisUntilCanCreate(l2, week, true) == week);
        check("player mode not blocked by others", c.create(l2, "Beta", "", "", week, false, false) == Clans.Result.OK);
        check("admin ignores the limit", c.create(adm, "Adm", "", "", week, true, false) == Clans.Result.WEEK_LIMIT
                && c.create(adm, "Adm", "", "", week, true, true) == Clans.Result.OK);
        now.addAndGet(week);
        UUID l3 = UUID.randomUUID();
        check("global freed after a week", c.create(l3, "Gama", "", "", week, true, false) == Clans.Result.OK);
        Clans admOnly = new Clans(d.resolve("clans3.json"), now::get);
        check("admin clan does not start the cooldown", admOnly.create(adm, "A1", "", "", week, true, true) == Clans.Result.OK
                && admOnly.create(l1, "B1", "", "", week, true, false) == Clans.Result.OK);
        // vice-leaders
        c.invite(l1, m1, 10); c.accept(m1, "Alfa", 10);
        c.invite(l1, m2, 10); c.accept(m2, "Alfa", 10);
        c.invite(l1, m3, 10); c.accept(m3, "Alfa", 10);
        check("vice only by leader", c.promote(m1, m2, 2) == Clans.Result.NOT_LEADER);
        check("vice off when max is 0", c.promote(l1, m1, 0) == Clans.Result.VICE_LIMIT);
        check("promote", c.promote(l1, m1, 1) == Clans.Result.OK && c.roleOf(m1) == Clans.Role.VICE
                && c.roleOf(l1) == Clans.Role.LEADER && c.roleOf(m2) == Clans.Role.MEMBER && c.roleOf(adm) == Clans.Role.LEADER);
        check("vice limit / dup", c.promote(l1, m2, 1) == Clans.Result.VICE_LIMIT && c.promote(l1, m1, 2) == Clans.Result.ALREADY_VICE);
        check("promote non-member / self", c.promote(l1, l2, 2) == Clans.Result.TARGET_NOT_MEMBER && c.promote(l1, l1, 2) == Clans.Result.SELF);
        UUID x = UUID.randomUUID();
        check("vice invites", c.invite(m1, x, 10) == Clans.Result.OK);
        check("plain member cannot invite", c.invite(m2, UUID.randomUUID(), 10) == Clans.Result.NO_PERMISSION);
        check("vice sees requests", c.request(UUID.randomUUID(), "Alfa", 10) == Clans.Result.OK && c.requestsOf(m1).size() == 1 && c.requestsOf(m2).isEmpty());
        check("vice accepts a request", c.acceptRequest(m1, c.requestsOf(m1).get(0), 10) == Clans.Result.OK);
        check("vice kicks member", c.kick(m1, m2) == Clans.Result.OK && c.clanOf(m2) == null);
        check("vice cannot kick leader", c.kick(m1, l1) == Clans.Result.TARGET_IS_LEADER);
        c.invite(l1, m2, 10); c.accept(m2, "Alfa", 10); c.promote(l1, m2, 2);
        check("vice cannot kick another vice, leader can", c.kick(m1, m2) == Clans.Result.NO_PERMISSION && c.kick(l1, m2) == Clans.Result.OK);
        check("vice cannot delete or rename or tag", c.delete(m1) == Clans.Result.NOT_LEADER
                && c.rename(m1, "Novo", week) == Clans.Result.NOT_LEADER && c.setTag(m1, "ABC") == Clans.Result.NOT_LEADER);
        check("demote", c.demote(l1, m1) == Clans.Result.OK && c.demote(l1, m1) == Clans.Result.NOT_VICE && c.roleOf(m1) == Clans.Role.MEMBER);
        c.promote(l1, m1, 2);
        check("vice leaves and loses the role", c.leave(m1) == Clans.Result.OK && c.infoOf(l1).vices().isEmpty());
        // rename
        check("rename ok", c.rename(l1, "Alfa2", week) == Clans.Result.OK && "Alfa2".equals(c.clanOf(l1)) && c.info("alfa") == null);
        check("rename cooldown", c.rename(l1, "Alfa3", week) == Clans.Result.RENAME_COOLDOWN && c.millisUntilCanRename(l1, week) == week);
        check("rename admin skips cooldown", c.rename(l1, "Alfa3", 0) == Clans.Result.OK);
        check("rename taken / invalid", c.rename(l1, "beta", 0) == Clans.Result.NAME_TAKEN && c.rename(l1, "a b", 0) == Clans.Result.INVALID_NAME);
        check("rename case only", c.rename(l1, "ALFA3", 0) == Clans.Result.OK && "ALFA3".equals(c.clanOf(l1)));
        now.addAndGet(week);
        check("rename after a week", c.rename(l1, "Alfa4", week) == Clans.Result.OK);
        // admin control
        UUID m4 = UUID.randomUUID();
        c.invite(l1, m4, 10); c.accept(m4, "Alfa4", 10);
        check("admin set vice", c.adminSetVice("alfa4", m4, true) == Clans.Result.OK && c.adminSetVice("alfa4", m4, true) == Clans.Result.ALREADY_VICE
                && c.adminSetVice("alfa4", m4, false) == Clans.Result.OK && c.adminSetVice("alfa4", l1, true) == Clans.Result.TARGET_IS_LEADER);
        c.adminSetVice("alfa4", m4, true);
        check("admin set leader", c.adminSetLeader("Alfa4", m4) == Clans.Result.OK && c.roleOf(m4) == Clans.Role.LEADER
                && c.roleOf(l1) == Clans.Role.MEMBER && c.infoOf(m4).vices().isEmpty());
        check("admin set leader refused", c.adminSetLeader("Alfa4", m4) == Clans.Result.SELF && c.adminSetLeader("Alfa4", l2) == Clans.Result.TARGET_NOT_MEMBER
                && c.adminSetLeader("nope", m4) == Clans.Result.NOT_FOUND);
        Loc w = new Loc("survival", 1, 2, 3, 0f, 0f);
        c.setWarp(m4, "base", w, 5);
        check("admin warp read/delete", c.adminWarp("alfa4", "BASE").equals(w) && c.adminDelWarp("Alfa4", "base") == Clans.Result.OK
                && c.adminWarp("Alfa4", "base") == null && c.adminDelWarp("Alfa4", "base") == Clans.Result.WARP_NOT_FOUND);
        check("admin kick", c.adminKick("Alfa4", l1) == Clans.Result.OK && c.clanOf(l1) == null && c.adminKick("Alfa4", m4) == Clans.Result.TARGET_IS_LEADER);
        // clan ban
        c.invite(m4, m3, 10); c.invite(m4, x, 10);
        check("ban leader refused", c.adminBan(m4) == Clans.Result.TARGET_IS_LEADER);
        check("ban member", c.adminBan(m3) == Clans.Result.OK && c.clanOf(m3) == null && c.isBanned(m3) && c.adminBan(m3) == Clans.Result.ALREADY_BANNED);
        check("banned cannot join or create or be invited", c.accept(m3, "Alfa4", 10) == Clans.Result.CLAN_BANNED
                && c.request(m3, "Alfa4", 10) == Clans.Result.CLAN_BANNED && c.create(m3, "Ban", "", "", 0, false, false) == Clans.Result.CLAN_BANNED
                && c.invite(m4, m3, 10) == Clans.Result.CLAN_BANNED);
        check("ban list + unban", c.bannedList().equals(java.util.List.of(m3)) && c.adminUnban(m3) == Clans.Result.OK && c.adminUnban(m3) == Clans.Result.NOT_BANNED);
        c.adminBan(m3);
        Clans again = new Clans(f, now::get);
        check("v2 persisted", again.isBanned(m3) && "Alfa4".equals(again.clanOf(m4)) && again.roleOf(m4) == Clans.Role.LEADER
                && again.millisUntilCanCreate(l1, week, true) >= 0 && again.info("Alfa4").renamedAt() > 0);
        check("admin delete", again.adminDelete("alfa4") == Clans.Result.OK && again.clanOf(m4) == null && again.adminDelete("alfa4") == Clans.Result.NOT_FOUND);
        // homes owners
        Places pl = new Places(d.resolve("places2.json"));
        UUID h = UUID.randomUUID();
        check("home owners", pl.owners().isEmpty() && pl.setHome(h, "casa", w, 5) == Places.Result.OK && pl.owners().equals(java.util.List.of(h))
                && pl.delHome(h, "casa") == Places.Result.OK && pl.owners().isEmpty());
    }
}
