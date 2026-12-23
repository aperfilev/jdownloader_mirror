package org.jdownloader.api;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import jd.controlling.linkcollector.LinkCollectingJob;
import jd.controlling.linkcollector.LinkCollector;
import jd.controlling.linkcollector.LinkCollector.MoveToDownloadlistMode;
import jd.controlling.linkcollector.LinkOrigin;
import jd.controlling.linkcrawler.CrawledLink;
import jd.controlling.linkcrawler.CrawledLinkModifier;
import jd.controlling.linkcrawler.modifier.DownloadFolderModifier;

import org.appwork.net.protocol.http.HTTPConstants.ResponseCode;
import org.appwork.remoteapi.exceptions.BasicRemoteAPIException;
import org.appwork.shutdown.ShutdownController;
import org.appwork.shutdown.ShutdownEvent;
import org.appwork.shutdown.ShutdownRequest;
import org.appwork.storage.JSonStorage;
import org.appwork.storage.TypeRef;
import org.appwork.utils.net.HTTPHeader;
import org.appwork.utils.net.httpconnection.RequestMethod;
import org.appwork.utils.net.httpserver.AllowAllSocketAddressValidator;
import org.appwork.utils.net.httpserver.HttpServer;
import org.appwork.utils.net.httpserver.handler.HttpRequestHandler;
import org.appwork.utils.net.httpserver.requests.AbstractGetRequest;
import org.appwork.utils.net.httpserver.requests.AbstractPostRequest;
import org.appwork.utils.net.httpserver.requests.HttpRequest;
import org.appwork.utils.net.httpserver.responses.HttpResponse;

public class LocalDownloadApi implements HttpRequestHandler {
    private static final int MAX_BODY_SIZE = 1024 * 1024;
    private final HttpServer server;
    private final Submitter submitter;
    private final LocalDownloadOperations operations;

    public interface Submitter {
        long submit(String links, String downloadFolder);
    }

    public LocalDownloadApi(HttpServer server, Submitter submitter) {
        this(server, submitter, new LocalDownloadOperations());
    }

    public LocalDownloadApi(HttpServer server, Submitter submitter, LocalDownloadOperations operations) {
        this.server = server;
        this.submitter = submitter;
        this.operations = operations;
    }

    public static LinkCollectingJob createJob(String links, String downloadFolder) {
        final LinkCollectingJob job = new LinkCollectingJob(LinkOrigin.MYJD.getLinkOriginDetails(), links);
        job.setAssignJobID(true);
        job.setAutoConfirmDeepAnalyse(true);
        if (downloadFolder != null) {
            job.addPostPackagizerModifier(new DownloadFolderModifier(downloadFolder, true));
        }
        job.addPostPackagizerModifier(new CrawledLinkModifier() {
            @Override
            public boolean modifyCrawledLink(CrawledLink link) {
                MoveToDownloadlistMode.CONFIRM.applyTo(link);
                return true;
            }
        });
        return job;
    }

    public static void configureServer(HttpServer server, boolean localhostOnly) {
        server.setLocalhostOnly(localhostOnly);
        server.setSocketAddressValidator(new AllowAllSocketAddressValidator());
        server.setAllowedMethods(RequestMethod.GET, RequestMethod.POST);
    }

    public static void start(int port, boolean localhostOnly) throws IOException {
        if (port < 1 || port > 65535) {
            throw new IOException("Invalid local download API port: " + port);
        }
        final HttpServer server = new HttpServer(port);
        configureServer(server, localhostOnly);
        server.registerRequestHandler(new LocalDownloadApi(server, new Submitter() {
            @Override
            public long submit(String links, String downloadFolder) {
                final LinkCollectingJob job = createJob(links, downloadFolder);
                LinkCollector.getInstance().getAddLinksThread(job, null).start();
                return job.getUniqueAlltimeID().getID();
            }
        }));
        server.start();
        ShutdownController.getInstance().addShutdownEvent(new ShutdownEvent() {
            @Override
            public void onShutdown(ShutdownRequest request) {
                server.shutdown();
            }
        });
    }

    @Override
    public boolean onGetRequest(AbstractGetRequest request, HttpResponse response) throws BasicRemoteAPIException {
        if (!"/downloads".equals(request.getRequestedPath())) {
            return false;
        }
        if (!isAllowed(request)) {
            return reply(response, ResponseCode.ERROR_FORBIDDEN, "{\"error\":\"Non-browser requests only; check Host\"}");
        }
        try {
            final String offsetValue = request.getParameterbyKey("offset");
            final String limitValue = request.getParameterbyKey("limit");
            if ((offsetValue != null && !offsetValue.matches("[0-9]{1,9}")) || (limitValue != null && !limitValue.matches("[0-9]{1,3}"))) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"Invalid pagination\"}");
            }
            final int offset = offsetValue == null ? 0 : Integer.parseInt(offsetValue);
            final int limit = limitValue == null ? 100 : Integer.parseInt(limitValue);
            if (limit < 1 || limit > 500) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"limit must be between 1 and 500\"}");
            }
            return reply(response, ResponseCode.SUCCESS_OK, JSonStorage.serializeToJson(operations.list(request.getParameterbyKey("search"), offset, limit)));
        } catch (IOException e) {
            throw new BasicRemoteAPIException(e);
        }
    }

    @Override
    public boolean onPostRequest(AbstractPostRequest request, HttpResponse response) throws BasicRemoteAPIException {
        final String path = request.getRequestedPath();
        if (!"/downloads".equals(path) && !path.matches("/downloads/[0-9]+/(retry|remove|verify)")) {
            return false;
        }
        if (!isAllowed(request)) {
            return reply(response, ResponseCode.ERROR_FORBIDDEN, "{\"error\":\"Non-browser requests only; check Host\"}");
        }
        final String contentType = request.getRequestHeaders().getValue("Content-Type");
        if (contentType == null || !contentType.matches("(?i)^application/json\\s*(;\\s*charset\\s*=\\s*utf-8\\s*)?$") || request.getRequestHeaders().getValue("Content-Encoding") != null || request.getRequestHeaders().getValue("Transfer-Encoding") != null) {
            return reply(response, ResponseCode.UNSUPPORTED_MEDIA_TYPE, "{\"error\":\"Expected uncompressed application/json\"}");
        }
        final String lengthHeader = request.getRequestHeaders().getValue("Content-Length");
        if (lengthHeader == null || !lengthHeader.matches("[0-9]{1,10}")) {
            return reply(response, ResponseCode.LENGTH_REQUIRED, "{\"error\":\"Content-Length required\"}");
        }
        final long length = Long.parseLong(lengthHeader);
        if (length > MAX_BODY_SIZE) {
            return reply(response, ResponseCode.REQUEST_ENTITY_TOO_LARGE, "{\"error\":\"Request too large\"}");
        }
        try {
            final InputStream input = request.getInputStream();
            final ByteArrayOutputStream body = new ByteArrayOutputStream((int) length);
            final byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                body.write(buffer, 0, count);
                if (body.size() > MAX_BODY_SIZE) {
                    return reply(response, ResponseCode.REQUEST_ENTITY_TOO_LARGE, "{\"error\":\"Request too large\"}");
                }
            }
            if (body.size() != length) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"Incomplete request body\"}");
            }
            final Map<String, Object> data;
            try {
                data = JSonStorage.restoreFromString(new String(body.toByteArray(), "UTF-8"), TypeRef.MAP);
            } catch (RuntimeException e) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"Invalid JSON object\"}");
            }
            if (data == null) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"Expected JSON object\"}");
            }
            if (!"/downloads".equals(path)) {
                final String[] parts = path.split("/");
                final long id;
                try {
                    id = Long.parseLong(parts[2]);
                } catch (NumberFormatException e) {
                    return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"Invalid download ID\"}");
                }
                if ("verify".equals(parts[3])) {
                    final Map<String, Object> result = operations.verify(id);
                    final String status = (String) result.get("status");
                    if ("not_found".equals(status)) {
                        return reply(response, ResponseCode.ERROR_NOT_FOUND, JSonStorage.serializeToJson(result));
                    } else if ("conflict".equals(status) || "changed".equals(status)) {
                        return reply(response, ResponseCode.ERROR_CONFLICT, JSonStorage.serializeToJson(result));
                    } else if (!"match".equals(status) && !"mismatch".equals(status) && !"no_checksum".equals(status) && !"file_missing".equals(status)) {
                        return reply(response, ResponseCode.SERVERERROR_INTERNAL, JSonStorage.serializeToJson(result));
                    }
                    return reply(response, ResponseCode.SUCCESS_OK, JSonStorage.serializeToJson(result));
                } else if ("remove".equals(parts[3])) {
                    if (!operations.remove(id)) {
                        return reply(response, ResponseCode.ERROR_NOT_FOUND, "{\"error\":\"Download not found\"}");
                    }
                } else {
                    final String result = operations.retry(id);
                    if ("not_found".equals(result)) {
                        return reply(response, ResponseCode.ERROR_NOT_FOUND, "{\"error\":\"Download not found\"}");
                    } else if ("conflict".equals(result)) {
                        return reply(response, ResponseCode.ERROR_CONFLICT, "{\"error\":\"Download is disabled or already finished\"}");
                    } else if (!"accepted".equals(result)) {
                        return reply(response, ResponseCode.SERVERERROR_INTERNAL, "{\"error\":\"Unable to queue retry\"}");
                    }
                }
                return reply(response, ResponseCode.SUCCESS_OK, "{\"status\":\"accepted\"}");
            }
            if (!(data.get("links") instanceof String) || ((String) data.get("links")).trim().length() == 0) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"links must be a non-empty string\"}");
            }
            final Object folder = data.get("downloadFolder");
            if (data.containsKey("downloadFolder") && (!(folder instanceof String) || !new File((String) folder).isAbsolute())) {
                return reply(response, ResponseCode.ERROR_BAD_REQUEST, "{\"error\":\"downloadFolder must be an absolute path\"}");
            }

            final long id = submitter.submit((String) data.get("links"), (String) folder);
            return reply(response, ResponseCode.SUCCESS_OK, "{\"jobId\":\"" + id + "\",\"status\":\"accepted\"}");
        } catch (IOException e) {
            throw new BasicRemoteAPIException(e);
        }
    }

    private boolean isAllowed(HttpRequest request) {
        final String host = request.getRequestHeaders().getValue("Host");
        final String port = ":" + server.getActualPort();
        return host != null && host.length() > 0 && (!server.isLocalhostOnly() || host.equalsIgnoreCase("localhost" + port) || host.equals("127.0.0.1" + port) || host.equalsIgnoreCase("[::1]" + port)) && request.getRequestHeaders().getValue("Origin") == null;
    }

    private boolean reply(HttpResponse response, ResponseCode code, String json) throws BasicRemoteAPIException {
        try {
            final byte[] bytes = json.getBytes("UTF-8");
            response.setResponseCode(code);
            response.getResponseHeaders().add(new HTTPHeader("Content-Type", "application/json; charset=utf-8"));
            response.getResponseHeaders().add(new HTTPHeader("Content-Length", Integer.toString(bytes.length)));
            response.getResponseHeaders().add(new HTTPHeader("Cache-Control", "no-store"));
            response.getOutputStream(true).write(bytes);
            return true;
        } catch (IOException e) {
            throw new BasicRemoteAPIException(e);
        }
    }
}
