package com.clubee.server.modules.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.api.AccountProvisioning;
import com.clubee.server.modules.account.api.NewAccount;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class AvatarFlowIT {

	private static final String ACCESS_KEY = "it-" + UUID.randomUUID();

	private static final String SECRET_KEY = UUID.randomUUID().toString();

	private static final GenericContainer<?> STORAGE = new GenericContainer<>(DockerImageName.parse("chrislusf/seaweedfs:4.56"))
		.withCommand("server", "-s3", "-dir=/data")
		.withEnv("AWS_ACCESS_KEY_ID", ACCESS_KEY)
		.withEnv("AWS_SECRET_ACCESS_KEY", SECRET_KEY)
		.withExposedPorts(8333)
		.waitingFor(Wait.forHttp("/").forPort(8333).forStatusCode(403));

	static {
		STORAGE.start();
	}

	@DynamicPropertySource
	static void storage(DynamicPropertyRegistry registry) {
		registry.add("clubee.storage.endpoint", () -> "http://" + STORAGE.getHost() + ":" + STORAGE.getMappedPort(8333));
		registry.add("clubee.storage.access-key", () -> ACCESS_KEY);
		registry.add("clubee.storage.secret-key", () -> SECRET_KEY);
	}

	@LocalServerPort
	private int port;

	@Autowired
	private AccountProvisioning accountProvisioning;

	@Autowired
	private JsonMapper jsonMapper;

	private final CookieManager cookies = new CookieManager();

	private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

	@Test
	void uploadThenDownloadAvatar() throws Exception {
		accountProvisioning.createIfMissing(
			new NewAccount("avatar@example.com", "Phạm Ảnh", "matkhau123", NewAccount.Kind.ACTIVE_USER));
		send(request("/api/v1/me").GET());
		send(request("/api/v1/auth/login").header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString("{\"email\": \"avatar@example.com\", \"password\": \"matkhau123\"}")));
		byte[] image = noisePng(800);

		HttpResponse<byte[]> uploaded = upload("anh.png", withTrailingData(image));

		assertThat(uploaded.statusCode()).isEqualTo(200);
		String avatarUrl = jsonMapper.readTree(uploaded.body()).path("avatarUrl").asString();
		HttpResponse<byte[]> downloaded = send(request(avatarUrl).GET());
		assertThat(downloaded.statusCode()).isEqualTo(200);
		assertThat(downloaded.headers().firstValue("Content-Type")).hasValue("image/png");
		assertThat(downloaded.body()).isEqualTo(image);

		HttpResponse<byte[]> anonymous = HttpClient.newHttpClient().send(request(avatarUrl).GET().build(),
			HttpResponse.BodyHandlers.ofByteArray());
		assertThat(anonymous.statusCode()).isEqualTo(401);

		assertThat(send(request("/api/v1/files/avatars/" + UUID.randomUUID()).GET()).statusCode()).isEqualTo(404);

		HttpResponse<byte[]> tooLarge = upload("to.png", new byte[15 * 1024 * 1024 + 1]);
		assertThat(tooLarge.statusCode()).isEqualTo(400);
		assertThat(jsonMapper.readTree(tooLarge.body()).path("code").asString()).isEqualTo("INVALID_FILE");
	}

	private static byte[] noisePng(int side) throws Exception {
		BufferedImage picture = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
		Random random = new Random(1);
		for (int x = 0; x < side; x++) {
			for (int y = 0; y < side; y++) {
				picture.setRGB(x, y, random.nextInt());
			}
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ImageIO.write(picture, "png", bytes);
		return bytes.toByteArray();
	}

	private static byte[] withTrailingData(byte[] image) {
		byte[] extra = "vi-tri-chup-anh".getBytes(StandardCharsets.UTF_8);
		byte[] result = Arrays.copyOf(image, image.length + extra.length);
		System.arraycopy(extra, 0, result, image.length, extra.length);
		return result;
	}

	private HttpResponse<byte[]> upload(String fileName, byte[] content) throws Exception {
		String boundary = "clubee-boundary";
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
			+ "\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(content);
		body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return send(request("/api/v1/me/avatar").header("Content-Type", "multipart/form-data; boundary=" + boundary)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())));
	}

	private HttpRequest.Builder request(String path) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
		cookies.getCookieStore().getCookies().stream()
			.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
			.map(HttpCookie::getValue)
			.findFirst()
			.ifPresent(token -> builder.header("X-XSRF-TOKEN", token));
		return builder;
	}

	private HttpResponse<byte[]> send(HttpRequest.Builder request) throws Exception {
		return client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
	}

}
