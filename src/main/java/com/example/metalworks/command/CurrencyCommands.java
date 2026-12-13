package com.example.metalworks.command;

import com.example.metalworks.Metal;
import com.example.metalworks.MetalworksConfig;
import com.example.metalworks.ModItems;
import com.example.metalworks.currency.CoinSize;
import com.example.metalworks.currency.Coins;
import com.example.metalworks.currency.Currency;
import com.example.metalworks.currency.CurrencyData;
import com.example.metalworks.item.CoinDieItem;
import com.example.metalworks.network.ModNetwork;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/**
 * /currency create <name>
 * /currency list
 * /currency info <name>
 * /currency value <name> <metal> <amount>   (owner) relative value of a metal inside the currency
 * /currency tax <name> <percent>            (owner) sales tax added to villager purchases, paid to you
 * /currency die <name> <size>               (owner) turn a Blank Die in your main hand into a die for this currency
 * /currency collect                         (owner) take tax that piled up while you were offline
 */
public final class CurrencyCommands {
    private CurrencyCommands() {}

    private static final SuggestionProvider<CommandSourceStack> ALL_NAMES = (ctx, b) ->
            SharedSuggestionProvider.suggest(CurrencyData.get(ctx.getSource().getServer()).all().stream().map(c -> c.name), b);

    private static final SuggestionProvider<CommandSourceStack> MY_NAMES = (ctx, b) -> {
        ServerPlayer p = ctx.getSource().getPlayer();
        if (p == null) return b.buildFuture();
        return SharedSuggestionProvider.suggest(
                CurrencyData.get(ctx.getSource().getServer()).ownedBy(p.getUUID()).stream().map(c -> c.name), b);
    };

    private static final SuggestionProvider<CommandSourceStack> METALS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(Metal.values()).map(m -> m.name().toLowerCase()), b);

    private static final SuggestionProvider<CommandSourceStack> SIZES = (ctx, b) ->
            SharedSuggestionProvider.suggest(Arrays.stream(CoinSize.values()).map(CoinSize::id), b);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("currency")
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> create(c.getSource(), StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("list")
                        .executes(c -> list(c.getSource())))
                .then(Commands.literal("info")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(ALL_NAMES)
                                .executes(c -> info(c.getSource(), StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("value")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(MY_NAMES)
                                .then(Commands.argument("metal", StringArgumentType.word()).suggests(METALS)
                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, MetalworksConfig.MAX_METAL_VALUE))
                                                .executes(c -> value(c.getSource(),
                                                        StringArgumentType.getString(c, "name"),
                                                        StringArgumentType.getString(c, "metal"),
                                                        IntegerArgumentType.getInteger(c, "amount")))))))
                .then(Commands.literal("tax")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(MY_NAMES)
                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, MetalworksConfig.MAX_TAX_PERCENT))
                                        .executes(c -> tax(c.getSource(),
                                                StringArgumentType.getString(c, "name"),
                                                IntegerArgumentType.getInteger(c, "percent"))))))
                .then(Commands.literal("die")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(MY_NAMES)
                                .then(Commands.argument("size", StringArgumentType.word()).suggests(SIZES)
                                        .executes(c -> die(c.getSource(),
                                                StringArgumentType.getString(c, "name"),
                                                StringArgumentType.getString(c, "size"))))))
                .then(Commands.literal("collect")
                        .executes(c -> collect(c.getSource()))));
    }

    // ------------------------------------------------------------------ commands

    private static int create(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        CurrencyData data = CurrencyData.get(src.getServer());
        if (!CurrencyData.isValidName(name)) {
            return fail(src, "Names are 2-16 letters, digits, '_' or '-' (and can't be \"Standard\").");
        }
        if (data.findByName(name) != null) return fail(src, "A currency called " + name + " already exists.");
        if (data.ownedBy(player.getUUID()).size() >= MetalworksConfig.MAX_CURRENCIES_PER_PLAYER) {
            return fail(src, "You can only found " + MetalworksConfig.MAX_CURRENCIES_PER_PLAYER + " currencies.");
        }
        Currency c = data.create(player.getUUID(), player.getGameProfile().getName(), name);
        ModNetwork.syncAll(src.getServer());
        ok(src, "Founded the currency " + c.name + ". Next: /currency value, /currency tax, and /currency die "
                + c.name + " <dime|quarter|half|full> with a Blank Die in your hand.");
        return 1;
    }

    private static int list(CommandSourceStack src) {
        CurrencyData data = CurrencyData.get(src.getServer());
        ok(src, "Standard (built in, no owner, no tax)");
        for (Currency c : data.all()) {
            ok(src, c.name + "  -  by " + c.ownerName + "  -  tax " + c.taxPercent + "%");
        }
        return 1;
    }

    private static int info(CommandSourceStack src, String name) {
        Currency c = name.equalsIgnoreCase("standard") ? Currency.standard() : CurrencyData.get(src.getServer()).findByName(name);
        if (c == null) return fail(src, "No currency called " + name + ".");

        ok(src, "== " + c.name + (c.isStandard() ? "" : "  (by " + c.ownerName + ")") + " ==");
        StringBuilder vals = new StringBuilder();
        for (Metal m : Metal.values()) {
            if (vals.length() > 0) vals.append(", ");
            vals.append(m.displayName).append(' ').append(c.values[m.ordinal()]);
        }
        ok(src, "Metal values (per full coin): " + vals);
        ok(src, "Sales tax: " + c.taxPercent + "%   Exchange rate: 1 " + c.name + " unit = "
                + Coins.format(c.rate()) + " Standard units");
        ok(src, "1 emerald = " + Coins.format(MetalworksConfig.EMERALD_UNITS / c.rate()) + " " + c.name + " units");
        if (!c.isStandard()) {
            ok(src, "Note: villagers never value a coin above its metal content, so overvaluing a metal only changes "
                    + "face values, not what a villager will accept.");
        }
        ServerPlayer p = src.getPlayer();
        if (p != null && p.getUUID().equals(c.owner)) ok(src, "Uncollected tax: " + c.treasuryCount() + " coins");
        return 1;
    }

    private static int value(CommandSourceStack src, String name, String metalName, int amount) throws CommandSyntaxException {
        Currency c = owned(src, name);
        if (c == null) return 0;
        Metal metal = CurrencyData.parseMetal(metalName);
        if (metal == null) {
            return fail(src, "Unknown metal. Use one of: " + String.join(", ",
                    Arrays.stream(Metal.values()).map(m -> m.name().toLowerCase()).toList()));
        }
        c.values[metal.ordinal()] = amount;
        CurrencyData.get(src.getServer()).setDirty();
        ModNetwork.syncAll(src.getServer());
        ok(src, c.name + ": " + metal.displayName + " is now worth " + amount
                + ". Exchange rate: 1 unit = " + Coins.format(c.rate()) + " Standard units.");
        return 1;
    }

    private static int tax(CommandSourceStack src, String name, int percent) throws CommandSyntaxException {
        Currency c = owned(src, name);
        if (c == null) return 0;
        c.taxPercent = percent;
        CurrencyData.get(src.getServer()).setDirty();
        ModNetwork.syncAll(src.getServer());
        ok(src, c.name + " now charges " + percent + "% sales tax on villager purchases, paid to you.");
        return 1;
    }

    private static int die(CommandSourceStack src, String name, String sizeName) throws CommandSyntaxException {
        Currency c = owned(src, name);
        if (c == null) return 0;
        CoinSize size = CoinSize.parse(sizeName);
        if (size == null) return fail(src, "Size must be dime, quarter, half or full.");

        ServerPlayer player = src.getPlayerOrException();
        ItemStack held = player.getMainHandItem();
        if (!held.is(ModItems.MINTING_DIE.get())) return fail(src, "Hold a Blank Die in your main hand.");

        held.shrink(1);
        ItemStack die = CoinDieItem.create(c, size);
        if (!player.getInventory().add(die)) player.drop(die, false);
        ok(src, "Engraved a " + size.displayName + " die for " + c.name + ".");
        return 1;
    }

    private static int collect(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        CurrencyData data = CurrencyData.get(src.getServer());
        int total = 0;
        for (Currency c : data.ownedBy(player.getUUID())) {
            List<ItemStack> stacks = c.drainTreasury();
            for (ItemStack s : stacks) {
                total += s.getCount();
                if (!player.getInventory().add(s)) player.drop(s, false);
            }
        }
        data.setDirty();
        if (total == 0) return fail(src, "Nothing to collect.");
        ok(src, "Collected " + total + " coins of sales tax.");
        return 1;
    }

    // ------------------------------------------------------------------ helpers

    /** The currency if it exists and the sender owns it; otherwise sends the reason and returns null. */
    private static Currency owned(CommandSourceStack src, String name) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        Currency c = CurrencyData.get(src.getServer()).findByName(name);
        if (c == null) {
            fail(src, "No currency called " + name + ".");
            return null;
        }
        if (!player.getUUID().equals(c.owner)) {
            fail(src, "You don't own " + c.name + " (it belongs to " + c.ownerName + ").");
            return null;
        }
        return c;
    }

    private static void ok(CommandSourceStack src, String message) {
        src.sendSuccess(() -> Component.literal(message), false);
    }

    private static int fail(CommandSourceStack src, String message) {
        src.sendFailure(Component.literal(message).withStyle(ChatFormatting.RED));
        return 0;
    }
}
