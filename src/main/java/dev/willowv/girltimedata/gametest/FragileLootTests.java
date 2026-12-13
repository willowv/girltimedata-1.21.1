package dev.willowv.girltimedata.gametest;

import dev.willowv.girltimedata.GirlTimeData;
import dev.willowv.girltimedata.loot.FragileEnchantedLootModifier;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * FragileEnchantedLootModifier. Rolls code-built loot tables through LootTable#getRandomItems,
 * which runs every loaded global loot modifier, so this also checks the GLM JSON is enabled.
 */
@GameTestHolder(GirlTimeData.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FragileLootTests {
    private FragileLootTests() {
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void enchantedGearGetsFragility(GameTestHelper helper) {
        ItemStack sword = rollOne(helper, "sword", Items.DIAMOND_SWORD, Enchantments.SHARPNESS);
        ItemEnchantments ench = sword.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        helper.assertTrue(ench.getLevel(enchantment(helper, FragileEnchantedLootModifier.FRAGILITY)) == FragileEnchantedLootModifier.LEVEL, "expected fragility level 1, got " + ench);
        helper.assertTrue(ench.getLevel(enchantment(helper, Enchantments.SHARPNESS)) == 1, "expected sharpness level 1, got " + ench);
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void enchantedBookGetsStoredFragility(GameTestHelper helper) {
        // set_enchantments turns a plain book into an enchanted book with stored_enchantments.
        ItemStack book = rollOne(helper, "book", Items.BOOK, Enchantments.MENDING);
        helper.assertTrue(book.is(Items.ENCHANTED_BOOK), "expected enchanted book, got " + book);
        ItemEnchantments stored = book.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        helper.assertTrue(stored.getLevel(enchantment(helper, FragileEnchantedLootModifier.FRAGILITY)) == FragileEnchantedLootModifier.LEVEL, "expected fragility level 1, got " + stored);
        helper.assertTrue(stored.getLevel(enchantment(helper, Enchantments.MENDING)) == 1, "expected mending level 1, got " + stored);
        helper.assertTrue(book.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty(), "book should have no direct enchantments");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void unenchantedLootUnchanged(GameTestHelper helper) {
        ItemStack sword = rollOne(helper, "plain_sword", Items.DIAMOND_SWORD, null);
        helper.assertTrue(!sword.has(DataComponents.ENCHANTMENTS) || sword.get(DataComponents.ENCHANTMENTS).isEmpty(), "plain sword got " + sword.get(DataComponents.ENCHANTMENTS));
        ItemStack book = rollOne(helper, "plain_book", Items.BOOK, null);
        helper.assertTrue(book.is(Items.BOOK), "plain book became " + book);
        helper.assertTrue(!book.has(DataComponents.STORED_ENCHANTMENTS), "plain book got stored enchantments");
        helper.succeed();
    }

    /** Builds a one-item table (optionally with set_enchantments at level 1), rolls it as chest loot, returns the one stack. */
    private static ItemStack rollOne(GameTestHelper helper, String name, Item item, @Nullable ResourceKey<Enchantment> enchant) {
        var entry = LootItem.lootTableItem(item);
        if (enchant != null) {
            entry.apply(new SetEnchantmentsFunction.Builder().withEnchantment(enchantment(helper, enchant), ConstantValue.exactly(1)));
        }
        LootTable table = LootTable.lootTable().withPool(LootPool.lootPool().add(entry)).build();
        // Unique id per call; LootTable refuses to be renamed. Not registered anywhere.
        table.setLootTableId(ResourceLocation.fromNamespaceAndPath(GirlTimeData.MOD_ID, "test/fragile_loot/" + name));
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO))
                .create(LootContextParamSets.CHEST);
        ObjectArrayList<ItemStack> loot = table.getRandomItems(params);
        helper.assertTrue(loot.size() == 1, name + " rolled " + loot);
        return loot.get(0);
    }

    private static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }
}
