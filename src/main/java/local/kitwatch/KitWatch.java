package local.kitwatch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityStatuses;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ChunkFilter;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

public final class KitWatch {
    private static KeyBinding key;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kitwatch-timeout.txt");
    static final Roster roster = new Roster();
    static boolean saveError;
    private static boolean enabled = true;
    private static ClientPlayNetworkHandler session;
    private static final Set<UUID> present = new HashSet<>();
    private static final Map<Integer,Pending> potions = new HashMap<>();
    private record Pending(UUID projectile, PlayerLog owner, long expires) {}

    static {
        try {
            if (Files.exists(FILE)) {
                var lines = Files.readAllLines(FILE);
                if (!lines.isEmpty()) roster.minutes = parse(lines.getFirst());
                // Earlier versions stored just the timeout.
                enabled = lines.size() < 2 || !"off".equalsIgnoreCase(lines.get(1).strip());
            }
        } catch (IOException | SecurityException ex) { saveError = true; }
    }

    static int parse(String value) {
        return switch (value.strip()) { case "1" -> 1; case "10" -> 10; default -> 5; };
    }

    public static boolean enabled() { return enabled; }

    static void toggle() {
        enabled = !enabled;
        clear();
        save();
    }

    static void cycle() {
        long now = Util.getMeasuringTimeMs();
        // Extending the timer must not revive rows that have already expired.
        roster.expireAway(now);
        roster.minutes = switch (roster.minutes) { case 1 -> 5; case 5 -> 10; default -> 1; };
        roster.expireAway(now);
        save();
    }

    private static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, roster.minutes + "\n" + (enabled ? "on" : "off") + "\n");
            saveError = false;
        } catch (IOException | SecurityException ex) { saveError = true; }
    }

    public static KeyBinding openScreenKey() {
        if (key == null) key = new KeyBinding("key.kitwatch.open", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_Y, KeyBinding.Category.MISC);
        return key;
    }

    public static void clear() {
        session = null;
        present.clear();
        potions.clear();
        roster.clear();
    }

    private static void session(MinecraftClient client) {
        if (session != client.getNetworkHandler()) {
            clear();
            session = client.getNetworkHandler();
        }
    }

    private static PlayerLog visible(MinecraftClient mc, Entity entity, long now) {
        if (!(entity instanceof OtherClientPlayerEntity p) || mc.player == null || mc.world == null
                || p.getEntityWorld() != mc.world || p.isRemoved() || p.isSpectator()) return null;
        var center = mc.player.getChunkPos();
        var target = p.getChunkPos();
        if (!ChunkFilter.isWithinDistance(center.x, center.z, mc.options.getClampedViewDistance(),
                target.x, target.z, false) || !p.shouldRender(mc.player.squaredDistanceTo(p))) return null;
        // A projectile can still point at an entity the client world has unloaded.
        if (mc.world.getEntityById(p.getId()) != p) return null;
        String name = PlayerLog.visibleName(p.getGameProfile().name());
        if (name.isEmpty()) return null;
        PlayerLog log = roster.enter(p.getUuid(), now);
        log.arrive(p, name, mc.player.distanceTo(p), now, session);
        return log;
    }

    private static void snapshot(PlayerLog log, OtherClientPlayerEntity p, long now) {
        for (var slot : PlayerLog.SLOTS) log.observe(slot, p.getEquippedStack(slot), now);
    }

    public static void tick(MinecraftClient mc) {
        boolean open = false;
        while (key != null && key.wasPressed()) open = true;
        if (enabled) observeWorld(mc);
        if (open && mc.world != null && mc.player != null && mc.currentScreen == null && mc.isWindowFocused())
            mc.setScreen(new KitScreen());
    }

    private static void observeWorld(MinecraftClient mc) {
        session(mc);
        if (mc.world == null || mc.player == null) {
            if (session == null) clear();
            return;
        }
        long now = Util.getMeasuringTimeMs();
        present.clear();
        for (var entity : mc.world.getPlayers()) {
            if (!(entity instanceof OtherClientPlayerEntity p)) continue;
            PlayerLog log = visible(mc, p, now);
            if (log == null) continue;
            present.add(log.id);
            snapshot(log, p, now);
            log.watchUse(p);
        }
        roster.removeAbsent(present, now);
        potions.values().removeIf(p -> p.expires <= now || !p.owner.nearby);
    }

    // Read the equipment immediately after vanilla applies it, including multiple changes in one tick.
    public static void equipped(ClientWorld world, int id) {
        if (!enabled) return;
        var mc = MinecraftClient.getInstance();
        if (world == null || mc.world != world || !(world.getEntityById(id) instanceof OtherClientPlayerEntity p)) return;
        session(mc);
        long now = Util.getMeasuringTimeMs();
        PlayerLog log = visible(mc, p, now);
        if (log != null) snapshot(log,p,now);
    }

    public static void status(ClientWorld world, Entity entity, byte status) {
        if (!enabled) return;
        if (entity == null || world == null || MinecraftClient.getInstance().world != world) return;
        if (status == EntityStatuses.SWAP_HANDS) equipped(world, entity.getId());
        if (status == EntityStatuses.CONSUME_ITEM && entity instanceof OtherClientPlayerEntity) {
            PlayerLog log = roster.logs.get(entity.getUuid());
            if (log != null && log.nearby) log.finishUse();
        }
    }

    public static void spawn(ClientWorld world, int id) {
        if (!enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (world == null || world != mc.world) return;
        Entity entity = world.getEntityById(id);
        if (!(entity instanceof EnderPearlEntity || entity instanceof PotionEntity)) return;
        session(mc);
        long now = Util.getMeasuringTimeMs();
        var projectile = (net.minecraft.entity.projectile.ProjectileEntity)entity;
        PlayerLog owner = visible(mc, projectile.getOwner(), now);
        if (owner == null || !roster.newProjectile(entity.getUuid(), now)) return;
        if (entity instanceof EnderPearlEntity) owner.counters.get(Supply.PEARL).uses++;
        else {
            // The thrown stack is normally supplied by the metadata update after spawn.
            potions.put(id, new Pending(entity.getUuid(), owner, now + 2000));
            metadata(world,id);
        }
    }

    public static void metadata(ClientWorld world, int id) {
        if (!enabled) return;
        Pending pending = potions.get(id);
        if (pending == null || world == null || world != MinecraftClient.getInstance().world) return;
        if (!(world.getEntityById(id) instanceof PotionEntity potion)
                || !potion.getUuid().equals(pending.projectile) || pending.expires <= Util.getMeasuringTimeMs()
                || !pending.owner.nearby || roster.logs.get(pending.owner.id) != pending.owner) {
            potions.remove(id);
            return;
        }
        ItemStack stack = potion.getStack();
        if (Supply.thrown(stack) && !Supply.types(stack).isEmpty()) {
            pending.owner.count(stack);
            potions.remove(id);
        }
    }

    private KitWatch() {}
}
