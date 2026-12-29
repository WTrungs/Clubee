package com.clubee.server.modules.file.controller;

import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.service.FileDownload;
import com.clubee.server.modules.file.service.FileService;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class FileController {

	private final FileService fileService;

	@GetMapping("/avatars/{fileId}")
	ResponseEntity<byte[]> avatar(@PathVariable UUID fileId) {
		FileDownload file = fileService.download(FileCategory.AVATAR, fileId);
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_TYPE, file.contentType())
			.cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
			.body(file.content());
	}

}
