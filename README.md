# Metalworks (Forge 1.20.1)

Alloys by smelting, a coin economy with real money problems, and villagers who use it.

## Metals, alloys, nuggets
- Smelting ore gives a **pure** ingot. Smelt while a *different* metal (or an alloy) is in the furnace output and they **mix**:
  1 silver ingot + raw copper = 2 alloy ingots, 50% / 50%. Alloy ingots can be smelted again and keep their composition.
- Smelting ore sometimes drops **1-3 silver nuggets** (not whole ingots). 9 nuggets = 1 ingot.

## Coins
One `coin` item covers every metal, size and currency (all NBT). Four sizes; an ingot is worth the same whichever you strike:

| Size    | Coins per ingot | Die wear |
|---------|----------------:|---------:|
| Dime    |              40 |        6 |
| Quarter |              16 |        3 |
| Half    |               8 |        2 |
| Coin    |               4 |        1 |

- **Dies:** craft a Blank Die, then engrave it. Built-in currencies: Blank Die + 1-4 nuggets in the crafting grid
  (1 dime, 2 quarter, 3 half, 4 full), **iron nuggets for a US die, gold nuggets for a British one**. Your own currency:
  `/currency die <name> <size>` (**owner only**). Ingot in main hand + die in off-hand + right-click a Coin Press. Dies wear out.
- **Melting:** right-click a Coin Press with a stack of coins. Every ingot's worth (4 / 8 / 16 / 40) becomes one ingot with the coins' composition.

## Currencies
**Two are built in.** Their coins' face value depends on the PRIMARY metal and size only, and a coin must be at least **80%**
one metal to count as money (below that it is "debased": melt it).

| | US (cents) | British (pre-decimal pence) |
|---|---|---|
| copper | half cent, cent | farthing 1/4, halfpenny 1/2, penny 1 (and a half-farthing) |
| silver | dime 10, quarter 25, half dollar 50, dollar 100 | threepence 3, sixpence 6, shilling 12, crown 30 |
| gold | gold dollar 100, quarter eagle 250, half eagle 500, eagle 1000 | florin 24, quarter sovereign 60, half sovereign 120, sovereign 240 |

So 4 farthings = 2 halfpennies = 1 penny, 6 pennies = 1 sixpence, 5 sixpences = 2.5 shillings = 1 crown; and 10 cents = a silver dime.

**Your own currency** (`/currency create`) starts as a copy of the US table. You set each coin's value yourself, not necessarily in
proportion to size (`/currency value`), and name coins (`/currency denom`).

**Worth.** Villagers and the changer honour a coin at its *worth*: face value converted at the currency's rate, never more than the metal in
a pure coin of that denomination. The rate is the currency's average backing (total metal / total face) times a daily-drifting factor, so
currencies **float** against each other. Nobody can print value: a currency can be worth less than its metal, never more.
**Token coins** (face above their metal, like British pennies) are honoured at their metal only, so in shops and at the changer
6 British pennies are worth less than a sixpence even though their face values say otherwise.

## Villagers
- **Biome decides the currency.** Plains, taiga, snow and swamp villagers use Sterling; desert, savanna and jungle villagers use US
  (`BRITISH_VILLAGER_TYPES` in the config). The first coin a villager is paid in locks it for good. A player's own currency can claim a villager
  nobody has paid yet (hold one of its coins when you open the window); the two national currencies can't poach each other's villagers.
- Villagers price in coins, not emeralds. A price is an **amount**, and **any coins of the villager's currency whose worth adds up to it pay**,
  in any mix across the two payment slots. One bread at $10 can be paid with an eagle, or a half eagle and ten half dollars, or 40 quarters.
  Any purity of a coin counts. **The villager keeps the change**: only as many coins as are needed to reach the price are taken (least
  overpayment, then fewest coins) and the rest stay in the slots. Paying with an eagle for a $7 loaf means the villager keeps the extra $3.
  A payment can use at most two kinds of coin (two slots), and offers with a second item cost (a book for an enchanted book) use one slot for it.
- **Picking the trade.** Click a trade in the list to select it, then either put coins in the slots yourself or let the game fill them:
  the list and the click-to-fill read the cheapest payment *from the coins you are carrying* (least overpayment, then fewest coins, then the
  worst money first). If you can't afford it the list shows a plain template price instead. Select the trade you want before placing coins by
  hand: with nothing selected Minecraft takes the first trade your coins happen to cover.
- **Purses.** Coins you pay go into the villager's purse; when a villager *buys* your goods it pays from that purse. **Nothing creates coins.**
- **Gossip.** Villagers near each other pass coins to whoever has less; an unlocked villager adopts the currency it is given.
- **Sales tax is collected in person.** Tax is added to prices, but it is not paid to the owner: the villager keeps the coins and writes down what it owes.
  The owner **sneak + right-clicks the villager with an empty hand**. It pays with the coins it has on hand, biggest first, **rounded down**; whatever it
  can't cover stays owed. A villager holding only big coins pays nothing, so owners want small change in circulation.

## Money Changer
Job site: Coin Press. The only villager that uses emeralds (1 emerald = 400 cents = 1 silver ingot; it buys metal for emeralds). It trades only from its own purse
and takes **5%** on every transaction that crosses currencies at the floating rate: emeralds -> coins, your coins -> another currency's coins, your coins -> emeralds.
It lists its **least intrinsically valuable** coin of each denomination first and keeps the good ones (Gresham's law).

**Change within one currency, up and down, no fee.** For each coin the changer holds in a currency you carry, it offers 1 of that coin
(small coins buy a big one: 10 silver dollars -> 1 eagle) and, for every bigger coin you carry, the bundle that coin breaks into
(1 eagle -> 10 dollars). Like shops these are amounts, so any coins of that currency pay, and only offers you can afford are listed.
It is worth-based, so a token coin buys no more than its metal: in Sterling a crown is honoured at its silver, so a sovereign costs
about 9 crowns, not the 8 the face values suggest. The changer can only hand over coins it holds, so a coin must be in its purse
(players selling it coins, or villager gossip) before you can buy it.

## Commands
```
/currency create <name>                        found a currency (max 3 each)
/currency value <name> <metal> <size> <amount> value of one coin, in your units   (owner)
/currency denom <name> <metal> <size> <label>  name a coin, _ = space, - = clear   (owner)
/currency tax <name> <percent>                 sales tax villagers owe you (0-25)  (owner)
/currency die <name> <size>                    engrave a Blank Die                 (owner)
/currency list | info <name|us|sterling>
```

## Tuning
`MetalworksConfig.java`: US values, emerald value, changer fee (`CHANGER_FEE`, and `CHANGER_SAME_CURRENCY_FEE` for same-currency change, default 0), purity floor, drift, tax limits, biome split, gossip, nugget drops.
