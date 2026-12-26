package com.digitalwallet.wallet.adapter.in.web;

import com.digitalwallet.wallet.application.port.in.EntryPage;
import com.digitalwallet.wallet.application.port.in.EntryView;
import com.digitalwallet.wallet.domain.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record EntryPageResponse(List<Item> items, @Nullable String nextCursor) {

    static EntryPageResponse of(EntryPage page) {
        return new EntryPageResponse(
                page.items().stream().map(Item::of).toList(), page.hasMore() ? next(page) : null);
    }

    private static String next(EntryPage page) {
        return new EntryCursor(page.items().getLast().id()).encode();
    }

    /** The id is a string because it is an identifier, not a number to calculate with. */
    record Item(
            String id,
            TransactionType type,
            EntryView.Direction direction,
            long amount,
            String currency,
            long balanceAfter,
            UUID referenceId,
            Instant createdAt) {

        static Item of(EntryView entry) {
            return new Item(
                    Long.toString(entry.id()),
                    entry.type(),
                    entry.direction(),
                    entry.amount(),
                    entry.currency(),
                    entry.balanceAfter(),
                    entry.referenceId(),
                    entry.createdAt());
        }
    }
}
