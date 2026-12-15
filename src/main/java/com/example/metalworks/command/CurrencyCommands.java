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
import com.mojang.brigadier.arguments.DoubleArgumentType;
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
import java.util.Locale;

/**
 * /currency create <name>
 * /currency list | info <name>
 * /currency value <name> <metal> <size> <amount>   (owner) face value of one coin, in your own units
 * /currency denom <name> <metal> <size> <label>    (owner) name a coin ("farthing"); use _ for spaces, - to clear
 * /currency tax <name> <percent>                   (owner) sales tax added to purchases; villagers owe it to you, sneak + right-click one to collect
 * /currency die <name> <size>                      (owner) turn a Blank Die in your main hand into a die for this currency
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
            SharedSuggestionProvider.suggest(Arrays.stream(Metal.values()).map(m -> m.name().toLowerCase(Locale.ROOT)), b);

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
                                        .then(Commands.argument("size", StringArgumentType.word()).suggests(SIZES)
                                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.0001, MetalworksConfig.MAX_COIN_VALUE))
                                                        .executes(c -> value(c.getSource(),
                                                                StringArgumentType.getString(c, "name"),
                                                                StringArgumentType.getString(c, "metal"),
                                                                StringArgumentType.getString(c, "size"),
                                                                DoubleArgumentType.getDouble(c, "amount"))))))))
                .then(Commands.literal("denom")
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(MY_NAMES)
                                .then(Commands.argument("metal", StringArgumentType.word()).suggests(METALS)
                                        .then(Commands.argument("size", StringArgumentType.word()).suggests(SIZES)
                                                .then(Commands.argument("label", StringArgumentType.word())
                                                        .executes(c -> denom(c.getSource(),
                                                                StringArgumentType.getString(c, "name"),
                                                                StringArgumentType.getString(c, "metal"),
                                                                StringArgumentType.getString(c, "size"),
                                                                StringArgumentType.getString(c, "label"))))))))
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
                                                StringArgumentType.getString(c, "size")))))));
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
        ok(src, "Founded " + c.name + ". It starts as a copy of the Standard (US) system, in cents. Set your own coin values with "
                + "/currency value, name coins with /currency denom, then /currency die " + c.name + " <size> with a Blank Die.");
        return 1;
    }

    private static int list(CommandSourceStack src) {
        ok(src, "US (built in: cents; villagers of desert, savanna and jungle biomes)");
        ok(src, "Sterling (built in: pre-decimal pence; villagers of plains, taiga, snow and swamp biomes)");
        for (Currency c : CurrencyData.get(src.getServer()).all()) {
            ok(src, c.name + "  -  by " + c.ownerName + "  -  tax " + c.taxPercent + "%");
        }
        return 1;
    }

    private static int info(CommandSourceStack src, String name) {
        Currency c = CurrencyData.get(src.getServer()).lookup(name);
        if (c == null) return fail(src, "No currency called " + name + ".");

        ok(src, "== " + c.name + (c.owner == null ? "  (built in)" : "  (by " + c.ownerName + ")") + " ==");
        for (Metal m : Metal.values()) {
            StringBuilder line = new StringBuilder(m.displayName).append(":");
            for (CoinSize s : CoinSize.values()) {
                line.append("  ").append(s.id()).append(' ').append(Coins.format(c.face(m.ordinal(), s)));
                String label = c.denomName(m.ordinal(), s);
                if (label != null) line.append(" (").append(label).append(')');
            }
            ok(src, line.toString());
        }
        ok(src, "Sales tax " + c.taxPercent + "%.  Floating rate: 1 unit = " + Coins.format(c.rate())
                + " Standard cents (backing " + Coins.format(c.backing()) + ", drift " + Coins.format(c.drift * 100) + "%).");
        ok(src, "Villagers and changers never honour a coin above its ideal Standard worth, so over-valuing a metal only "
                + "makes that metal's coins worth less than their face against it. Face values decide prices inside your currency.");
        return 1;
    }

    private static int value(CommandSourceStack src, String name, String metalName, String sizeName, double amount)
            throws CommandSyntaxException {
        Currency c = owned(src, name);
        if (c == null) return 0;
        Metal metal = CurrencyData.parseMetal(metalName);
        CoinSize size = CoinSize.parse(sizeName);
        if (metal == null) return fail(src, "Unknown metal. Use: " + metalList());
        if (size == null) return fail(src, "Size must be dime, quarter, half or full.");
        c.values[metal.ordinal()][size.ordinal()] = amount;
        CurrencyData.get(src.getServer()).setDirty();
        ModNetwork.syncAll(src.getServer());
        double worth = c.worth(metal.ordinal(), size);
        ok(src, c.name + ": a " + metal.displayName + " " + size.displayName + " is now worth " + Coins.format(amount)
                + ". Villagers will honour it at " + Coins.format(worth) + " Standard cents (a pure coin is worth at most "
                + Coins.format(Currency.ideal(metal.ordinal(), size)) + ").");
        return 1;
    }

    private static int denom(CommandSourceStack src, String name, String metalName, String sizeName, String label)
            throws CommandSyntaxException {
        Currency c = owned(src, name);
        if (c == null) return 0;
        Metal metal = CurrencyData.parseMetal(metalName);
        CoinSize size = CoinSize.parse(sizeName);
        if (metal == null) return fail(src, "Unknown metal. Use: " + metalList());
        if (size == null) return fail(src, "Size must be dime, quarter, half or full.");
        String text = label.equals("-") ? null : label.replace('_', ' ');
        if (text != null && text.length() > 24) return fail(src, "Keep the name under 24 characters.");
        c.names[metal.ordinal()][size.ordinal()] = text;
        CurrencyData.get(src.getServer()).setDirty();
        ModNetwork.syncAll(src.getServer());
        ok(src, text == null ? "Cleared the name." : "A " + metal.displayName + " " + size.displayName + " is now called " + text + ".");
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

    // ------------------------------------------------------------------ helpers

    private static String metalList() {
        return String.join(", ", Arrays.stream(Metal.values()).map(m -> m.name().toLowerCase(Locale.ROOT)).toList());
    }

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
