package com.clubee.server.modules.club.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExcerptsTest {

	@Test
	void shortTextStaysWholeOnOneLine() {
		assertThat(Excerpts.of("  Dòng đầu.\n\n\tDòng\u00a0\u3000hai.  ")).isEqualTo("Dòng đầu. Dòng hai.");
		assertThat(Excerpts.of("a".repeat(160))).isEqualTo("a".repeat(160));
	}

	@Test
	void longTextIsCutAtTheLastWordBreak() {
		assertThat(Excerpts.of("a".repeat(120) + " " + "b".repeat(38) + " ccc"))
			.isEqualTo("a".repeat(120) + " " + "b".repeat(38) + "…");
		assertThat(Excerpts.of("a".repeat(97) + " " + "b".repeat(100))).isEqualTo("a".repeat(97) + "…");
	}

	@Test
	void wordBreakTooEarlyIsIgnored() {
		assertThat(Excerpts.of("a".repeat(96) + " " + "b".repeat(100)))
			.isEqualTo("a".repeat(96) + " " + "b".repeat(63) + "…");
		assertThat(Excerpts.of("a".repeat(161))).isEqualTo("a".repeat(160) + "…");
	}

	@Test
	void emojiIsNeverSplit() {
		assertThat(Excerpts.of("a".repeat(159) + "🎵🎵")).isEqualTo("a".repeat(159) + "…");
		assertThat(Excerpts.of("a".repeat(158) + "🎵🎵")).isEqualTo("a".repeat(158) + "🎵…");
	}

}
