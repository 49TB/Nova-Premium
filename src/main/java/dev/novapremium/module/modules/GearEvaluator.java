package dev.novapremium.module.modules;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.ToolComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Scores every piece of gear visible in a container and picks the best item of each kind.
 * <p>
 * The score is built from the item's real base stats (armour, toughness, attack damage and
 * mining speed from its attribute and tool components), its material tier and the weighted
 * levels of the enchantments that matter for that kind of item. Candidate rules follow the
 * Skywars use case: iron-and-above gear always counts, and anything enchanted counts too, so
 * an enchanted leather piece is still compared against plain iron.
 * <p>
 * One slot is returned per category, so a chest full of loot yields no more than seven
 * highlights: helmet, chestplate, leggings and boots, plus sword, axe and pickaxe.
 */
public final class GearEvaluator {
    private static final double EPSILON = 1.0E-4;
    /** Gear below iron only becomes a candidate when it carries enchantments. */
    private static final int MIN_PLAIN_TIER = 3;

    private GearEvaluator() {
    }

    /** The distinct kinds of gear that compete for a highlight. */
    public enum GearType {
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS,
        SWORD,
        AXE,
        PICKAXE
    }

    /**
     * Returns the sync ids of the winning slots for every gear type present in {@code handler}.
     *
     * @param includeTools whether axes and pickaxes take part alongside armour and swords
     */
    public static Set<Integer> findBestSlots(ScreenHandler handler, boolean includeTools) {
        Map<GearType, Winner> best = new EnumMap<>(GearType.class);
        if (handler == null) {
            return Set.of();
        }

        for (Slot slot : handler.slots) {
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) {
                continue;
            }
            GearType type = classify(stack, includeTools);
            if (type == null) {
                continue;
            }
            if (materialTier(stack) < MIN_PLAIN_TIER && !stack.hasEnchantments()) {
                continue;
            }

            double score = score(stack, type);
            double condition = condition(stack);
            Winner current = best.get(type);
            boolean better = current == null
                    || score > current.score + EPSILON
                    || Math.abs(score - current.score) <= EPSILON && condition > current.condition;
            if (better) {
                best.put(type, new Winner(slot.id, score, condition));
            }
        }

        Set<Integer> winners = new HashSet<>();
        for (Winner winner : best.values()) {
            winners.add(winner.slotId);
        }
        return winners;
    }

    /** The gear category of a stack, or {@code null} when it does not compete. */
    public static GearType classify(ItemStack stack, boolean includeTools) {
        if (stack.isIn(ItemTags.HEAD_ARMOR)) {
            return GearType.HELMET;
        }
        if (stack.isIn(ItemTags.CHEST_ARMOR)) {
            return GearType.CHESTPLATE;
        }
        if (stack.isIn(ItemTags.LEG_ARMOR)) {
            return GearType.LEGGINGS;
        }
        if (stack.isIn(ItemTags.FOOT_ARMOR)) {
            return GearType.BOOTS;
        }
        if (stack.isIn(ItemTags.SWORDS)) {
            return GearType.SWORD;
        }
        if (includeTools && stack.isIn(ItemTags.AXES)) {
            return GearType.AXE;
        }
        if (includeTools && stack.isIn(ItemTags.PICKAXES)) {
            return GearType.PICKAXE;
        }
        return null;
    }

    /**
     * A combat/tool score for one item. Bigger is better; the exact numbers only have to make
     * the enchanted and higher-tier item win, not mirror the vanilla damage formula.
     */
    public static double score(ItemStack stack, GearType type) {
        double tier = materialTier(stack) * 5.0;
        double condition = condition(stack) * 1.5;
        return switch (type) {
            case HELMET, CHESTPLATE, LEGGINGS, BOOTS ->
                    tier * 0.5
                    + attribute(stack, EntityAttributes.ARMOR) * 4.0
                    + attribute(stack, EntityAttributes.ARMOR_TOUGHNESS) * 2.0
                    + enchant(stack, Enchantments.PROTECTION) * 3.0
                    + enchant(stack, Enchantments.PROJECTILE_PROTECTION) * 1.6
                    + enchant(stack, Enchantments.FIRE_PROTECTION) * 1.6
                    + enchant(stack, Enchantments.BLAST_PROTECTION) * 1.6
                    + enchant(stack, Enchantments.FEATHER_FALLING) * 2.6
                    + enchant(stack, Enchantments.UNBREAKING) * 0.7
                    + condition;
            case SWORD ->
                    tier
                    + attribute(stack, EntityAttributes.ATTACK_DAMAGE) * 4.0
                    + enchant(stack, Enchantments.SHARPNESS) * 3.5
                    + enchant(stack, Enchantments.FIRE_ASPECT) * 3.0
                    + enchant(stack, Enchantments.KNOCKBACK) * 2.0
                    + enchant(stack, Enchantments.UNBREAKING) * 0.6
                    + condition;
            case AXE ->
                    tier
                    + attribute(stack, EntityAttributes.ATTACK_DAMAGE) * 2.5
                    + miningSpeed(stack) * 0.8
                    + enchant(stack, Enchantments.SHARPNESS) * 3.0
                    + enchant(stack, Enchantments.EFFICIENCY) * 1.6
                    + condition;
            case PICKAXE ->
                    tier * 1.6
                    + miningSpeed(stack) * 1.2
                    + attribute(stack, EntityAttributes.ATTACK_DAMAGE) * 0.5
                    + enchant(stack, Enchantments.EFFICIENCY) * 3.0
                    + enchant(stack, Enchantments.UNBREAKING) * 0.7
                    + condition;
        };
    }

    /**
     * Material rank used by the tier bonus: Wood/Leather, Gold, Chain/Stone/Copper, Iron,
     * Diamond, Netherite. Read from the registry id so it also covers modded variants that
     * keep the vanilla naming scheme.
     */
    public static int materialTier(ItemStack stack) {
        Identifier id = Registries.ITEM.getId(stack.getItem());
        String path = id.getPath();
        if (path.contains("netherite")) {
            return 5;
        }
        if (path.contains("diamond")) {
            return 4;
        }
        if (path.contains("iron")) {
            return 3;
        }
        if (path.contains("chain") || path.contains("stone") || path.contains("copper")
                || path.contains("turtle") || path.contains("armadillo")) {
            return 2;
        }
        if (path.contains("gold") || path.contains("leather")) {
            return 1;
        }
        return 0;
    }

    private static double attribute(ItemStack stack, RegistryEntry<EntityAttribute> attribute) {
        AttributeModifiersComponent component = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (component == null) {
            return 0.0;
        }
        RegistryKey<EntityAttribute> key = attribute.getKey().orElse(null);
        if (key == null) {
            return 0.0;
        }
        double total = 0.0;
        for (AttributeModifiersComponent.Entry entry : component.modifiers()) {
            if (entry.modifier().operation() == EntityAttributeModifier.Operation.ADD_VALUE
                    && entry.attribute().matchesKey(key)) {
                total += entry.modifier().value();
            }
        }
        return total;
    }

    private static int enchant(ItemStack stack, RegistryKey<Enchantment> enchantment) {
        ItemEnchantmentsComponent enchantments = stack.getEnchantments();
        if (enchantments == null || enchantments.isEmpty()) {
            return 0;
        }
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> entry : enchantments.getEnchantmentEntries()) {
            if (entry.getKey().matchesKey(enchantment)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    private static double miningSpeed(ItemStack stack) {
        ToolComponent tool = stack.get(DataComponentTypes.TOOL);
        return tool == null ? 0.0 : tool.defaultMiningSpeed();
    }

    /** Remaining durability as a 0..1 fraction; unbreakable items count as pristine. */
    private static double condition(ItemStack stack) {
        int max = stack.getMaxDamage();
        if (max <= 0) {
            return 1.0;
        }
        return Math.max(0.0, 1.0 - (double) stack.getDamage() / max);
    }

    private record Winner(int slotId, double score, double condition) {
    }
}
