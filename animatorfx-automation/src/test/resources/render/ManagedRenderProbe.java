import com.dlsc.animatorfx.automation.FrameRenderer;
import com.dlsc.animatorfx.automation.AutomationException;
import com.dlsc.animatorfx.model.Animation;
import com.dlsc.animatorfx.model.io.AnimationFile;

import java.util.Map;
import javafx.application.Platform;

public class ManagedRenderProbe {
    public static void main(String[] args) throws Exception {
        var file = new AnimationFile(Animation.create("managed", 32, 32, 1), Map.of());
        var first = FrameRenderer.openSession();
        try (var second = FrameRenderer.openSession()) {
            try (first) {
                if (!first.callOnFxThread(Platform::isFxApplicationThread)) throw new AssertionError("Wrong FX thread");
                try {
                    first.callOnFxThread(() -> {
                        throw new AutomationException(AutomationException.Category.INVALID_INPUT, "Native import failed");
                    });
                    throw new AssertionError("Expected categorized failure");
                } catch (AutomationException e) {
                    if (e.category() != AutomationException.Category.INVALID_INPUT) throw e;
                }
                if (first.render(file, 0, 32, 65536).length == 0) throw new AssertionError("Missing PNG");
            }
            if (second.render(file, 0, 32, 65536).length == 0) throw new AssertionError("Premature toolkit shutdown");
        }
    }
}
