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
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.appwork.storage.JSonStorage;
import org.appwork.storage.JSonMapperException;
import org.appwork.storage.TypeRef;
import org.appwork.utils.Time;
import org.appwork.utils.images.IconIO;
import org.jdownloader.captcha.v2.Challenge;
import org.jdownloader.captcha.v2.ChallengeSolver;
import org.jdownloader.captcha.v2.AbstractResponse;
import org.jdownloader.captcha.v2.ValidationResult;
import org.jdownloader.captcha.v2.challenge.stringcaptcha.BasicCaptchaChallenge;
import org.jdownloader.captcha.v2.challenge.stringcaptcha.CaptchaResponse;
import org.jdownloader.captcha.v2.solver.jac.SolverException;
import org.jdownloader.captcha.v2.solverjob.SolverJob;

import jd.plugins.CaptchaType.CAPTCHA_TYPE;
import jd.plugins.Plugin;
import jd.plugins.PluginForDecrypt;

public class LMStudioSolver extends ChallengeSolver<String> {
    private static final LMStudioSolver INSTANCE = new LMStudioSolver();
    private static final long RETRY_STATE_LIFETIME = TimeUnit.MINUTES.toMillis(30);
    private static final Pattern UNLIMITED_OCR_BLOCK = Pattern.compile("(?is)^(?:title|text)\\s*\\[\\s*\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+\\s*\\]\\s*([a-zA-Z0-9]{1,128})\\s*$");
    private final Map<Object, Map<String, RetryStage>> retryStages = new WeakHashMap<Object, Map<String, RetryStage>>();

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
    public Set<SolverFeature> getSolverFeatures() {
        return EnumSet.of(SolverFeature.REPORT_VALID_CAPTCHAS, SolverFeature.REPORT_INVALID_CAPTCHAS);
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
        final LMStudioSolverConfig config = getConfig();
        final String[] models = { config.getFirstOcrModel(), config.getModel(), config.getVisionModel() };
        final Object scope = getRetryScope(challenge);
        final String key = getRetryKey(challenge);
        final int firstStage = getRetryStage(scope, key);
        if (firstStage >= models.length) {
            clearRetryStage(scope, key);
            job.getLogger().info("LM Studio models were rejected; falling back to manual solving.");
            return;
        }
        for (int stage = firstStage; stage < models.length; stage++) {
            checkInterruption();
            final String model = models[stage];
            try {
                job.getLogger().info("Trying LM Studio model " + model);
                final String answer = requestAnswer(challenge, model);
                checkInterruption();
                if (job.addAnswer(new ModelResponse(challenge, this, answer, scope, key, stage))) {
                    return;
                }
                job.getLogger().warning("LM Studio model answer was rejected by the challenge: " + model);
            } catch (IOException e) {
                job.getLogger().warning("LM Studio model failed: " + model);
                job.getLogger().log(e);
                job.getChallenge().sendStatsError(this, e);
            }
        }
        clearRetryStage(scope, key);
        job.getLogger().warning("All LM Studio models failed; falling back to manual solving.");
    }

    private String requestAnswer(final BasicCaptchaChallenge challenge, final String model) throws IOException {
        final LMStudioSolverConfig config = getConfig();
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
            return parseAnswer(response.toString("UTF-8"), "unlimited-ocr".equals(model.trim()));
        } finally {
            connection.disconnect();
        }
    }

    private static Object getRetryScope(final BasicCaptchaChallenge challenge) {
        final Object link = challenge.getDownloadLink();
        if (link != null) {
            return link;
        }
        final Plugin plugin = challenge.getPlugin();
        if (plugin instanceof PluginForDecrypt && plugin.getCurrentLink() != null) {
            return plugin.getCurrentLink();
        }
        return plugin;
    }

    private static String getRetryKey(final BasicCaptchaChallenge challenge) {
        return String.valueOf(challenge.getCaptchaRequestType()) + ":" + String.valueOf(challenge.getHost()) + ":" + String.valueOf(challenge.getTypeID());
    }

    private synchronized int getRetryStage(final Object scope, final String key) {
        final Map<String, RetryStage> stages = retryStages.get(scope);
        final RetryStage stage = stages == null ? null : stages.get(key);
        if (stage == null) {
            return 0;
        }
        if (Time.systemIndependentCurrentJVMTimeMillis() - stage.created > RETRY_STATE_LIFETIME) {
            clearRetryStage(scope, key);
            return 0;
        }
        return stage.index;
    }

    private synchronized void clearRetryStage(final Object scope, final String key) {
        final Map<String, RetryStage> stages = retryStages.get(scope);
        if (stages != null) {
            stages.remove(key);
            if (stages.isEmpty()) {
                retryStages.remove(scope);
            }
        }
    }

    private synchronized void setRetryStage(final Object scope, final String key, final int stage) {
        if (scope == null) {
            return;
        }
        Map<String, RetryStage> stages = retryStages.get(scope);
        if (stages == null) {
            stages = new HashMap<String, RetryStage>();
            retryStages.put(scope, stages);
        }
        stages.put(key, new RetryStage(stage));
    }

    private static class RetryStage {
        private final int index;
        private final long created = Time.systemIndependentCurrentJVMTimeMillis();

        private RetryStage(final int index) {
            this.index = index;
        }
    }

    @Override
    protected boolean onInvalid(final AbstractResponse<?> response) {
        if (response instanceof ModelResponse) {
            final ModelResponse modelResponse = (ModelResponse) response;
            setRetryStage(modelResponse.scope, modelResponse.key, modelResponse.stage + 1);
            return true;
        }
        return false;
    }

    @Override
    protected boolean onValid(final AbstractResponse<?> response) {
        if (response instanceof ModelResponse) {
            final ModelResponse modelResponse = (ModelResponse) response;
            clearRetryStage(modelResponse.scope, modelResponse.key);
            return true;
        }
        return false;
    }

    public boolean shouldRetryRejectedChallenge(final Challenge<?> challenge) {
        if (!(challenge instanceof BasicCaptchaChallenge) || getRetryScope((BasicCaptchaChallenge) challenge) == null || challenge.getResult() == null) {
            return false;
        }
        for (final AbstractResponse<?> response : challenge.getResult()) {
            if (response instanceof ModelResponse && response.getValidation() == ValidationResult.INVALID) {
                return true;
            }
        }
        return false;
    }

    private static class ModelResponse extends CaptchaResponse {
        private final Object scope;
        private final String key;
        private final int stage;

        private ModelResponse(final BasicCaptchaChallenge challenge, final LMStudioSolver solver, final String answer, final Object scope, final String key, final int stage) {
            super(challenge, solver, answer);
            this.scope = scope;
            this.key = key;
            this.stage = stage;
        }
    }

    static String parseAnswer(final String json) throws IOException {
        return parseAnswer(json, false);
    }

    static String parseAnswer(final String json, final boolean unlimitedOcr) throws IOException {
        final Map<String, Object> response;
        try {
            response = JSonStorage.restoreFromString(json, TypeRef.MAP);
        } catch (JSonMapperException e) {
            throw new IOException("LM Studio returned invalid JSON", e);
        }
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
        String answer = ((String) content).trim();
        if (unlimitedOcr) {
            final Matcher block = UNLIMITED_OCR_BLOCK.matcher(answer);
            if (block.matches()) {
                answer = block.group(1);
            }
        }
        if (!answer.matches("[a-zA-Z0-9]{1,128}")) {
            throw new IOException("LM Studio did not return a single alphanumeric answer");
        }
        return answer;
    }
}
