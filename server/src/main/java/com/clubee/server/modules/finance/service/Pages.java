package com.clubee.server.modules.finance.service;

import com.clubee.server.common.response.PageResponse;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class Pages {

	static final int MAX_SIZE = 200;

	private static final int MAX_PAGE = 100_000;

	private Pages() {
	}

	static PageRequest request(int page, int size, Sort sort) {
		return PageRequest.of(Math.clamp(page, 0, MAX_PAGE), Math.clamp(size, 1, MAX_SIZE), sort);
	}

	static <T, R> PageResponse<R> slice(List<T> items, int page, int size, int defaultSize,
		Function<T, R> mapper) {
		int pageNumber = Math.clamp(page, 0, MAX_PAGE);
		int pageSize = size <= 0 ? defaultSize : Math.min(size, MAX_SIZE);
		int from = (int) Math.min((long) pageNumber * pageSize, items.size());
		int to = Math.min(from + pageSize, items.size());
		List<R> content = items.subList(from, to).stream().map(mapper).toList();
		int totalPages = (items.size() + pageSize - 1) / pageSize;
		return new PageResponse<>(content, pageNumber, pageSize, items.size(), totalPages);
	}

}
