package org.jdownloader.captcha.v2.solver.lmstudio;

import java.util.EnumSet;
import java.util.Set;

import javax.swing.Icon;

import org.appwork.storage.config.JsonConfig;
import org.jdownloader.captcha.v2.ChallengeSolver.SolverType;
import org.jdownloader.captcha.v2.solver.service.AbstractSolverService;
import org.jdownloader.gui.IconKey;
import org.jdownloader.images.NewTheme;
import org.jdownloader.settings.advanced.AdvancedConfigManager;

import jd.plugins.CaptchaType.CAPTCHA_TYPE;

public class LMStudioSolverService extends AbstractSolverService {
    private final LMStudioSolverConfig config;

    public LMStudioSolverService() {
        config = JsonConfig.create(LMStudioSolverConfig.class);
        AdvancedConfigManager.getInstance().register(config);
    }

    @Override
    public String getID() {
        return "lmstudio";
    }

    @Override
    public String getName() {
        return "LM Studio";
    }

    @Override
    public String getDescription() {
        return "Solves text image captchas using a vision model on the local LM Studio server.";
    }

    @Override
    public Icon getIcon(int size) {
        return NewTheme.I().getIcon(IconKey.ICON_OCR, size);
    }

    @Override
    public SolverType getType() {
        return SolverType.JD_LOCAL;
    }

    @Override
    public Set<CAPTCHA_TYPE> getSupportedCaptchaTypes() {
        return EnumSet.of(CAPTCHA_TYPE.IMAGE);
    }

    @Override
    public LMStudioSolverConfig getConfigV3() {
        return config;
    }
}
