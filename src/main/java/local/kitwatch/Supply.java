package local.kitwatch;

import java.util.EnumSet;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;

enum Supply {
    PEARL("Ender pearl"), APPLE("Golden apple"), ENCHANTED("Ench. apple"),
    STRENGTH("Strength"), SPEED("Speed"), HEALTH("Healing");

    final String label;
    Supply(String label) { this.label = label; }

    ItemStack icon() {
        return switch (this) {
            case PEARL -> new ItemStack(Items.ENDER_PEARL);
            case APPLE -> new ItemStack(Items.GOLDEN_APPLE);
            case ENCHANTED -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
            case STRENGTH -> PotionContentsComponent.createStack(Items.POTION, Potions.STRENGTH);
            case SPEED -> PotionContentsComponent.createStack(Items.POTION, Potions.SWIFTNESS);
            case HEALTH -> PotionContentsComponent.createStack(Items.POTION, Potions.HEALING);
        };
    }

    static boolean thrown(ItemStack stack) {
        return stack.isOf(Items.SPLASH_POTION) || stack.isOf(Items.LINGERING_POTION);
    }

    static boolean edible(ItemStack stack) {
        return stack.isOf(Items.GOLDEN_APPLE) || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)
            || stack.isOf(Items.POTION);
    }

    static EnumSet<Supply> types(ItemStack stack) {
        if (stack.isOf(Items.ENDER_PEARL)) return EnumSet.of(PEARL);
        if (stack.isOf(Items.GOLDEN_APPLE)) return EnumSet.of(APPLE);
        if (stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) return EnumSet.of(ENCHANTED);
        EnumSet<Supply> found = EnumSet.noneOf(Supply.class);
        if (stack.isOf(Items.POTION) || thrown(stack)) {
            var contents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (contents != null) for (var effect : contents.getEffects()) {
                if (effect.equals(StatusEffects.STRENGTH)) found.add(STRENGTH);
                if (effect.equals(StatusEffects.SPEED)) found.add(SPEED);
                if (effect.equals(StatusEffects.INSTANT_HEALTH)) found.add(HEALTH);
            }
        }
        return found;
    }
}
