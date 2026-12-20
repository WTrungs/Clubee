package com.clubee.server.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchTextTest {

	@Test
	void dropsVietnameseMarksAndCase() {
		assertThat(SearchText.normalize("  Hóa đơn IN ÁO Đoàn ")).isEqualTo("hoa don in ao doan");
		assertThat(SearchText.normalize(null)).isEmpty();
	}

	@Test
	void slugKeepsAsciiWordsJoinedByDashes() {
		assertThat(SearchText.slug(" CLB Guitar – Đại học (GSV)! ")).isEqualTo("clb-guitar-dai-hoc-gsv");
		assertThat(SearchText.slug("***")).isEmpty();
	}

}
