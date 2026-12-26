package com.digitalwallet.wallet.application.port.in;

import java.util.List;

public record EntryPage(List<EntryView> items, boolean hasMore) {}
