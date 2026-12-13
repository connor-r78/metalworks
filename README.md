# Metalworks (Forge 1.20.1)

Alloys by smelting, silver from ore, nickel and manganese, and a full player-run economy: sized coins, dies that
wear out, player-made currencies, villagers that take your coins (and pay you sales tax), and a Money Changer.

## Metals and alloys
- Smelting always gives a **pure** ingot. Smelt while a *different* metal (or an alloy) is already in the furnace
  output and the two **mix**: 1 silver ingot + smelting raw copper = 2 alloy ingots, 50% silver / 50% copper.
- **Alloy ingots can be smelted too** (furnace or blast furnace). They keep their composition, and mix into whatever
  is already in the output.
- Smelting ore has a 12% chance to drop a pure silver ingot. Nickel and manganese ore generate in the overworld.

## Coins
One `coin` item covers every metal, alloy, size and currency (it is all NBT). Four sizes, using your sprites:

| Size    | Face value | Coins per ingot | Die wear per press |
|---------|-----------:|----------------:|-------------------:|
| Dime    |        10% |              40 |                  6 |
| Quarter |        25% |              16 |                  3 |
| Half    |        50% |               8 |                  2 |
| Coin    |       100% |               4 |                  1 |

An ingot is worth the same whatever size it is struck into; small coins just wear dies out faster.
A coin's **face value** = (sum of metal share x that currency's value for the metal) x size.

## Dies
1. Craft a **Blank Die** (iron nuggets + iron ingot + nickel ingot, as before).
2. Engrave it:
   - **Standard currency** (no owner, no tax): Blank Die + 1-4 iron nuggets in the crafting grid
     (1 = dime, 2 = quarter, 3 = half, 4 = full).
   - **Your own currency**: `/currency die <name> <size>` with the Blank Die in your main hand. **Only the
     currency's owner can engrave dies for it.**
3. Put an ingot (pure or alloy) in your main hand, the engraved die in your off-hand, and right-click a **Coin Press**.
   Coins carry the ingot's composition, the die's size and the die's currency. The die loses durability each press.
   Dies can be lent or sold; the press doesn't check who holds one.

## Player currencies
```
/currency create <name>                 found a currency (2-16 letters/digits/_/-, unique, max 3 each)
/currency value <name> <metal> <amount> your relative value for a metal (default = Standard values)
/currency tax <name> <percent>          sales tax added to villager purchases, paid to you (0-25, default 5)
/currency die <name> <size>             engrave a Blank Die for your currency (dime|quarter|half|full)
/currency collect                       take tax that piled up while you were offline
/currency list | info <name>            see every currency / one currency's values, tax and exchange rate
```
**Exchange rate:** one unit of your currency = (sum of default metal values) / (sum of your values) Standard units,
so raising *every* value does nothing. **Villagers never value a coin above its metal content**
(`MAX_PREMIUM = 1.0`), so a currency can be worth less than its metal but never more. Your values still set face
values (what the coins say they're worth) and what your own customers agree to.

## Villagers
- **Hold a coin and right-click a villager.** Coin-priced copies of its emerald trades are added to the window
  (1 emerald = 128 units; a gold coin = 64). The price is paid in the coin you were holding; if the coin's currency
  has a tax, it is added on top and **paid to the currency's owner** (straight to their inventory if online,
  otherwise held for `/currency collect`). The coin offer and the emerald offer share one stock.
- **Money Changer** (new profession; job site = Coin Press). Hold a coin and it offers to make change between
  neighbouring sizes (equal face value) and to buy coins for emeralds (6% spread). Without coins it sells Standard
  coins for emeralds. **It never sells player-currency coins**, so those can only come from the owner's dies.

## Tuning
`MetalworksConfig.java`: silver chance, metal values, die durability, emerald value, changer fee, tax limits,
currencies per player, premium cap.

## Notes
- The furnace mixin lists the target under both its Mojang and SRG names, so it works in dev **and** in a normal
  Forge install without MixinGradle/refmap.
- The Money Changer's outfit and the engraved-die sprite are quick placeholders: replace
  `textures/entity/villager/profession/money_changer.png` and `textures/item/coin_die.png` with real art.
