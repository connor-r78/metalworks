package com.example.metalworks.currency;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Client-side copy of the currency table (names, owners, values, tax) so tooltips can show values. */
public final class CurrencyCache {
    private CurrencyCache() {}

    private static volatile Map<UUID, Currency> currencies = Map.of();

    public static void replace(Collection<Currency> all) {
        Map<UUID, Currency> m = new HashMap<>();
        for (Currency c : all) {
            if (c.id != null) m.put(c.id, c);
        }
        currencies = m;
    }

    public static Currency get(UUID id) {
        return id == null || Currency.STANDARD_ID.equals(id) ? Currency.standard() : currencies.get(id);
    }
}
