package com.csrevision;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

final class HttpProbe {

	private HttpProbe() {
	}

	static HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			URI uri = URI.create("http://127.0.0.1:" + port + path);
			return client.send(HttpRequest.newBuilder(uri).build(), BodyHandlers.ofString());
		}
	}
}
