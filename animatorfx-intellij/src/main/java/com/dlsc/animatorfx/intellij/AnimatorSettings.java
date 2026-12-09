package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

@Service(Service.Level.APP)
@State(name = "AnimatorFXSettings", storages = @Storage("animatorfx.xml"))
public final class AnimatorSettings implements PersistentStateComponent<AnimatorSettings.Data> {
    public static final class Data {
        public boolean useInstalledEditor;
        public String installedExecutable = "";
    }

    private Data state = new Data();

    static AnimatorSettings getInstance() {
        return ApplicationManager.getApplication().getService(AnimatorSettings.class);
    }

    @Override
    public @NotNull Data getState() {
        return state;
    }

    @Override
    public void loadState(@NotNull Data state) {
        this.state = state;
    }
}
