package br.com.vinisantosdev.model;

import br.com.vinisantosdev.resource.ApiException;
import java.time.*;
import java.util.*;

public record AccountLedger(int schema, List<Wallet> wallets, List<Entry> entries) {
    public record Wallet(UUID id, String name) {}
    public record Entry(UUID id, String type, LocalDate date, UUID walletId, UUID toWalletId, long sats, Long cents, String note) {}
    public static AccountLedger empty() { return new AccountLedger(1, List.of(), List.of()); }
    public AccountLedger validate(Clock clock) {
        if (schema != 1 || wallets == null || entries == null || wallets.size() > 50 || entries.size() > 5000) invalid();
        Set<UUID> ids = new HashSet<>(), txIds = new HashSet<>();
        Map<UUID,Long> balances = new HashMap<>();
        for (var w : wallets) {
            if (w == null || w.id() == null || w.name() == null || w.name().isBlank() || w.name().length() > 60 || !ids.add(w.id())) invalid();
            balances.put(w.id(), 0L);
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("America/Sao_Paulo")));
        for (var e : entries) {
            if (e == null || e.id() == null || !txIds.add(e.id()) || e.type() == null || !Set.of("BUY","SELL","TRANSFER","RECEIVE").contains(e.type()) || e.date() == null || e.date().isAfter(today) || e.date().isBefore(LocalDate.of(2009,1,3)) || !ids.contains(e.walletId()) || e.sats() <= 0 || e.sats() > 2_100_000_000_000_000L || e.note() == null || e.note().length() > 200) invalid();
            if (Set.of("BUY","SELL").contains(e.type())) {
                if (e.cents() == null || e.cents() <= 0 || e.cents() > 100_000_000_000L || e.toWalletId() != null) invalid();
            } else if (e.cents() != null) invalid();
            if (e.type().equals("TRANSFER")) {
                if (!ids.contains(e.toWalletId()) || e.walletId().equals(e.toWalletId())) invalid();
            } else if (e.toWalletId() != null) invalid();
        }
        // Stable ordering preserves the user's entry order for equal dates.
        for (var e : entries.stream().sorted(Comparator.comparing(Entry::date)).toList()) {
            long change = Set.of("SELL","TRANSFER").contains(e.type()) ? -e.sats() : e.sats();
            balances.compute(e.walletId(), (k,v) -> v + change);
            if (e.type().equals("TRANSFER")) balances.compute(e.toWalletId(), (k,v) -> v + e.sats());
            if (balances.values().stream().anyMatch(v -> v < 0 || v > 2_100_000_000_000_000L) || balances.values().stream().mapToLong(Long::longValue).sum() > 2_100_000_000_000_000L) invalid();
        }
        return new AccountLedger(schema, List.copyOf(wallets), List.copyOf(entries));
    }
    private static void invalid() { throw new ApiException(400,"PATRIMONIO_INVALIDO","Confira carteiras, datas, quantidades e valores. Uma saída não pode deixar saldo negativo."); }
}
