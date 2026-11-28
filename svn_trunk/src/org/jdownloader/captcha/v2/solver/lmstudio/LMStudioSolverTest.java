package org.jdownloader.captcha.v2.solver.lmstudio;

import java.io.IOException;
import java.io.File;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import com.sun.net.httpserver.HttpServer;
import org.appwork.storage.JSonStorage;
import org.appwork.storage.TypeRef;
import org.appwork.testframework.AWTest;
import org.jdownloader.captcha.v2.ChallengeResponseController;
import org.jdownloader.captcha.v2.ChallengeSolver;
import org.jdownloader.captcha.v2.challenge.stringcaptcha.BasicCaptchaChallenge;
import org.jdownloader.captcha.v2.solverjob.SolverJob;
import org.jdownloader.logging.LogController;

import jd.controlling.ProgressController;
import jd.controlling.linkcrawler.CrawledLink;
import jd.plugins.CryptedLink;
import jd.plugins.DownloadLink;
import jd.plugins.LinkStatus;
import jd.plugins.PluginException;
import jd.plugins.PluginForDecrypt;

public class LMStudioSolverTest extends AWTest {
    public static void main(final String[] args) {
        AWTest.run();
    }

    @Override
    public void runTest() throws Exception {
        assertEquals("KoYy2j", LMStudioSolver.parseAnswer("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\" KoYy2j\\n\"}}]}"));
        assertEquals("A7B9", LMStudioSolver.parseAnswer("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [62, 214, 517, 616]A7B9\"}}]}", true));
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [1,2,3,4]A7B9\\ntext [1,2,3,4]other\"}}]}", true);
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [1,2,3]A7B9\"}}]}", true);
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [1,2,3,4]A7B9 extra\"}}]}", true);
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [1,2,3,4]A7B9\"}}]}");
        assertRejected("{}");
        assertRejected("{\"choices\":[]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"abc\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"I cannot read this image\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"```abc```\"}}]}");
        assertRejected("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"\"}}]}");
        assertRejected("{");
        testModelSequenceAndRejection();
    }

    private void testModelSequenceAndRejection() throws Exception {
        final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final List<String> requests = Collections.synchronizedList(new ArrayList<String>());
        final AtomicInteger mode = new AtomicInteger(1);
        server.createContext("/v1/chat/completions", exchange -> {
            try {
                final InputStream input = exchange.getRequestBody();
                final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                final byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    bytes.write(buffer, 0, count);
                }
                final Map<String, Object> request = JSonStorage.restoreFromString(bytes.toString("UTF-8"), TypeRef.MAP);
                final String model = (String) request.get("model");
                requests.add(model);
                final boolean failure = mode.get() == 2 || (mode.get() == 1 && model.equals("ocr1"));
                final String body = failure ? "error" : mode.get() == 1 && model.equals("ocr2") ? "{" : mode.get() == 3 ? "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"title [62, 214, 517, 616]A7B9\"}}]}" : "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"abc123\"}}]}";
                final byte[] result = body.getBytes("UTF-8");
                exchange.sendResponseHeaders(failure ? 503 : 200, result.length);
                exchange.getResponseBody().write(result);
            } finally {
                exchange.close();
            }
        });
        final File image = File.createTempFile("lmstudio-captcha-test-", ".png");
        final LMStudioSolver solver = LMStudioSolver.getInstance();
        final LMStudioSolverConfig config = ((LMStudioSolverService) solver.getService()).getConfigV3();
        final int oldPort = config.getPort();
        final String oldFirst = config.getFirstOcrModel();
        final String oldSecond = config.getModel();
        final String oldVision = config.getVisionModel();
        try {
            ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", image);
            server.start();
            config.setPort(server.getAddress().getPort());
            config.setFirstOcrModel("ocr1");
            config.setModel("ocr2");
            config.setVisionModel("vision");
            final DownloadLink link = new DownloadLink("https://example.invalid/file");
            SolverJob<String> job = newJob(image, link, solver);
            solver.solve(job);
            assertEquals(Arrays.asList("ocr1", "ocr2", "vision"), new ArrayList<String>(requests));
            assertEquals("abc123", job.getResponse().getValue());
            job.validate();

            requests.clear();
            mode.set(0);
            for (final String model : Arrays.asList("ocr1", "ocr2", "vision")) {
                job = newJob(image, link, solver);
                solver.solve(job);
                assertEquals(model, requests.get(requests.size() - 1));
                job.invalidate();
                assertTrue(solver.shouldRetryRejectedChallenge(job.getChallenge()), "Rejected model response must allow a retry");
            }
            assertEquals(Arrays.asList("ocr1", "ocr2", "vision"), new ArrayList<String>(requests));
            job = newJob(image, link, solver);
            solver.solve(job);
            assertTrue(job.getResponse() == null, "After three rejected answers the manual solver must be used");
            assertEquals(3, requests.size());
            requests.clear();
            job = newJob(image, link, solver);
            solver.solve(job);
            job.invalidate();
            final DownloadLink otherLink = new DownloadLink("https://example.invalid/other");
            job = newJob(image, otherLink, solver);
            solver.solve(job);
            job.validate();
            job = newJob(image, link, solver);
            solver.solve(job);
            job.validate();
            job = newJob(image, link, solver);
            solver.solve(job);
            job.validate();
            assertEquals(Arrays.asList("ocr1", "ocr1", "ocr2", "ocr1"), new ArrayList<String>(requests));
            requests.clear();
            final PluginForDecrypt crawler = new PluginForDecrypt() {
                @Override
                public String getHost() {
                    return "example.invalid";
                }

                @Override
                public ArrayList<DownloadLink> decryptIt(final CryptedLink parameter, final ProgressController progress) {
                    return new ArrayList<DownloadLink>();
                }
            };
            final CrawledLink crawlerLink = new CrawledLink("https://example.invalid/crawl");
            crawler.setCurrentLink(crawlerLink);
            job = newJob(image, null, solver, crawler);
            solver.solve(job);
            job.invalidate();
            assertTrue(solver.shouldRetryRejectedChallenge(job.getChallenge()), "Rejected crawler answer must allow a retry");
            crawler.setCurrentLink(new CrawledLink("https://example.invalid/other"));
            job = newJob(image, null, solver, crawler);
            solver.solve(job);
            job.validate();
            crawler.setCurrentLink(crawlerLink);
            job = newJob(image, null, solver, crawler);
            solver.solve(job);
            job.validate();
            assertEquals(Arrays.asList("ocr1", "ocr1", "ocr2"), new ArrayList<String>(requests));
            requests.clear();
            mode.set(2);
            job = newJob(image, link, solver);
            solver.solve(job);
            assertTrue(job.getResponse() == null, "Failed models must leave the challenge for manual solving");
            assertEquals(Arrays.asList("ocr1", "ocr2", "vision"), new ArrayList<String>(requests));
            requests.clear();
            mode.set(3);
            config.setFirstOcrModel("unlimited-ocr");
            job = newJob(image, link, solver);
            solver.solve(job);
            assertEquals("A7B9", job.getResponse().getValue());
            assertEquals(Collections.singletonList("unlimited-ocr"), new ArrayList<String>(requests));
            job.validate();
            requests.clear();
            mode.set(0);
            config.setFirstOcrModel("ocr1");
            final AtomicInteger crawlerAttempts = new AtomicInteger();
            final PluginForDecrypt retryingCrawler = new PluginForDecrypt() {
                @Override
                public String getHost() {
                    return "example.invalid";
                }

                @Override
                public ArrayList<DownloadLink> decryptIt(final CryptedLink parameter, final ProgressController progress) throws Exception {
                    crawlerAttempts.incrementAndGet();
                    ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", image);
                    final SolverJob<String> currentJob = newJob(image, null, solver, this);
                    addChallenge(currentJob.getChallenge());
                    solver.solve(currentJob);
                    if (currentJob.getResponse() != null) {
                        throw new PluginException(LinkStatus.ERROR_CAPTCHA);
                    }
                    return new ArrayList<DownloadLink>();
                }
            };
            retryingCrawler.setLogger(LogController.getInstance().getLogger("LMStudioCrawlerTest"));
            assertTrue(retryingCrawler.decryptLink(new CrawledLink(new CryptedLink("https://example.invalid/retry", null))) != null, "Crawler must complete after trying the models");
            assertEquals(Integer.valueOf(4), Integer.valueOf(crawlerAttempts.get()));
            assertEquals(Arrays.asList("ocr1", "ocr2", "vision"), new ArrayList<String>(requests));
        } finally {
            server.stop(0);
            config.setPort(oldPort);
            config.setFirstOcrModel(oldFirst);
            config.setModel(oldSecond);
            config.setVisionModel(oldVision);
            if (!image.delete()) {
                image.deleteOnExit();
            }
        }
    }

    private SolverJob<String> newJob(final File image, final DownloadLink link, final LMStudioSolver solver) {
        return newJob(image, link, solver, null);
    }

    private SolverJob<String> newJob(final File image, final DownloadLink link, final LMStudioSolver solver, final PluginForDecrypt crawler) {
        final BasicCaptchaChallenge challenge = new BasicCaptchaChallenge("test", image, null, null, crawler, 0) {
            @Override
            public DownloadLink getDownloadLink() {
                return link;
            }
        };
        final SolverJob<String> job = new SolverJob<String>(ChallengeResponseController.getInstance(), challenge, Collections.<ChallengeSolver<String>>singletonList(solver));
        job.setLogger(LogController.getInstance().getLogger("LMStudioSolverTest"));
        challenge.initController(job);
        return job;
    }

    private void assertRejected(final String json) throws Exception {
        assertRejected(json, false);
    }

    private void assertRejected(final String json, final boolean unlimitedOcr) throws Exception {
        boolean rejected = false;
        try {
            LMStudioSolver.parseAnswer(json, unlimitedOcr);
        } catch (IOException expected) {
            rejected = true;
        }
        assertTrue(rejected, "Response must be rejected: " + json);
    }
}
