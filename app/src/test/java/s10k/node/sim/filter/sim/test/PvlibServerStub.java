/* ==================================================================
 * PvlibServerStub.java - 15 Dec 2026 7:28:24 am
 *
 * Copyright 2026 SolarNetwork.net Dev Team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ==================================================================
 */

package s10k.node.sim.filter.sim.test;

import static java.nio.charset.StandardCharsets.UTF_8;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import com.sun.net.httpserver.HttpServer;

/**
 * A stand-in for the {@code sn-pvlib-server.py} pvlib server: it answers each
 * request to one path with the same status and JSON body, and keeps the
 * requests.
 *
 * @author matt
 * @version 1.0
 */
public final class PvlibServerStub implements AutoCloseable {

	/**
	 * A request the server received.
	 *
	 * @param method
	 *        the HTTP method
	 * @param path
	 *        the request path
	 * @param body
	 *        the request body
	 */
	public record Request(String method, String path, String body) {

	}

	private final HttpServer server;
	private final List<Request> requests = new CopyOnWriteArrayList<>();

	/**
	 * Start a server on a free port of the loopback address.
	 *
	 * @param path
	 *        the path of the calculation, such as {@code /ghi-to-poa}
	 * @param status
	 *        the HTTP status to respond with
	 * @param json
	 *        the JSON body to respond with
	 * @throws IOException
	 *         if the server cannot start
	 */
	public PvlibServerStub(String path, int status, String json) throws IOException {
		super();
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext(path, exchange -> {
			try (exchange) {
				requests.add(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
						new String(exchange.getRequestBody().readAllBytes(), UTF_8)));
				final byte[] body = json.getBytes(UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(status, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			}
		});
		server.start();
	}

	/**
	 * Get the server's URL, as a Server URL setting.
	 *
	 * @return the URL, with a trailing slash, which the filters remove
	 */
	public String url() {
		return "http://127.0.0.1:%d/".formatted(server.getAddress().getPort());
	}

	/**
	 * Get the requests the server received.
	 *
	 * @return the requests
	 */
	public List<Request> requests() {
		return requests;
	}

	@Override
	public void close() {
		server.stop(0);
	}

}
