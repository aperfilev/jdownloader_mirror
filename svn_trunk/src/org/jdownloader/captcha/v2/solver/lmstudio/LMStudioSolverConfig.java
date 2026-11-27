package org.jdownloader.captcha.v2.solver.lmstudio;

import org.appwork.storage.config.annotations.AboutConfig;
import org.appwork.storage.config.annotations.DefaultBooleanValue;
import org.appwork.storage.config.annotations.DefaultIntValue;
import org.appwork.storage.config.annotations.DefaultStringValue;
import org.appwork.storage.config.annotations.DescriptionForConfigEntry;
import org.appwork.storage.config.annotations.SpinnerValidator;
import org.jdownloader.captcha.v2.CaptchaSolverConfigV3;
import org.jdownloader.captcha.v2.ChallengeSolver.SolverType;
import org.jdownloader.plugins.config.Order;

public interface LMStudioSolverConfig extends CaptchaSolverConfigV3 {
    @Override
    @AboutConfig(inGUIVisible = false)
    @DescriptionForConfigEntry("Enable the local LM Studio image captcha solver")
    @DefaultBooleanValue(false)
    @Order(100)
    boolean isEnabled();

    @AboutConfig
    @DescriptionForConfigEntry("LM Studio local server port on 127.0.0.1")
    @DefaultIntValue(1234)
    @SpinnerValidator(min = 1, max = 65535, step = 1)
    @Order(300)
    int getPort();

    void setPort(int port);

    @AboutConfig
    @DescriptionForConfigEntry("ID of a vision-capable model available in LM Studio")
    @DefaultStringValue("allenai/olmocr-2-7b")
    @Order(301)
    String getModel();

    void setModel(String model);

    @AboutConfig
    @DescriptionForConfigEntry("Maximum time in seconds to wait for the local LM Studio server")
    @DefaultIntValue(180)
    @SpinnerValidator(min = 1, max = 600, step = 1)
    @Order(302)
    int getRequestTimeoutSeconds();

    void setRequestTimeoutSeconds(int seconds);

    @Override
    @AboutConfig
    @DescriptionForConfigEntry("How long to wait before starting the next solver in parallel")
    @SpinnerValidator(min = 0, max = SolverType.DEFAULT_START_NEXT_AFTER_SECONDS_MAX, step = 1)
    @DefaultIntValue(120)
    @Order(900)
    int getStartNextSolverAfterSeconds();
}
