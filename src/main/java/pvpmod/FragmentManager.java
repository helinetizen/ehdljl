package pvpmod;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Entity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

final class FragmentManager {
    private static final String KEY = "pvpmod_fragment";

    static void register() { ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> entityLoaded(entity)); }

    static ItemStack create(int count) {
        ItemStack s = new ItemStack(Items.HEART_POTTERY_SHERD, count);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(KEY, true);
        tag.putString("pvpmod_id", "pvpmod:heart_fragment");
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        s.set(DataComponents.ITEM_NAME, Component.literal("Fragment de cœur").withStyle(ChatFormatting.RED));
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Ingrédient de la forge à cœurs"))));
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (PvpMod.config.fragments.fireResistant) s.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
        return s;
    }

    /** Identification par les données internes uniquement, jamais par le nom. */
    static boolean is(ItemStack s) {
        return !s.isEmpty() && s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(KEY);
    }

    /** Recherche récursive : shulkers, sacs, blocs avec données, conteneurs de mods. */
    static boolean contains(ItemStack s) { return contains(s, 0); }

    private static boolean contains(ItemStack s, int depth) {
        if (s.isEmpty()) return false;
        if (is(s) || depth > 8) return true;
        var container = s.get(DataComponents.CONTAINER);
        if (container != null)
            for (ItemStack in : container.nonEmptyItems()) if (contains(in, depth + 1)) return true;
        var bundle = s.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null)
            for (ItemStack in : bundle.items()) if (contains(in, depth + 1)) return true;
        var block = s.get(DataComponents.BLOCK_ENTITY_DATA);
        if (block != null && block.copyTag().toString().contains(KEY)) return true;
        // Objets de mods qui rangent leur contenu dans custom_data.
        var custom = s.get(DataComponents.CUSTOM_DATA);
        if (custom != null && custom.copyTag().toString().contains(KEY)) return true;
        return false;
    }

    static int count(ServerPlayer p) {
        var inv = p.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (is(inv.getItem(i))) total += inv.getItem(i).getCount();
        return total;
    }

    /** Retire jusqu'à "amount" fragments de l'inventaire ; renvoie le nombre retiré. */
    static int remove(ServerPlayer p, int amount) {
        var inv = p.getInventory();
        int removed = 0;
        for (int i = 0; i < inv.getContainerSize() && removed < amount; i++)
            if (is(inv.getItem(i))) removed += inv.removeItem(i, amount - removed).getCount();
        return removed;
    }

    /** Ajoute à l'inventaire ; renvoie le nombre réellement ajouté. */
    static int insert(ServerPlayer p, int amount) {
        if (p.isCreative()) return 0; // en créatif, un inventaire plein détruit l'objet
        int left = amount;
        while (left > 0) {
            ItemStack s = create(Math.min(left, 64));
            int before = s.getCount();
            p.getInventory().add(s);
            int added = before - s.getCount();
            left -= added;
            if (added == 0 || !s.isEmpty()) break;
        }
        return amount - left;
    }

    private static void giveBack(ServerPlayer p, ItemStack stack) {
        p.getInventory().add(stack);
        if (!stack.isEmpty()) p.drop(stack, false);
        PvpMod.tell(p, "Les fragments de cœur ne peuvent pas aller là.");
    }

    /** Chaque tick : sort les fragments de l'Ender Chest, des shulkers ouvertes et des grilles de craft. */
    static void tick() {
        for (ServerPlayer p : PvpMod.server.getPlayerList().getPlayers()) {
            if (PvpMod.config.fragments.blockEnderChestStorage) {
                var ender = p.getEnderChestInventory();
                for (int i = 0; i < ender.getContainerSize(); i++) {
                    ItemStack s = ender.getItem(i);
                    if (contains(s)) {
                        ender.setItem(i, ItemStack.EMPTY);
                        giveBack(p, s);
                    }
                }
            }
            boolean shulker = PvpMod.config.fragments.blockShulkerStorage && p.containerMenu instanceof ShulkerBoxMenu;
            for (Slot slot : p.containerMenu.slots) {
                boolean forbidden = slot.container instanceof CraftingContainer && is(slot.getItem())
                        || shulker && slot.container != p.getInventory() && contains(slot.getItem());
                if (forbidden) {
                    ItemStack s = slot.getItem().copy();
                    slot.set(ItemStack.EMPTY);
                    giveBack(p, s);
                }
            }
        }
    }

    private static void entityLoaded(Entity entity) {
        if (PvpMod.config.fragments.neverDespawn && entity instanceof ItemEntity item && contains(item.getItem())) {
            item.setUnlimitedLifetime();
            item.setInvulnerable(true);
        }
    }
}
