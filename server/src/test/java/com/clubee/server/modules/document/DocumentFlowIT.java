package com.clubee.server.modules.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.api.FileCategory;
import com.clubee.server.modules.file.api.StoredFileContent;
import com.clubee.server.modules.file.service.FileService;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class DocumentFlowIT {

	private static final byte[] PDF_V1 = "%PDF-1.4 version 1 content".getBytes(StandardCharsets.UTF_8);

	private static final byte[] PDF_V2 = "%PDF-1.4 version 2 updated".getBytes(StandardCharsets.UTF_8);

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@MockitoBean
	private FileService fileStorage;

	@Test
	void documentUploadVersioningDownloadHideRestoreFlow() throws Exception {
		Map<UUID, StoredFileContent> store = new ConcurrentHashMap<>();
		when(fileStorage.store(any(FileCategory.class), any(UUID.class), any(String.class), any(byte[].class)))
			.thenAnswer(inv -> {
				UUID id = UUID.randomUUID();
				store.put(id, new StoredFileContent(inv.getArgument(2), inv.getArgument(3)));
				return id;
			});
		when(fileStorage.load(any(FileCategory.class), any(UUID.class)))
			.thenAnswer(inv -> store.get(inv.getArgument(1)));

		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("doc-founder-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.sendJson("POST", "/clubs", """
			{"name": "CLB Tài liệu %s", "shortName": "TL", "field": "Học thuật", "description": "CLB tài liệu."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		HttpResponse<String> scopes = founder.sendJson("GET", "/clubs/" + clubId + "/document-scopes", null);
		assertThat(scopes.statusCode()).isEqualTo(200);
		assertThat(json(scopes).size()).isGreaterThanOrEqualTo(1);

		HttpResponse<String> uploaded = founder.sendMultipart("/clubs/" + clubId + "/documents", Map.of(
			"title", "Điều lệ hoạt động " + marker,
			"description", "Bản điều lệ năm học mới",
			"ownerType", "CLUB",
			"visibility", "CLUB",
			"tags", "điều lệ"), "dieu-le.pdf", "application/pdf", PDF_V1);
		assertThat(uploaded.statusCode()).isEqualTo(201);
		String docId = json(uploaded).path("id").asString();
		long version = json(uploaded).path("version").asLong();
		assertThat(json(uploaded).path("currentVersion").asInt()).isEqualTo(1);

		HttpResponse<String> newVer = founder.sendMultipart("/clubs/" + clubId + "/documents/" + docId + "/versions", Map.of(
			"note", "Cập nhật điều khoản mới",
			"version", String.valueOf(version)), "dieu-le-v2.pdf", "application/pdf", PDF_V2);
		assertThat(newVer.statusCode()).isEqualTo(201);
		assertThat(json(newVer).path("currentVersion").asInt()).isEqualTo(2);
		assertThat(json(newVer).path("versions").size()).isEqualTo(2);
		long v2 = json(newVer).path("version").asLong();

		HttpResponse<byte[]> dlCurrent = founder.getBytes("/clubs/" + clubId + "/documents/" + docId + "/file");
		assertThat(dlCurrent.statusCode()).isEqualTo(200);
		assertThat(dlCurrent.body()).isEqualTo(PDF_V2);

		HttpResponse<byte[]> dlV1 = founder.getBytes("/clubs/" + clubId + "/documents/" + docId + "/versions/1/file");
		assertThat(dlV1.statusCode()).isEqualTo(200);
		assertThat(dlV1.body()).isEqualTo(PDF_V1);

		HttpResponse<String> facets = founder.sendJson("GET", "/clubs/" + clubId + "/documents/facets", null);
		assertThat(facets.statusCode()).isEqualTo(200);
		assertThat(json(facets).path("tags").toString()).contains("điều lệ");

		HttpResponse<String> hidden = founder.sendJson("POST", "/clubs/" + clubId + "/documents/" + docId + "/hiding", """
			{"reason": "Đã thay thế bằng bản mới hơn", "version": %d}
			""".formatted(v2));
		assertThat(hidden.statusCode()).isEqualTo(200);
		assertThat(json(hidden).path("hidden").isNull()).isFalse();
		long vHidden = json(hidden).path("version").asLong();

		HttpResponse<String> restored = founder.sendJson(
			"POST", "/clubs/" + clubId + "/documents/" + docId + "/restoration", """
			{"version": %d}
			""".formatted(vHidden));
		assertThat(restored.statusCode()).isEqualTo(200);
		assertThat(json(restored).path("hidden").isNull()).isTrue();
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.sendJson("GET", "/me", null);
		HttpResponse<String> register = session.sendJson("POST", "/auth/register", """
			{"fullName": "Nguyễn Tài Liệu", "email": "%s", "password": "Password123", %s}
			""".formatted(email, StudentFixtures.fields(email)));
		assertThat(register.statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		HttpResponse<String> login = session.sendJson("POST", "/auth/login", """
			{"email": "%s", "password": "Password123"}
			""".formatted(email));
		assertThat(login.statusCode()).isEqualTo(200);
		return session;
	}

	private JsonNode json(HttpResponse<String> response) throws Exception {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<String> sendJson(String method, String path, String body) throws Exception {
			HttpRequest.Builder builder = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path));
			if (body != null) {
				builder.header("Content-Type", "application/json");
				builder.method(method, HttpRequest.BodyPublishers.ofString(body));
			}
			else {
				builder.method(method, HttpRequest.BodyPublishers.noBody());
			}
			String xsrf = xsrfToken();
			if (xsrf != null && !"GET".equals(method)) {
				builder.header("X-XSRF-TOKEN", xsrf);
			}
			return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> getBytes(String path) throws Exception {
			HttpRequest req = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path))
				.GET()
				.build();
			return client.send(req, HttpResponse.BodyHandlers.ofByteArray());
		}

		HttpResponse<String> sendMultipart(
				String path, Map<String, String> fields, String fileName, String contentType, byte[] bytes) throws Exception {
			String boundary = "----ClubeeDocBoundary" + UUID.randomUUID().toString().replace("-", "");
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			for (Map.Entry<String, String> e : fields.entrySet()) {
				out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
				out.write(("Content-Disposition: form-data; name=\"" + e.getKey() + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
				out.write((e.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
			}
			out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
			out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n").getBytes(StandardCharsets.UTF_8));
			out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
			out.write(bytes);
			out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

			HttpRequest.Builder builder = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path))
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));
			String xsrf = xsrfToken();
			if (xsrf != null) {
				builder.header("X-XSRF-TOKEN", xsrf);
			}
			return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		}

		private String xsrfToken() {
			return cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
				.map(HttpCookie::getValue)
				.findFirst()
				.orElse(null);
		}

	}

}
