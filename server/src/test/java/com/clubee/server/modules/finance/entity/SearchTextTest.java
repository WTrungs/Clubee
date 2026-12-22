package com.clubee.server.modules.finance.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchTextTest {

	@Test
	void dropsVietnameseMarksAndCase() {
		assertThat(SearchText.normalize("  Hóa đơn IN ÁO Đoàn ")).isEqualTo("hoa don in ao doan");
		assertThat(SearchText.normalize(null)).isEmpty();
	}

}
