package org.jdownloader.api.test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jd.controlling.linkcollector.LinkCollectingJob;
import jd.controlling.linkcollector.LinkOrigin;

import org.appwork.storage.JSonStorage;
import org.appwork.testframework.AWTest;
import org.appwork.utils.net.httpserver.HttpServer;
import org.jdownloader.api.LocalDownloadApi;
import org.jdownloader.api.LocalDownloadOperations;

public class LocalDownloadApiTest extends AWTest {
    private volatile String submitted;
    private volatile String folder;
    private volatile int submissions;
    private volatile long actionId;
    private volatile String search;
    private volatile int offset;
    private volatile int limit;

    public static void main(String[] args) throws Exception {
        AWTest.run();
    }

    @Override
    public void runTest() throws Exception {
        final LinkCollectingJob job = LocalDownloadApi.createJob("https://example.com/a", null);
        assertTrue(job.isAutoConfirmDeepAnalyse(), "API jobs must accept the deep-analysis fallback");
        assertTrue(!job.isDeepAnalyse(), "API jobs must try the normal crawl first");
        assertTrue(!new LinkCollectingJob(LinkOrigin.MYJD.getLinkOriginDetails(), "x").isAutoConfirmDeepAnalyse(), "Other jobs must retain the confirmation dialog");
        final HttpServer server = new HttpServer(0);
        LocalDownloadApi.configureServer(server, true);
        server.registerRequestHandler(new LocalDownloadApi(server, new LocalDownloadApi.Submitter() {
            @Override
            public long submit(String links, String downloadFolder) {
                submitted = links;
                folder = downloadFolder;
                submissions++;
                return 42;
            }
        }, new LocalDownloadOperations() {
            @Override
            public List<Map<String, Object>> list(String value, int start, int count) {
                search = value;
                offset = start;
                limit = count;
                final List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
                final Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("id", "42");
                result.add(item);
                return result;
            }

            @Override
            public boolean remove(long id) {
                actionId = id;
                return id == 42;
            }

            @Override
            public String retry(long id) {
                actionId = id;
                return id == 42 ? "accepted" : "not_found";
            }

            @Override
            public Map<String, Object> verify(long id) {
                actionId = id;
                final Map<String, Object> result = new LinkedHashMap<String, Object>();
                result.put("status", id == 42 ? "match" : "not_found");
                return result;
            }
        }));
        server.start();
        try {
            assertTrue(server.isLocalhostOnly(), "Server must bind only to loopback");
            final int port = server.getActualPort();
            final String host = "127.0.0.1:" + port;
            String response = request(port, "POST", "/downloads", host, "application/json", null, "{\"links\":\"https://example.com/a\\nhttps://example.com/b\"}");
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            assertTrue(response.contains("\"jobId\":\"42\""), response);
            assertTrue("https://example.com/a\nhttps://example.com/b".equals(submitted), "Submitted links must be passed through");
            assertTrue(submissions == 1, "Valid request must submit exactly once");
            response = request(port, "POST", "/downloads", host, "application/json", null, "{\"links\":\"x\",\"downloadFolder\":\"relative\"}");
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            assertTrue(folder == null, "Rejected folder must not be submitted");
            response = request(port, "POST", "/downloads", host, "application/json", null, "{\"links\":\" \"}");
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            response = request(port, "POST", "/downloads", host, "application/json", null, "{\"links\":23}");
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            response = request(port, "POST", "/downloads", host, "application/json", null, "{");
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            response = request(port, "POST", "/downloads", host, "text/plain", null, "{\"links\":\"x\"}");
            assertTrue(response.startsWith("HTTP/1.1 415"), response);
            response = request(port, "POST", "/downloads", host, "application/json", "https://example.com", "{\"links\":\"x\"}");
            assertTrue(response.startsWith("HTTP/1.1 403"), response);
            response = request(port, "POST", "/downloads", "example.com:" + port, "application/json", null, "{\"links\":\"x\"}");
            assertTrue(response.startsWith("HTTP/1.1 403"), response);
            response = request(port, "GET", "/downloads?search=sample&offset=2&limit=5", host, null, null, null);
            assertTrue(response.startsWith("HTTP/1.1 200") && response.contains("\"id\":\"42\""), response);
            assertTrue("sample".equals(search) && offset == 2 && limit == 5, "Search and pagination must reach the backend");
            response = request(port, "GET", "/downloads?limit=0", host, null, null, null);
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            response = request(port, "GET", "/downloads", "example.com:" + port, null, null, null);
            assertTrue(response.startsWith("HTTP/1.1 403"), response);
            response = request(port, "POST", "/downloads/42/retry", host, "application/json", null, "{}");
            assertTrue(response.startsWith("HTTP/1.1 200") && actionId == 42, response);
            response = request(port, "POST", "/downloads/42/verify", host, "application/json", null, "{}");
            assertTrue(response.startsWith("HTTP/1.1 200") && response.contains("\"match\""), response);
            response = request(port, "POST", "/downloads/42/remove", host, "application/json", null, "{}");
            assertTrue(response.startsWith("HTTP/1.1 200") && actionId == 42, response);
            response = request(port, "POST", "/downloads/43/remove", host, "application/json", null, "{}");
            assertTrue(response.startsWith("HTTP/1.1 404"), response);
            response = request(port, "POST", "/downloads/999999999999999999999/retry", host, "application/json", null, "{}");
            assertTrue(response.startsWith("HTTP/1.1 400"), response);
            assertTrue(submissions == 1, "Rejected requests must not submit links");
            final String absoluteFolder = new File(".").getAbsolutePath();
            response = request(port, "POST", "/downloads", host, "application/json", null, "{\"links\":\"x\",\"downloadFolder\":" + JSonStorage.serializeToJson(absoluteFolder) + "}");
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            assertTrue(absoluteFolder.equals(folder), "Absolute download folder must be passed through");
            assertTrue(submissions == 2, "Valid folder request must submit exactly once");
        } finally {
            server.shutdown();
        }
        final HttpServer lanServer = new HttpServer(0);
        LocalDownloadApi.configureServer(lanServer, false);
        lanServer.registerRequestHandler(new LocalDownloadApi(lanServer, new LocalDownloadApi.Submitter() {
            @Override
            public long submit(String links, String downloadFolder) {
                return 42;
            }
        }, new LocalDownloadOperations() {
            @Override
            public List<Map<String, Object>> list(String value, int start, int count) {
                return new ArrayList<Map<String, Object>>();
            }
        }));
        lanServer.start();
        try {
            assertTrue(!lanServer.isLocalhostOnly(), "LAN server must bind all interfaces");
            assertTrue(((InetSocketAddress) lanServer.getLocalAddresses().get(0)).getAddress().isAnyLocalAddress(), "LAN server must bind a wildcard address");
            final int port = lanServer.getActualPort();
            String response = request(port, "GET", "/downloads", "192.168.1.10:" + port, null, null, null);
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            response = request(port, "GET", "/downloads", "jdownloader.local:" + port, null, null, null);
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            response = request(port, "POST", "/downloads", "192.168.1.10:" + port, "application/json", null, "{\"links\":\"https://example.com/a\"}");
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            response = request(port, "POST", "/downloads", "192.168.1.10:" + port, "application/json", "https://example.com", "{\"links\":\"x\"}");
            assertTrue(response.startsWith("HTTP/1.1 403"), response);
            final Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            boolean checkedNetworkAddress = false;
            while (interfaces != null && interfaces.hasMoreElements() && !checkedNetworkAddress) {
                final NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) {
                    continue;
                }
                final Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    final InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress() && !address.isLinkLocalAddress()) {
                        final String networkHost = address.getHostAddress();
                        response = request(networkHost, port, "GET", "/downloads", networkHost + ":" + port, null, null, null);
                        assertTrue(response.startsWith("HTTP/1.1 200"), response);
                        checkedNetworkAddress = true;
                        break;
                    }
                }
            }
        } finally {
            lanServer.shutdown();
        }
    }

    private String request(int port, String method, String path, String host, String contentType, String origin, String body) throws Exception {
        return request("127.0.0.1", port, method, path, host, contentType, origin, body);
    }

    private String request(String address, int port, String method, String path, String host, String contentType, String origin, String body) throws Exception {
        final Socket socket = new Socket(address, port);
        socket.setSoTimeout(5000);
        try {
            final byte[] bytes = body == null ? new byte[0] : body.getBytes("UTF-8");
            final StringBuilder headers = new StringBuilder();
            headers.append(method).append(" ").append(path).append(" HTTP/1.1\r\n");
            headers.append("Host: ").append(host).append("\r\nConnection: close\r\n");
            headers.append("X-AppWork: 1\r\n");
            if (contentType != null) {
                headers.append("Content-Type: ").append(contentType).append("\r\n");
            }
            if (origin != null) {
                headers.append("Origin: ").append(origin).append("\r\n");
            }
            if (body != null) {
                headers.append("Content-Length: ").append(bytes.length).append("\r\n");
            }
            headers.append("\r\n");
            final OutputStream output = socket.getOutputStream();
            output.write(headers.toString().getBytes("ISO-8859-1"));
            output.write(bytes);
            output.flush();
            final InputStream input = socket.getInputStream();
            final ByteArrayOutputStream response = new ByteArrayOutputStream();
            final byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                response.write(buffer, 0, count);
            }
            return new String(response.toByteArray(), "UTF-8");
        } finally {
            socket.close();
        }
    }
}
