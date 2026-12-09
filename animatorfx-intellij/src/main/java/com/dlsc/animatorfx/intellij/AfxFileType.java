package com.dlsc.animatorfx.intellij;

import com.intellij.openapi.fileTypes.FileType;
import com.intellij.openapi.util.IconLoader;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;

public final class AfxFileType implements FileType {
    public static final AfxFileType INSTANCE = new AfxFileType();
    private static final Icon ICON = IconLoader.getIcon("/icons/afx.svg", AfxFileType.class);

    private AfxFileType() {
    }

    @Override
    public @NotNull String getName() {
        return "AnimatorFX";
    }

    @Override
    public @NotNull String getDescription() {
        return "AnimatorFX animation";
    }

    @Override
    public @NotNull String getDefaultExtension() {
        return "afx";
    }

    @Override
    public Icon getIcon() {
        return ICON;
    }

    @Override
    public boolean isBinary() {
        return true;
    }
}
