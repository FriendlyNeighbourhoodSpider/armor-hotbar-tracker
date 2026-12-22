package local.kitwatch;

import java.util.*;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

/** Snapshots only. No entity references survive a player leaving range. */
final class PlayerLog {
    static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
        EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND);
    record Entry(EquipmentSlot slot, ItemStack stack, long when) {}
    static final class Counter {
        int uses;
        ItemStack last = ItemStack.EMPTY;
    }

    // Remote equipment updates have no hotbar index. Keep a stable, per-player
    // reconstruction and use observation order to break ties within one tick.
    final Entry[] hotbar = new Entry[9];
    int selectedSlot = -1;
    private final long[] lastHeld = new long[hotbar.length];
    private long sequence, lastMainSeen;

    final UUID id;
    String name;
    private String display = "", tabName = "";
    private long refreshNames;
    SkinTextures skin;
    float distance;
    long lastSeen;
    boolean nearby;
    final Map<EquipmentSlot, ItemStack> current = new EnumMap<>(EquipmentSlot.class);
    final List<Entry> armor = new ArrayList<>(), held = new ArrayList<>();
    final Map<Supply,Counter> counters = new EnumMap<>(Supply.class);
    private ItemStack using = ItemStack.EMPTY;
    private Hand hand;
    private int elapsed, duration;
    private int entityId = Integer.MIN_VALUE;

    PlayerLog(UUID id) {
        this.id = id;
        for (Supply type : Supply.values()) counters.put(type, new Counter());
    }

    // A server can leave a player-shaped entity with only color codes or invisible
    // characters in its profile. It must not create a row or renew a real player's timer.
    static String visibleName(String raw) {
        if (raw == null) return "";
        String value = (raw.indexOf('\u00a7') < 0 ? raw : Formatting.strip(raw)).strip();
        for (int i=0; i<value.length();) {
            int cp=value.codePointAt(i);
            i+=Character.charCount(cp);
            if (cp >= 33 && cp <= 126) return value;
            if (Character.isSpaceChar(cp) || Character.isISOControl(cp)
                    || cp==0x2800 || cp==0x3164 || cp==0xFFA0 || cp==0x115F || cp==0x1160) continue;
            switch (Character.getType(cp)) {
                case Character.FORMAT, Character.NON_SPACING_MARK, Character.ENCLOSING_MARK -> {}
                default -> { return value; }
            }
        }
        return "";
    }

    void arrive(OtherClientPlayerEntity player, String profileName, float blocks, long now, ClientPlayNetworkHandler session) {
        if (!nearby || entityId != player.getId()) {
            using = ItemStack.EMPTY;
            entityId = player.getId();
            refreshNames = 0;
        }
        lastSeen = now;
        distance = blocks;
        nearby = true;
        name = profileName;
        skin = player.getSkin();
        // Keep the last visible aliases for Away. The list entry is already cached by Minecraft.
        if (now >= refreshNames) {
            var entry = session == null ? null : session.getPlayerListEntry(id);
            display = alias(player.getDisplayName());
            tabName = alias(entry == null ? null : entry.getDisplayName());
            refreshNames = now + 1000;
        }
    }

    private String alias(Text text) {
        if (text == null) return "";
        String value = visibleName(text.getString());
        return value.equalsIgnoreCase(name) ? "" : value;
    }

    String match(String query) {
        if (skin == null || name == null || name.isBlank()) return null;
        if (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)) return name;
        if (tabName.toLowerCase(Locale.ROOT).contains(query)) return tabName;
        if (display.toLowerCase(Locale.ROOT).contains(query)) return display;
        return null;
    }

    void leave() {
        nearby = false;
        using = ItemStack.EMPTY;
    }

    private static boolean samePiece(ItemStack a, ItemStack b) {
        if (ItemStack.areItemsAndComponentsEqual(a, b)) return true;
        if (!ItemStack.areItemsEqual(a,b) || !a.isDamageable() || !b.isDamageable()) return false;
        // Don't turn each point of durability loss into a new equipment change.
        ItemStack adjusted = a.copy();
        adjusted.set(DataComponentTypes.DAMAGE, b.getDamage());
        return ItemStack.areItemsAndComponentsEqual(adjusted, b);
    }

    private void updateHotbar(ItemStack stack, long now) {
        if (selectedSlot >= 0) {
            // The player may have switched while away. Stamp the previous stack
            // with the last actual sighting, not the time of the new observation.
            var previous = hotbar[selectedSlot];
            hotbar[selectedSlot] = new Entry(previous.slot(), previous.stack(), lastMainSeen);
        }
        lastMainSeen = now;
        if (stack.isEmpty()) {
            selectedSlot = -1;
            return;
        }
        int index = 0;
        for (int i = 0; i < hotbar.length; i++) {
            // Slots fill left to right and are only cleared with the whole log.
            if (hotbar[i] == null || samePiece(hotbar[i].stack(), stack)) {
                index = i;
                break;
            }
            if (lastHeld[i] < lastHeld[index]) index = i;
        }
        hotbar[index] = new Entry(EquipmentSlot.MAINHAND, stack, now);
        lastHeld[index] = ++sequence;
        selectedSlot = index;
    }

    void observe(EquipmentSlot slot, ItemStack stack, long now) {
        ItemStack old = current.getOrDefault(slot, ItemStack.EMPTY);
        if (ItemStack.areEqual(old, stack)) {
            if (slot == EquipmentSlot.MAINHAND) lastMainSeen = now;
            return;
        }
        boolean inHand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
        boolean same = !old.isEmpty() && !stack.isEmpty() && samePiece(old, stack);
        ItemStack copy = stack.copy();
        current.put(slot, copy);
        if (slot == EquipmentSlot.MAINHAND) updateHotbar(copy, now);
        if (inHand) {
            if (copy.isEmpty()) return;
            for (Supply type : Supply.types(copy)) counters.get(type).last = copy;
            if (same && old.getCount() == copy.getCount()) return;
            add(held, new Entry(slot, copy, now), 512);
        } else if (!old.isEmpty() && !same) {
            add(armor, new Entry(slot, old, now), 128);
        }
    }

    private static void add(List<Entry> history, Entry entry, int limit) {
        if (history.size() >= limit) history.remove(history.size() - 1);
        history.add(0, entry);
    }

    void count(ItemStack stack) {
        for (Supply type : Supply.types(stack)) counters.get(type).uses++;
    }

    void watchUse(OtherClientPlayerEntity p) {
        ItemStack active = p.isUsingItem() ? p.getActiveItem() : ItemStack.EMPTY;
        if (active.isEmpty() || !Supply.edible(active)) {
            use(ItemStack.EMPTY, null, 0, 0);
        } else {
            use(active, p.getActiveHand(), p.getItemUseTime(), active.getMaxUseTime(p));
        }
    }

    void use(ItemStack active, Hand activeHand, int ticks, int maxTicks) {
        boolean same = !using.isEmpty() && hand == activeHand && ticks >= elapsed
            && ItemStack.areItemsAndComponentsEqual(using, active);
        if (!same) {
            // Remote item-use flags can end a tick or two before the local countdown.
            if (!using.isEmpty() && duration > 0 && elapsed >= Math.max(1, duration - 2)) count(using);
            using = active.copy();
            hand = activeHand;
            duration = maxTicks;
        }
        elapsed = ticks;
    }

    void finishUse() {
        if (!using.isEmpty()) count(using);
        using = ItemStack.EMPTY;
    }
}
