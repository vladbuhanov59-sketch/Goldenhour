package me.goldenhour;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class GoldenHourPlugin extends JavaPlugin {

    private GoldenHourManager manager;
    private BukkitTask task;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new GoldenHourManager(this);

        PluginCommand cmd = getCommand("goldenhour");
        if (cmd != null) {
            GoldenHourCommand handler = new GoldenHourCommand(this, manager);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        task = getServer().getScheduler().runTaskTimer(this, manager::tick, 40L, 10L);
    }

    @Override
    public void onDisable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (manager != null) {
            manager.shutdown();
        }
    }

    public void reloadAll() {
        reloadConfig();
        manager.reload();
    }
}
