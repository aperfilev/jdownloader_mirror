package org.jdownloader.captcha.v2.solver.lmstudio;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import org.appwork.storage.JSonStorage;
import org.appwork.storage.TypeRef;
import org.appwork.utils.images.IconIO;
import org.jdownloader.captcha.v2.Challenge;
import org.jdownloader.captcha.v2.ChallengeSolver;
import org.jdownloader.captcha.v2.challenge.stringcaptcha.BasicCaptchaChallenge;
import org.jdownloader.captcha.v2.challenge.stringcaptcha.CaptchaResponse;
import org.jdownloader.captcha.v2.solver.jac.SolverException;
import org.jdownloader.captcha.v2.solverjob.SolverJob;

import jd.plugins.CaptchaType.CAPTCHA_TYPE;

public class LMStudioSolver extends ChallengeSolver<String> {
    private static final LMStudioSolver INSTANCE = new LMStudioSolver();

    public static LMStudioSolver getInstance() {
        return INSTANCE;
    }

    private LMStudioSolver() {
        super(new LMStudioSolverService(), 1);
    }

    @Override
    public Set<CAPTCHA_TYPE> getSupportedCaptchaTypes() {
        return EnumSet.of(CAPTCHA_TYPE.IMAGE);
    }

    @Override
    public ChallengeVetoReason getUnsupportedReason(final Challenge<?> challenge) {
        final ChallengeVetoReason reason = super.getUnsupportedReason(challenge);
        if (reason != null) {
            return reason;
        }
        return challenge instanceof BasicCaptchaChallenge ? null : ChallengeVetoReason.UNSUPPORTED_BY_SOLVER;
    }

    private LMStudioSolverConfig getConfig() {
        return ((LMStudioSolverService) getService()).getConfigV3();
    }

    @Override
    public void solve(final SolverJob<String> job) throws InterruptedException, SolverException {
        final BasicCaptchaChallenge challenge = (BasicCaptchaChallenge) job.getChallenge();
        try {
            checkInterruption();
            final String answer = requestAnswer(challenge);
            checkInterruption();
            job.addAnswer(new CaptchaResponse(challenge, this, answer));
        } catch (IOException e) {
            job.getChallenge().sendStatsError(this, e);
            throw new SolverException(e);
        }
    }

    private String requestAnswer(final BasicCaptchaChallenge challenge) throws IOException {
        final LMStudioSolverConfig config = getConfig();
        final String model = config.getModel();
        if (model == null || model.trim().length() == 0) {
            throw new IOException("LM Studio model ID is empty");
        }
        if (challenge.getImageFile() == null || !challenge.getImageFile().isFile()) {
            throw new IOException("Captcha image is missing");
        }
        final BufferedImage image = ImageIO.read(challenge.getImageFile());
        if (image == null) {
            throw new IOException("Captcha image format is not supported");
        }
        final Map<String, Object> text = new HashMap<String, Object>();
        text.put("type", "text");
        text.put("text", "Read the characters in this image. Return only the exact characters, preserving uppercase and lowercase. Do not explain.");
        final Map<String, Object> imageURL = new HashMap<String, Object>();
        imageURL.put("url", "data:" + IconIO.toDataUrl(image, IconIO.DataURLFormat.PNG));
        final Map<String, Object> imagePart = new HashMap<String, Object>();
        imagePart.put("type", "image_url");
        imagePart.put("image_url", imageURL);
        final List<Object> content = new ArrayList<Object>();
        content.add(text);
        content.add(imagePart);
        final Map<String, Object> message = new HashMap<String, Object>();
        message.put("role", "user");
        message.put("content", content);
        final List<Object> messages = new ArrayList<Object>();
        messages.add(message);
        final Map<String, Object> request = new HashMap<String, Object>();
        request.put("model", model.trim());
        request.put("messages", messages);
        request.put("temperature", Integer.valueOf(0));
        request.put("max_tokens", Integer.valueOf(128));
        final byte[] body = JSonStorage.serializeToJson(request).getBytes("UTF-8");
        final URL url = new URL("http", "127.0.0.1", config.getPort(), "/v1/chat/completions");
        final HttpURLConnection connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout((int) TimeUnit.SECONDS.toMillis(config.getRequestTimeoutSeconds()));
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            final OutputStream output = connection.getOutputStream();
            try {
                output.write(body);
            } finally {
                output.close();
            }
            final int status = connection.getResponseCode();
            if (status != 200) {
                throw new IOException("LM Studio returned HTTP " + status + " for model " + model);
            }
            final InputStream input = connection.getInputStream();
            final ByteArrayOutputStream response = new ByteArrayOutputStream();
            try {
                final byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (response.size() + count > 1048576) {
                        throw new IOException("LM Studio response is too large");
                    }
                    response.write(buffer, 0, count);
                }
            } finally {
                input.close();
            }
            return parseAnswer(response.toString("UTF-8"));
        } finally {
            connection.disconnect();
        }
    }

    static String parseAnswer(final String json) throws IOException {
        final Map<String, Object> response = JSonStorage.restoreFromString(json, TypeRef.MAP);
        if (response == null || !(response.get("choices") instanceof List)) {
            throw new IOException("LM Studio returned a response without choices");
        }
        final List<?> choices = (List<?>) response.get("choices");
        if (choices.isEmpty() || !(choices.get(0) instanceof Map)) {
            throw new IOException("LM Studio returned no answer");
        }
        final Map<?, ?> choice = (Map<?, ?>) choices.get(0);
        if (!"stop".equals(choice.get("finish_reason")) || !(choice.get("message") instanceof Map)) {
            throw new IOException("LM Studio returned an incomplete answer");
        }
        final Object content = ((Map<?, ?>) choice.get("message")).get("content");
        if (!(content instanceof String)) {
            throw new IOException("LM Studio returned a non-text answer");
        }
        final String answer = ((String) content).trim();
        if (!answer.matches("[a-zA-Z0-9]{1,128}")) {
            throw new IOException("LM Studio did not return a single alphanumeric answer");
        }
        return answer;
    }
}
