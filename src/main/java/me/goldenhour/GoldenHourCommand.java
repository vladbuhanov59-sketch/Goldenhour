package me.goldenhour;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class GoldenHourCommand implements TabExecutor {

    private static final String PERM = "goldenhour.admin";

    private final GoldenHourPlugin plugin;
    private final GoldenHourManager manager;

    public GoldenHourCommand(GoldenHourPlugin plugin, GoldenHourManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERM)) {
            msg(sender, "У вас нет прав.", NamedTextColor.RED);
            return true;
        }
        if (args.length == 0) {
            msg(sender, "/" + label + " force - включить/выключить золотой час принудительно (для проверки)", NamedTextColor.YELLOW);
            msg(sender, "/" + label + " status - состояние в вашем мире", NamedTextColor.YELLOW);
            msg(sender, "/" + label + " reload - перезагрузить конфиг", NamedTextColor.YELLOW);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "force" -> {
                boolean now = manager.toggleForced();
                msg(sender, "Золотой час (принудительно): " + (now ? "включён" : "выключен"),
                        now ? NamedTextColor.GOLD : NamedTextColor.YELLOW);
            }
            case "status" -> {
                if (sender instanceof Player p) {
                    World w = p.getWorld();
                    boolean active = manager.isActive(w);
                    msg(sender, "Мир " + w.getName() + ": золотой час " + (active ? "идёт" : "не идёт")
                            + " (время " + w.getTime() + ", принудительно: " + (manager.isForced() ? "да" : "нет") + ")",
                            active ? NamedTextColor.GOLD : NamedTextColor.GRAY);
                } else {
                    msg(sender, "Принудительно: " + (manager.isForced() ? "да" : "нет"), NamedTextColor.GRAY);
                }
            }
            case "reload" -> {
                plugin.reloadAll();
                msg(sender, "Конфиг перезагружен.", NamedTextColor.GREEN);
            }
            default -> msg(sender, "Неизвестная подкоманда. Доступно: force, status, reload.", NamedTextColor.RED);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERM) || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : List.of("force", "status", "reload")) {
            if (o.startsWith(prefix)) {
                out.add(o);
            }
        }
        return out;
    }

    private static void msg(CommandSender s, String text, NamedTextColor color) {
        s.sendMessage(Component.text(text, color));
    }
}
