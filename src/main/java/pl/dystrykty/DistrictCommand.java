package pl.dystrykty;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class DistrictCommand implements TabExecutor {

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9]+$");
    private static final List<String> SUB = List.of("stworz", "dolacz", "opusc", "info", "lista",
            "zapros", "wyrzuc", "przekaz", "rozwiaz", "tryb", "kolor", "admin");
    private static final List<String> ADMIN_SUB = List.of("limit", "maks", "rozwiaz", "wyrzuc", "przeladuj");

    private record Invite(String districtId, long expires) {
    }

    private final DystryktyPlugin plugin;
    private final DistrictManager manager;
    private final Tagger tagger;
    private final Map<UUID, Invite> invites = new HashMap<>();

    public DistrictCommand(DystryktyPlugin plugin, DistrictManager manager, Tagger tagger) {
        this.plugin = plugin;
        this.manager = manager;
        this.tagger = tagger;
    }

    private static void say(CommandSender s, String text, NamedTextColor c) {
        s.sendMessage(Component.text("[Dystrykt] ", NamedTextColor.GOLD).append(Component.text(text, c)));
    }

    private static void ok(CommandSender s, String t) {
        say(s, t, NamedTextColor.GREEN);
    }

    private static void err(CommandSender s, String t) {
        say(s, t, NamedTextColor.RED);
    }

    private void help(CommandSender s) {
        say(s, "Komendy:", NamedTextColor.YELLOW);
        String[] l = {
                "/dystrykt stworz <nazwa>  - tworzysz dystrykt",
                "/dystrykt dolacz <nazwa>  - dołączasz (otwarty lub po zaproszeniu)",
                "/dystrykt opusc  - wychodzisz z dystryktu",
                "/dystrykt info [nazwa], /dystrykt lista",
                "Dla lidera: zapros <gracz>, wyrzuc <gracz>, przekaz <gracz>, rozwiaz,",
                "  tryb <otwarty|zamkniety>, kolor <kolor>"
        };
        for (String x : l) s.sendMessage(Component.text("  " + x, NamedTextColor.GRAY));
        if (s.hasPermission("dystrykty.admin")) {
            s.sendMessage(Component.text("  Admin: /dystrykt admin <limit|maks|rozwiaz|wyrzuc|przeladuj>",
                    NamedTextColor.GRAY));
        }
    }

    private String nameOf(UUID u) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(u);
        return op.getName() != null ? op.getName() : u.toString().substring(0, 8);
    }

    private void tell(District d, Component msg) {
        for (UUID u : d.members) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.sendMessage(Component.text("[Dystrykt] ", NamedTextColor.GOLD).append(msg));
        }
    }

    private UUID memberByName(District d, String name) {
        for (UUID u : d.members) {
            if (nameOf(u).equalsIgnoreCase(name)) return u;
        }
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 0) {
            help(sender);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("admin")) {
            admin(sender, a);
            return true;
        }
        if (sub.equals("lista")) {
            if (manager.all().isEmpty()) {
                say(sender, "Nie ma jeszcze żadnych dystryktów.", NamedTextColor.YELLOW);
                return true;
            }
            for (District d : manager.all()) {
                sender.sendMessage(Component.text("  • ", NamedTextColor.GRAY)
                        .append(Component.text(d.name, Tagger.colorOf(d)))
                        .append(Component.text(" (" + d.members.size() + "/" + manager.maxOf(d) + ", "
                                + (d.open ? "otwarty" : "zamknięty") + ")", NamedTextColor.GRAY)));
            }
            return true;
        }
        if (sub.equals("info") && a.length >= 2) {
            District d = manager.get(a[1]);
            if (d == null) {
                err(sender, "Nie ma takiego dystryktu.");
                return true;
            }
            showInfo(sender, d);
            return true;
        }

        if (!(sender instanceof Player p)) {
            err(sender, "Ta komenda działa tylko w grze.");
            return true;
        }
        District mine = manager.of(p.getUniqueId());

        switch (sub) {
            case "stworz" -> {
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt stworz <nazwa>");
                    return true;
                }
                if (mine != null) {
                    err(p, "Jesteś już w dystrykcie. Najpierw: /dystrykt opusc");
                    return true;
                }
                String name = a[1];
                int min = plugin.getConfig().getInt("min-dlugosc-nazwy", 2);
                int max = plugin.getConfig().getInt("max-dlugosc-nazwy", 8);
                if (!NAME.matcher(name).matches() || name.length() < min || name.length() > max) {
                    err(p, "Nazwa: tylko litery (bez polskich znaków) i cyfry, długość " + min + "-" + max + ".");
                    return true;
                }
                if (manager.get(name) != null) {
                    err(p, "Dystrykt o takiej nazwie już istnieje.");
                    return true;
                }
                District d = new District(name, p.getUniqueId());
                manager.create(d);
                tagger.refresh(p);
                ok(p, "Utworzono dystrykt " + name + "! Limit graczy: " + manager.maxOf(d) + ".");
            }
            case "dolacz" -> {
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt dolacz <nazwa>");
                    return true;
                }
                if (mine != null) {
                    err(p, "Jesteś już w dystrykcie.");
                    return true;
                }
                District d = manager.get(a[1]);
                if (d == null) {
                    err(p, "Nie ma takiego dystryktu.");
                    return true;
                }
                Invite inv = invites.get(p.getUniqueId());
                boolean invited = inv != null && inv.districtId().equals(d.id)
                        && inv.expires() > System.currentTimeMillis();
                if (!d.open && !invited) {
                    err(p, "Ten dystrykt jest zamknięty. Potrzebujesz zaproszenia od lidera.");
                    return true;
                }
                if (manager.isFull(d)) {
                    err(p, "Dystrykt jest pełny (" + d.members.size() + "/" + manager.maxOf(d) + ").");
                    return true;
                }
                invites.remove(p.getUniqueId());
                manager.addMember(d, p.getUniqueId());
                tagger.refresh(p);
                ok(p, "Dołączyłeś do dystryktu " + d.name + ".");
                tell(d, Component.text(p.getName() + " dołączył do dystryktu.", NamedTextColor.GREEN));
            }
            case "opusc" -> {
                if (mine == null) {
                    err(p, "Nie jesteś w żadnym dystrykcie.");
                    return true;
                }
                if (mine.leader.equals(p.getUniqueId())) {
                    if (mine.members.size() == 1) {
                        manager.disband(mine);
                        tagger.refresh(p);
                        ok(p, "Byłeś jedynym członkiem, więc dystrykt został rozwiązany.");
                    } else {
                        err(p, "Jesteś liderem. Przekaż przywództwo (/dystrykt przekaz <gracz>) albo rozwiąż dystrykt.");
                    }
                    return true;
                }
                manager.removeMember(mine, p.getUniqueId());
                tagger.refresh(p);
                ok(p, "Opuściłeś dystrykt " + mine.name + ".");
                tell(mine, Component.text(p.getName() + " opuścił dystrykt.", NamedTextColor.YELLOW));
            }
            case "info" -> {
                if (mine == null) {
                    err(p, "Nie jesteś w dystrykcie. Podaj nazwę: /dystrykt info <nazwa>");
                    return true;
                }
                showInfo(p, mine);
            }
            case "zapros" -> {
                if (!requireLeader(p, mine)) return true;
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt zapros <gracz>");
                    return true;
                }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) {
                    err(p, "Tego gracza nie ma online.");
                    return true;
                }
                if (manager.of(t.getUniqueId()) != null) {
                    err(p, "Ten gracz jest już w dystrykcie.");
                    return true;
                }
                if (manager.isFull(mine)) {
                    err(p, "Dystrykt jest pełny.");
                    return true;
                }
                int sec = plugin.getConfig().getInt("zaproszenie-sekundy", 60);
                invites.put(t.getUniqueId(), new Invite(mine.id, System.currentTimeMillis() + sec * 1000L));
                ok(p, "Wysłano zaproszenie do " + t.getName() + ".");
                t.sendMessage(Component.text("[Dystrykt] ", NamedTextColor.GOLD)
                        .append(Component.text(p.getName() + " zaprasza Cię do dystryktu " + mine.name + ". ",
                                NamedTextColor.YELLOW))
                        .append(Component.text("[KLIKNIJ, ABY DOŁĄCZYĆ]", NamedTextColor.GREEN)
                                .clickEvent(ClickEvent.runCommand("/dystrykt dolacz " + mine.name))));
            }
            case "wyrzuc" -> {
                if (!requireLeader(p, mine)) return true;
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt wyrzuc <gracz>");
                    return true;
                }
                UUID t = memberByName(mine, a[1]);
                if (t == null) {
                    err(p, "Tego gracza nie ma w Twoim dystrykcie.");
                    return true;
                }
                if (t.equals(p.getUniqueId())) {
                    err(p, "Nie możesz wyrzucić siebie. Użyj /dystrykt opusc.");
                    return true;
                }
                manager.removeMember(mine, t);
                Player tp = Bukkit.getPlayer(t);
                if (tp != null) {
                    tagger.refresh(tp);
                    say(tp, "Zostałeś wyrzucony z dystryktu " + mine.name + ".", NamedTextColor.RED);
                }
                ok(p, "Wyrzucono " + a[1] + ".");
            }
            case "przekaz" -> {
                if (!requireLeader(p, mine)) return true;
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt przekaz <gracz>");
                    return true;
                }
                UUID t = memberByName(mine, a[1]);
                if (t == null || t.equals(p.getUniqueId())) {
                    err(p, "Podaj innego członka swojego dystryktu.");
                    return true;
                }
                mine.leader = t;
                manager.save();
                tell(mine, Component.text(nameOf(t) + " jest teraz liderem dystryktu.", NamedTextColor.YELLOW));
            }
            case "rozwiaz" -> {
                if (!requireLeader(p, mine)) return true;
                District d = mine;
                tell(d, Component.text("Dystrykt został rozwiązany przez lidera.", NamedTextColor.RED));
                List<UUID> ms = new ArrayList<>(d.members);
                manager.disband(d);
                for (UUID u : ms) {
                    Player mp = Bukkit.getPlayer(u);
                    if (mp != null) tagger.refresh(mp);
                }
            }
            case "tryb" -> {
                if (!requireLeader(p, mine)) return true;
                if (a.length < 2) {
                    err(p, "Użyj: /dystrykt tryb <otwarty|zamkniety>");
                    return true;
                }
                String v = a[1].toLowerCase(Locale.ROOT);
                if (v.equals("otwarty")) {
                    mine.open = true;
                } else if (v.equals("zamkniety")) {
                    mine.open = false;
                } else {
                    err(p, "Użyj: otwarty lub zamkniety.");
                    return true;
                }
                manager.save();
                ok(p, "Dystrykt jest teraz " + (mine.open ? "otwarty (każdy może dołączyć)."
                        : "zamknięty (tylko po zaproszeniu)."));
            }
            case "kolor" -> {
                if (!requireLeader(p, mine)) return true;
                if (a.length < 2 || !Tagger.COLORS.containsKey(a[1].toLowerCase(Locale.ROOT))) {
                    err(p, "Dostępne kolory: " + String.join(", ", Tagger.COLORS.keySet()));
                    return true;
                }
                mine.color = a[1].toLowerCase(Locale.ROOT);
                manager.save();
                tagger.refreshDistrict(mine);
                ok(p, "Zmieniono kolor tagu.");
            }
            default -> help(p);
        }
        return true;
    }

    private boolean requireLeader(Player p, District d) {
        if (d == null) {
            err(p, "Nie jesteś w żadnym dystrykcie.");
            return false;
        }
        if (!d.leader.equals(p.getUniqueId())) {
            err(p, "Tylko lider dystryktu może to zrobić.");
            return false;
        }
        return true;
    }

    private void showInfo(CommandSender s, District d) {
        s.sendMessage(Component.text("[Dystrykt] ", NamedTextColor.GOLD)
                .append(Component.text(d.name, Tagger.colorOf(d)))
                .append(Component.text(" - graczy " + d.members.size() + "/" + manager.maxOf(d) + ", "
                        + (d.open ? "otwarty" : "zamknięty"), NamedTextColor.GRAY)));
        List<String> names = new ArrayList<>();
        for (UUID u : d.members) {
            names.add(nameOf(u) + (u.equals(d.leader) ? " (lider)" : ""));
        }
        s.sendMessage(Component.text("  Członkowie: " + String.join(", ", names), NamedTextColor.GRAY));
    }

    private void admin(CommandSender sender, String[] a) {
        if (!sender.hasPermission("dystrykty.admin")) {
            err(sender, "Nie masz uprawnień.");
            return;
        }
        if (a.length < 2) {
            say(sender, "Admin: limit <liczba> | maks <dystrykt> <liczba|0> | rozwiaz <dystrykt> | "
                    + "wyrzuc <gracz> | przeladuj", NamedTextColor.YELLOW);
            return;
        }
        String sub = a[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "limit" -> {
                Integer n = a.length >= 3 ? parse(a[2]) : null;
                if (n == null || n < 1) {
                    err(sender, "Użyj: /dystrykt admin limit <liczba większa od 0>");
                    return;
                }
                plugin.getConfig().set("max-graczy", n);
                plugin.saveConfig();
                ok(sender, "Domyślny limit graczy w dystrykcie: " + n
                        + " (dystrykty z własnym limitem go nie zmieniają).");
            }
            case "maks" -> {
                Integer n = a.length >= 4 ? parse(a[3]) : null;
                District d = a.length >= 3 ? manager.get(a[2]) : null;
                if (d == null || n == null || n < 0) {
                    err(sender, "Użyj: /dystrykt admin maks <dystrykt> <liczba> (0 = limit domyślny)");
                    return;
                }
                d.maxOverride = n;
                manager.save();
                ok(sender, "Limit dla " + d.name + ": " + manager.maxOf(d) + ".");
            }
            case "rozwiaz" -> {
                District d = a.length >= 3 ? manager.get(a[2]) : null;
                if (d == null) {
                    err(sender, "Użyj: /dystrykt admin rozwiaz <dystrykt>");
                    return;
                }
                List<UUID> ms = new ArrayList<>(d.members);
                manager.disband(d);
                for (UUID u : ms) {
                    Player mp = Bukkit.getPlayer(u);
                    if (mp != null) {
                        tagger.refresh(mp);
                        say(mp, "Twój dystrykt został rozwiązany przez admina.", NamedTextColor.RED);
                    }
                }
                ok(sender, "Rozwiązano dystrykt " + d.name + ".");
            }
            case "wyrzuc" -> {
                if (a.length < 3) {
                    err(sender, "Użyj: /dystrykt admin wyrzuc <gracz>");
                    return;
                }
                for (District d : manager.all()) {
                    UUID u = memberByName(d, a[2]);
                    if (u == null) continue;
                    if (u.equals(d.leader) && d.members.size() > 1) {
                        err(sender, "To lider. Najpierw przekaż przywództwo lub rozwiąż dystrykt.");
                        return;
                    }
                    if (d.members.size() == 1) {
                        manager.disband(d);
                    } else {
                        manager.removeMember(d, u);
                    }
                    Player tp = Bukkit.getPlayer(u);
                    if (tp != null) tagger.refresh(tp);
                    ok(sender, "Usunięto gracza " + a[2] + " z dystryktu " + d.name + ".");
                    return;
                }
                err(sender, "Tego gracza nie ma w żadnym dystrykcie.");
            }
            case "przeladuj" -> {
                plugin.reloadConfig();
                manager.load();
                for (Player p : Bukkit.getOnlinePlayers()) tagger.refresh(p);
                ok(sender, "Przeładowano.");
            }
            default -> err(sender, "Nieznana komenda admina.");
        }
    }

    private static Integer parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (String s : SUB) {
                if (s.equals("admin") && !sender.hasPermission("dystrykty.admin")) continue;
                if (s.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (a.length == 2) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            String pre = a[1].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "dolacz", "info" -> {
                    for (District d : manager.all()) if (d.id.startsWith(pre)) out.add(d.name);
                }
                case "zapros" -> {
                    for (Player p : Bukkit.getOnlinePlayers())
                        if (p.getName().toLowerCase(Locale.ROOT).startsWith(pre)) out.add(p.getName());
                }
                case "wyrzuc", "przekaz" -> {
                    if (sender instanceof Player p) {
                        District d = manager.of(p.getUniqueId());
                        if (d != null) for (UUID u : d.members)
                            if (nameOf(u).toLowerCase(Locale.ROOT).startsWith(pre)) out.add(nameOf(u));
                    }
                }
                case "tryb" -> {
                    out.add("otwarty");
                    out.add("zamkniety");
                }
                case "kolor" -> {
                    for (String c : Tagger.COLORS.keySet()) if (c.startsWith(pre)) out.add(c);
                }
                case "admin" -> {
                    if (sender.hasPermission("dystrykty.admin"))
                        for (String s : ADMIN_SUB) if (s.startsWith(pre)) out.add(s);
                }
                default -> {
                }
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("admin")
                && (a[1].equalsIgnoreCase("maks") || a[1].equalsIgnoreCase("rozwiaz"))) {
            for (District d : manager.all()) if (d.id.startsWith(a[2].toLowerCase(Locale.ROOT))) out.add(d.name);
        }
        return out;
    }
}
