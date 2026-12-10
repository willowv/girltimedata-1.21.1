package dev.willowv.girltimedata.gametest;

import dev.willowv.girltimedata.GirlTimeData;

import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Currency exchange (CurrencyExchange + the three Merchant*ExchangeMixins), driven through a real
 * MerchantMenu the way the client would: payment slots set directly, trade selection via
 * setSelectionHint + tryMoveItems, result taken with PICKUP or QUICK_MOVE clicks.
 */
@GameTestHolder(GirlTimeData.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CurrencyExchangeTests {
    private static final Item NUGGET = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("more_nuggets", "emerald_nugget"));

    private CurrencyExchangeTests() {
    }

    /** Trader + mock player + open menu, with the given offers replacing the trader's own. */
    private record Setup(Player player, WanderingTrader trader, MerchantMenu menu) {
        void pay(int slot, ItemStack stack) {
            menu.getSlot(slot).set(stack);
        }

        void select(int offer) {
            menu.setSelectionHint(offer);
            menu.tryMoveItems(offer);
        }

        ItemStack result() {
            return menu.getSlot(2).getItem();
        }

        ItemStack slot(int slot) {
            return menu.getSlot(slot).getItem();
        }

        void take() {
            menu.clicked(2, 0, ClickType.PICKUP, player);
        }

        void shiftTake() {
            menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
        }

        int count(Item item) {
            int n = 0;
            for (ItemStack stack : player.getInventory().items) {
                if (stack.is(item)) {
                    n += stack.getCount();
                }
            }
            if (menu.getCarried().is(item)) {
                n += menu.getCarried().getCount();
            }
            return n;
        }
    }

    private static Setup setup(GameTestHelper helper, MerchantOffer... offers) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        player.getInventory().clearContent();
        WanderingTrader trader = helper.spawnWithNoFreeWill(EntityType.WANDERING_TRADER, new BlockPos(2, 1, 2));
        MerchantOffers own = trader.getOffers();
        own.clear();
        own.addAll(Arrays.asList(offers));
        trader.setTradingPlayer(player);
        MerchantMenu menu = new MerchantMenu(1, player.getInventory(), trader);
        player.containerMenu = menu;
        return new Setup(player, trader, menu);
    }

    private static MerchantOffer offer(Item cost, int count, Item result) {
        return new MerchantOffer(new ItemCost(cost, count), new ItemStack(result), 64, 1, 0.0f);
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    private static String describe(ItemStack stack) {
        return stack.isEmpty() ? "empty" : stack.getCount() + "x " + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void exactPaymentStaysVanilla(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(NUGGET, 9));
        check(helper, s.result().is(Items.BREAD), "result should be bread, was " + describe(s.result()));
        s.take();
        check(helper, s.slot(0).isEmpty(), "payment slot should be empty, was " + describe(s.slot(0)));
        check(helper, s.count(Items.EMERALD) == 0 && s.count(NUGGET) == 0, "no change expected");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void higherTierPaysWithChange(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD_BLOCK, 1));
        check(helper, s.result().is(Items.BREAD), "block should pay a 9-nugget trade, result was " + describe(s.result()));
        s.take();
        // Change appears in the emptied payment slot, not the inventory.
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 8, "slot 0 should hold 8 emeralds change, was " + describe(s.slot(0)));
        check(helper, s.slot(1).isEmpty(), "slot 1 should stay empty, was " + describe(s.slot(1)));
        check(helper, s.count(Items.EMERALD) == 0 && s.count(NUGGET) == 0, "no change expected in the inventory");
        check(helper, s.count(Items.BREAD) == 1, "expected the bread");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void exactValueInOtherTierNoChange(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 18, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD, 2));
        check(helper, s.result().is(Items.BREAD), "2 emeralds should pay 18 nuggets");
        s.take();
        check(helper, s.slot(0).isEmpty(), "emeralds should be spent");
        check(helper, s.count(NUGGET) == 0 && s.count(Items.EMERALD) == 0, "no change expected");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void lowerTierPaysHigherPrice(GameTestHelper helper) {
        Setup s = setup(helper, offer(Items.EMERALD, 1, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(NUGGET, 9));
        check(helper, s.result().is(Items.BREAD), "9 nuggets should pay 1 emerald");
        s.take();
        check(helper, s.slot(0).isEmpty(), "nuggets should be spent, slot was " + describe(s.slot(0)));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void mixedSlotsLeaveUnusedNuggets(GameTestHelper helper) {
        Setup s = setup(helper, offer(Items.EMERALD, 2, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(NUGGET, 12));
        s.pay(1, new ItemStack(Items.EMERALD, 1));
        check(helper, s.result().is(Items.BREAD), "12 nuggets + 1 emerald should pay 2 emeralds");
        s.take();
        // Largest first: 1 emerald (9) + 9 nuggets. The 3 unused nuggets stay in their slot; no change made.
        check(helper, s.slot(1).isEmpty(), "emerald should be spent, slot 1 was " + describe(s.slot(1)));
        check(helper, s.slot(0).is(NUGGET) && s.slot(0).getCount() == 3, "3 nuggets should remain, slot 0 was " + describe(s.slot(0)));
        check(helper, s.count(NUGGET) == 0 && s.count(Items.EMERALD) == 0, "no change expected");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void notEnoughValueNoResult(GameTestHelper helper) {
        Setup s = setup(helper, offer(Items.EMERALD, 1, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(NUGGET, 8));
        check(helper, s.result().isEmpty(), "8 nuggets must not pay 1 emerald, result was " + describe(s.result()));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void onlySelectedTradeIsExchanged(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 3, Items.BREAD), offer(NUGGET, 18, Items.APPLE));
        s.select(1);
        s.pay(0, new ItemStack(Items.EMERALD, 1));
        check(helper, s.result().isEmpty(), "1 emerald can't pay the selected 18-nugget trade and must not match trade 0; result was "
                + describe(s.result()));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void noSelectionNoExchange(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.pay(0, new ItemStack(Items.EMERALD_BLOCK, 1));
        check(helper, s.result().isEmpty(), "with no trade selected, loose currency must not exchange into trade 0; result was "
                + describe(s.result()));
        s.select(0);
        check(helper, s.result().is(Items.BREAD), "selecting trade 0 should then offer it, result was " + describe(s.result()));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void outOfStockNotExchanged(GameTestHelper helper) {
        MerchantOffer offer = new MerchantOffer(new ItemCost(NUGGET, 9), Optional.empty(), new ItemStack(Items.BREAD), 1, 1, 1, 0.0f);
        Setup s = setup(helper, offer);
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD, 1));
        check(helper, s.result().isEmpty(), "out-of-stock trade must not be offered");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void costBStillRequired(GameTestHelper helper) {
        MerchantOffer offer = new MerchantOffer(new ItemCost(NUGGET, 9), Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(Items.BREAD), 64, 1, 0.0f);
        Setup s = setup(helper, offer);
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD, 1));
        check(helper, s.result().isEmpty(), "missing cost B must block the trade");
        s.pay(1, new ItemStack(Items.BOOK, 1));
        check(helper, s.result().is(Items.BREAD), "emerald + book should pay 9 nuggets + book");
        s.take();
        check(helper, s.slot(0).isEmpty() && s.slot(1).isEmpty(), "emerald and book should both be spent");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void shiftClickSpendsChangeToo(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD_BLOCK, 3));
        s.shiftTake();
        // Change lands in the payment slots, so shift-click keeps trading with it: 3 blocks = 243 = 27 trades.
        check(helper, s.count(Items.BREAD) == 27, "expected 27 trades, got " + s.count(Items.BREAD));
        check(helper, s.slot(0).isEmpty() && s.slot(1).isEmpty(),
                "payment slots should be empty, were " + describe(s.slot(0)) + " / " + describe(s.slot(1)));
        check(helper, s.count(Items.EMERALD) == 0 && s.count(NUGGET) == 0, "no change expected in the inventory");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void changeInTwoDenominations(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 5, Items.BREAD));
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD_BLOCK, 1));
        s.take();
        // 81 - 5 = 76 = 8 emeralds + 4 nuggets, largest first into the empty slots.
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 8, "slot 0 should be 8 emeralds, was " + describe(s.slot(0)));
        check(helper, s.slot(1).is(NUGGET) && s.slot(1).getCount() == 4, "slot 1 should be 4 nuggets, was " + describe(s.slot(1)));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void changeOverflowsToInventory(GameTestHelper helper) {
        MerchantOffer offer = new MerchantOffer(new ItemCost(NUGGET, 9), Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(Items.BREAD), 64, 1, 0.0f);
        Setup s = setup(helper, offer);
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD_BLOCK, 2));
        s.pay(1, new ItemStack(Items.BOOK, 2));
        s.take();
        // Both slots still hold something else (1 block, 1 book), so the 8 emeralds go to the inventory.
        check(helper, s.slot(0).is(Items.EMERALD_BLOCK) && s.slot(0).getCount() == 1, "slot 0 should be 1 block, was " + describe(s.slot(0)));
        check(helper, s.slot(1).is(Items.BOOK) && s.slot(1).getCount() == 1, "slot 1 should be 1 book, was " + describe(s.slot(1)));
        check(helper, s.count(Items.EMERALD) == 8, "expected 8 emeralds in the inventory, got " + s.count(Items.EMERALD));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void autofillUsesHigherTier(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.player().getInventory().add(new ItemStack(Items.EMERALD_BLOCK, 1));
        s.select(0);
        check(helper, s.slot(0).is(Items.EMERALD_BLOCK), "autofill should use the block, slot was " + describe(s.slot(0)));
        check(helper, s.result().is(Items.BREAD), "trade should be ready after autofill");
        s.take();
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 8, "slot 0 should hold 8 emeralds change, was " + describe(s.slot(0)));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void autofillPicksLeastOverpayment(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 12, Items.BREAD));
        s.player().getInventory().add(new ItemStack(NUGGET, 5));
        s.player().getInventory().add(new ItemStack(Items.EMERALD, 1));
        s.player().getInventory().add(new ItemStack(Items.EMERALD_BLOCK, 1));
        s.select(0);
        // Exact: 1 emerald + 3 nuggets (the block would overpay by 69, 5 nuggets + 1 emerald by 2).
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 1, "slot 0 should be 1 emerald, was " + describe(s.slot(0)));
        check(helper, s.slot(1).is(NUGGET) && s.slot(1).getCount() == 3, "slot 1 should be 3 nuggets, was " + describe(s.slot(1)));
        check(helper, s.count(Items.EMERALD_BLOCK) == 1, "block should stay in the inventory");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void autofillExactTierStaysVanilla(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.player().getInventory().add(new ItemStack(NUGGET, 20));
        s.player().getInventory().add(new ItemStack(Items.EMERALD_BLOCK, 1));
        s.select(0);
        // Vanilla fills the whole nugget stack (20); exchange leaves that alone.
        check(helper, s.slot(0).is(NUGGET) && s.slot(0).getCount() == 20, "slot 0 should hold the 20 nuggets, was " + describe(s.slot(0)));
        check(helper, s.count(Items.EMERALD_BLOCK) == 1, "block should stay in the inventory");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void autofillCannotPayLeavesPartial(GameTestHelper helper) {
        Setup s = setup(helper, offer(Items.EMERALD, 2, Items.BREAD));
        s.player().getInventory().add(new ItemStack(Items.EMERALD, 1));
        s.player().getInventory().add(new ItemStack(NUGGET, 4));
        s.select(0);
        // 13 nuggets' worth < 18: vanilla's partial fill (1 emerald) is restored, nothing else moved.
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 1, "slot 0 should be 1 emerald, was " + describe(s.slot(0)));
        check(helper, s.slot(1).isEmpty(), "slot 1 should be empty, was " + describe(s.slot(1)));
        check(helper, s.count(NUGGET) == 4, "nuggets should stay in the inventory");
        check(helper, s.result().isEmpty(), "no result expected");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void swappedSlotsWithCostB(GameTestHelper helper) {
        MerchantOffer offer = new MerchantOffer(new ItemCost(NUGGET, 9), Optional.of(new ItemCost(Items.BOOK, 1)),
                new ItemStack(Items.BREAD), 64, 1, 0.0f);
        Setup s = setup(helper, offer);
        s.select(0);
        // Cost B in slot 0, currency in slot 1: only the swapped (slot 1, slot 0) take can pay.
        s.pay(0, new ItemStack(Items.BOOK, 1));
        s.pay(1, new ItemStack(Items.EMERALD_BLOCK, 1));
        check(helper, s.result().is(Items.BREAD), "block + book in swapped slots should pay, result was " + describe(s.result()));
        s.take();
        // 81 - 9 = 72 = 8 emeralds, into the first emptied slot.
        check(helper, s.slot(0).is(Items.EMERALD) && s.slot(0).getCount() == 8, "slot 0 should be 8 emeralds, was " + describe(s.slot(0)));
        check(helper, s.slot(1).isEmpty(), "slot 1 should be empty, was " + describe(s.slot(1)));
        check(helper, s.count(Items.BREAD) == 1, "expected the bread");
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void exchangeCountsAsTrade(GameTestHelper helper) {
        MerchantOffer offer = new MerchantOffer(new ItemCost(NUGGET, 9), Optional.empty(), new ItemStack(Items.BREAD), 0, 1, 1, 0.0f);
        Setup s = setup(helper, offer);
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD, 2));
        check(helper, s.result().is(Items.BREAD), "2 emeralds should pay 9 nuggets");
        s.take();
        // Vanilla's notifyTrade still runs on the exchange path, so the single use is spent.
        check(helper, offer.getUses() == 1 && offer.isOutOfStock(), "exchange trade should use up the offer, uses were " + offer.getUses());
        check(helper, s.result().isEmpty(), "out-of-stock offer must not be offered again with the leftover emerald, result was "
                + describe(s.result()));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void renamedCurrencyNotExchanged(GameTestHelper helper) {
        Setup s = setup(helper, offer(NUGGET, 9, Items.BREAD));
        s.select(0);
        ItemStack renamed = new ItemStack(Items.EMERALD_BLOCK, 1);
        renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Shiny"));
        s.pay(0, renamed);
        check(helper, s.result().isEmpty(), "a renamed block is not currency, result was " + describe(s.result()));
        helper.succeed();
    }

    @GameTest(template = TestTemplates.PLATFORM)
    public static void priceModifiersApply(GameTestHelper helper) {
        MerchantOffer offer = offer(NUGGET, 9, Items.BREAD);
        offer.setSpecialPriceDiff(9); // 18 nuggets
        Setup s = setup(helper, offer);
        s.select(0);
        s.pay(0, new ItemStack(Items.EMERALD, 1));
        check(helper, s.result().isEmpty(), "1 emerald must not pay the raised 18-nugget price, result was " + describe(s.result()));
        s.pay(0, new ItemStack(Items.EMERALD, 2));
        check(helper, s.result().is(Items.BREAD), "2 emeralds should pay 18 nuggets, result was " + describe(s.result()));
        s.take();
        check(helper, s.slot(0).isEmpty() && s.slot(1).isEmpty(), "exact value, no change expected; slots were "
                + describe(s.slot(0)) + " / " + describe(s.slot(1)));
        helper.succeed();
    }
}
