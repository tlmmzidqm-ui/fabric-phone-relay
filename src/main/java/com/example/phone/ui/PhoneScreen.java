package com.example.phone.ui;

import com.example.phone.bridge.CompanionBridgeLauncher;
import java.nio.file.Path;

public class PhoneScreen {
    public void onYouTubeClicked(Path companionBridgePy, String targetUrl) {
        CompanionBridgeLauncher.launch(companionBridgePy, "youtube", targetUrl);
    }

    public void onYouTubeShortsClicked(Path companionBridgePy, String targetUrl) {
        CompanionBridgeLauncher.launch(companionBridgePy, "shorts", targetUrl);
    }
}
