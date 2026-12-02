package com.dlsc.animatorfx.importer;

import java.io.IOException;

/** A bounded Lottie export was rejected before or during conversion. */
public final class LottieExportLimitException extends IOException {
    public LottieExportLimitException(String message) {
        super(message);
    }
}
