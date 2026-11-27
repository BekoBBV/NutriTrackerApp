package com.bekob.nutriscan.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogSafeTest {

    @Test
    void newlinesCannotStartAForgedLogLine() {
        assertThat(LogSafe.clean("rice\r\n2026-11-27 ERROR fake entry")).isEqualTo("rice__2026-11-27 ERROR fake entry");
        assertThat(LogSafe.clean("tab\there")).isEqualTo("tab_here");
    }

    @Test
    void normalTextIncludingCyrillicIsUnchanged() {
        assertThat(LogSafe.clean("Банан, сок 250 ml")).isEqualTo("Банан, сок 250 ml");
        assertThat(LogSafe.clean(null)).isEqualTo("null");
    }

    @Test
    void longTextIsCut() {
        assertThat(LogSafe.clean("x".repeat(1000))).hasSize(LogSafe.MAX_LENGTH + 3).endsWith("...");
    }
}
