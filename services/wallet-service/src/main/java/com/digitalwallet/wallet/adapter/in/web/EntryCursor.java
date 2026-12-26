package com.digitalwallet.wallet.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Encoded so that clients treat it as opaque and never build one themselves. */
record EntryCursor(long entryId) {

    static final EntryCursor NEWEST = new EntryCursor(Long.MAX_VALUE);

    /**
     * Spring MVC converts the query parameter with this method, which must be public to be found.
     */
    public static EntryCursor valueOf(String encoded) {
        byte[] decoded = Base64.getUrlDecoder().decode(encoded);
        return new EntryCursor(Long.parseLong(new String(decoded, StandardCharsets.US_ASCII)));
    }

    String encode() {
        byte[] plain = Long.toString(entryId).getBytes(StandardCharsets.US_ASCII);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain);
    }
}
