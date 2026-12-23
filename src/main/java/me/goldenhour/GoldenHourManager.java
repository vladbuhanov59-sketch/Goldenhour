package me.goldenhour;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vex;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Золотой час: в конце дня небо остаётся закатным, в воздухе плывут золотые частицы,
 * звучит тихая мелодия. Эффекты видит только игрок под открытым небом.
 */
public final class GoldenHourManager {

    private static final String NOTE_SOUND = "minecraft:block.note_block.chime";
    /** Мажорная пентатоника, две октавы по высоте тона. */
    private static final double[] SCALE = {0.749, 0.841, 1.0, 1.122, 1.26, 1.498, 1.682, 2.0};

    private final GoldenHourPlugin plugin;

    private final Set<UUID> activeWorlds = new HashSet<>();
    /** Время неба, которое сейчас показано игроку (для плавного перехода). */
    private final Map<UUID, Long> shownTime = new HashMap<>();

    private boolean forced = false;
    private long runCounter = 0;
    private int noteIndex = 3;

    // --- настройки ---
    private boolean enabled;
    private long startTick;
    private long endTick;
    private boolean skipRain;
    private Set<String> worlds = new HashSet<>();
    private boolean announce;
    private Component announceText;
    private boolean skyTint;
    private long skyTime;
    private long fadeSpeed;
    private int particlesPerPlayer;
    private double particleRadius;
    private boolean noteEnabled;
    private float noteVolume;
    private boolean wispsEnabled;
    private String wispTag;
    private boolean wispsGlow;
    private boolean wispsRise;
    private int wispsMaxHeight;

    public GoldenHourManager(GoldenHourPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration c = plugin.getConfig();
        enabled = c.getBoolean("enabled", true);
        startTick = c.getLong("start-tick", 10000);
        endTick = c.getLong("end-tick", 12800);
        skipRain = c.getBoolean("skip-when-raining", true);
        worlds = new HashSet<>(c.getStringList("worlds"));
        announce = c.getBoolean("announce", true);
        announceText = Component.text(c.getString("announce-text", "✦ Золотой час"), NamedTextColor.GOLD);
        skyTint = c.getBoolean("sky-tint", true);
        skyTime = c.getLong("sky-time", 12400);
        fadeSpeed = Math.max(1, c.getLong("fade-speed", 80));
        particlesPerPlayer = Math.max(0, c.getInt("particles-per-player", 8));
        particleRadius = Math.max(2, c.getDouble("particle-radius", 12));
        noteEnabled = c.getBoolean("note-enabled", true);
        noteVolume = (float) c.getDouble("note-volume", 0.35);
        wispsEnabled = c.getBoolean("wisps.enabled", true);
        wispTag = c.getString("wisps.tag", "Whisp");
        wispsGlow = c.getBoolean("wisps.glow", true);
        wispsRise = c.getBoolean("wisps.rise", true);
        wispsMaxHeight = Math.max(2, c.getInt("wisps.rise-max-height", 7));
    }

    public boolean isActive(World world) {
        return activeWorlds.contains(world.getUID());
    }

    public boolean isForced() {
        return forced;
    }

    /** Для проверки админом: включает золотой час сразу, независимо от времени суток. */
    public boolean toggleForced() {
        forced = !forced;
        return forced;
    }

    /** Вернуть всем игрокам обычное небо (при выключении плагина). */
    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (shownTime.containsKey(p.getUniqueId())) {
                p.resetPlayerTime();
            }
        }
        shownTime.clear();
        activeWorlds.clear();
    }

    // ------------------------------------------------------------------

    /** Вызывается каждые 10 тиков. */
    public void tick() {
        runCounter++;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (World w : Bukkit.getWorlds()) {
            boolean active = shouldBeActive(w);
            boolean was = activeWorlds.contains(w.getUID());
            if (active && !was) {
                activeWorlds.add(w.getUID());
                announceStart(w);
            } else if (!active && was) {
                activeWorlds.remove(w.getUID());
            }

            boolean playNote = active && noteEnabled && runCounter % 6 == 0 && rnd.nextDouble() < 0.7;
            float pitch = playNote ? nextPitch() : 1f;

            for (Player p : w.getPlayers()) {
                boolean show = active && outdoors(p);
                if (skyTint) {
                    updateSky(p, w, show);
                }
                if (show) {
                    particles(p);
                    if (playNote) {
                        p.playSound(p.getLocation(), NOTE_SOUND, SoundCategory.AMBIENT, noteVolume, pitch);
                    }
                }
            }

            if (active && wispsEnabled) {
                affectWisps(w);
            }
        }
    }

    private boolean shouldBeActive(World w) {
        if (!enabled && !forced) {
            return false;
        }
        boolean allowed = worlds.isEmpty()
                ? w.getEnvironment() == World.Environment.NORMAL
                : worlds.contains(w.getName());
        if (!allowed) {
            return false;
        }
        if (forced) {
            return true;
        }
        long t = w.getTime();
        if (t < startTick || t >= endTick) {
            return false;
        }
        return !(skipRain && w.hasStorm());
    }

    private boolean outdoors(Player p) {
        return p.getLocation().getBlock().getLightFromSky() >= 12;
    }

    private void announceStart(World w) {
        if (!announce) {
            return;
        }
        for (Player p : w.getPlayers()) {
            p.sendActionBar(announceText);
        }
    }

    private void particles(Player p) {
        if (particlesPerPlayer <= 0) {
            return;
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Location base = p.getLocation();
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 200, 90), 1.2f);

        for (int i = 0; i < particlesPerPlayer; i++) {
            Location l = base.clone().add(
                    rnd.nextDouble(-particleRadius, particleRadius),
                    rnd.nextDouble(0.5, 6),
                    rnd.nextDouble(-particleRadius, particleRadius));
            p.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, gold);
        }
        for (int i = 0; i < 2; i++) {
            Location l = base.clone().add(
                    rnd.nextDouble(-particleRadius, particleRadius),
                    rnd.nextDouble(0.5, 5),
                    rnd.nextDouble(-particleRadius, particleRadius));
            p.spawnParticle(Particle.END_ROD, l, 1, 0.2, 0.2, 0.2, 0.005);
        }
    }

    private float nextPitch() {
        noteIndex = Math.max(0, Math.min(SCALE.length - 1, noteIndex + ThreadLocalRandom.current().nextInt(-2, 3)));
        return (float) SCALE[noteIndex];
    }

    /** Виспы (существа с тегом из конфига) светятся и мягко поднимаются выше над землёй. */
    private void affectWisps(World w) {
        if (!wispsGlow && !wispsRise) {
            return;
        }
        for (Entity e : w.getEntitiesByClasses(Allay.class, Vex.class)) {
            if (!e.getScoreboardTags().contains(wispTag)) {
                continue;
            }
            Location loc = e.getLocation();
            if (wispsGlow) {
                w.spawnParticle(Particle.END_ROD, loc, 3, 0.3, 0.3, 0.3, 0.01);
            }
            if (wispsRise) {
                int ground = w.getHighestBlockYAt(loc);
                if (loc.getY() - ground < wispsMaxHeight) {
                    e.setVelocity(e.getVelocity().add(new Vector(0, 0.08, 0)));
                }
            }
        }
    }

    /** Плавно ведёт небо игрока к закату и обратно к реальному времени. */
    private void updateSky(Player p, World w, boolean tint) {
        UUID id = p.getUniqueId();
        Long shown = shownTime.get(id);

        if (tint) {
            long current = shown == null ? w.getTime() : shown;
            long next = approach(current, skyTime, fadeSpeed);
            shownTime.put(id, next);
            p.setPlayerTime(next, false);
        } else if (shown != null) {
            long real = w.getTime();
            long next = approach(shown, real, fadeSpeed);
            if (next == real) {
                shownTime.remove(id);
                p.resetPlayerTime();
            } else {
                shownTime.put(id, next);
                p.setPlayerTime(next, false);
            }
        }
    }

    private static long approach(long current, long target, long step) {
        if (current < target) {
            return Math.min(target, current + step);
        }
        return Math.max(target, current - step);
    }
}
