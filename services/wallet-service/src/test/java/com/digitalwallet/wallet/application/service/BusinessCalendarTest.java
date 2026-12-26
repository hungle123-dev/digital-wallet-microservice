package com.digitalwallet.wallet.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BusinessCalendarTest {

    @ParameterizedTest
    @CsvSource({"2026-12-26T16:59:59Z,2026-12-26", "2026-12-26T17:00:00Z,2026-12-27"})
    void dayStartsAtMidnightInVietnam(Instant now, LocalDate expected) {
        BusinessCalendar calendar = new BusinessCalendar(Clock.fixed(now, ZoneOffset.UTC));

        assertThat(calendar.today()).isEqualTo(expected);
    }
}
