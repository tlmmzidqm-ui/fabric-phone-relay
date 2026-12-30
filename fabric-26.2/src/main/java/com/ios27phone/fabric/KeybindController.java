package com.ios27phone.fabric;

import com.ios27phone.core.DynamicIslandState;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class KeybindController {
    private static boolean prevOpenPhoneDown = false;
    private static boolean prevSmallPopupDown = false;
    private static boolean prevExtendedPopupDown = false;
    private static boolean prevCycleIslandDown = false;

    public static void poll(Minecraft client) {
        if (client == null) return;
        long window = resolveWindowHandle(client);
        if (window == 0L) return;

        boolean openPhoneDown = isKeyPressed(window, 80);   // GLFW_KEY_P
        boolean smallDown = isKeyPressed(window, 295);      // GLFW_KEY_F6
        boolean extendedDown = isKeyPressed(window, 296);   // GLFW_KEY_F7
        boolean cycleDown = isKeyPressed(window, 297);      // GLFW_KEY_F8

        if (openPhoneDown && !prevOpenPhoneDown && !hasOpenScreen(client)) {
            PhoneScreen.open(client);
        }
        if (smallDown && !prevSmallPopupDown) {
            Ios27PhoneMod.ISLAND.showSmallPopup("Small Popup", "Quick alert (no alt needed)", 5000L);
        }
        if (extendedDown && !prevExtendedPopupDown) {
            Ios27PhoneMod.ISLAND.showExtendedPopup("Extended Call Card", "Live Activity • 00:12", 8000L);
        }
        if (cycleDown && !prevCycleIslandDown) {
            Ios27PhoneMod.ISLAND.cyclePreview();
        }

        prevOpenPhoneDown = openPhoneDown;
        prevSmallPopupDown = smallDown;
        prevExtendedPopupDown = extendedDown;
        prevCycleIslandDown = cycleDown;

        Ios27PhoneMod.ISLAND.tick();
        if (Ios27PhoneMod.ISLAND.mode == DynamicIslandState.Mode.NOTCH) {
            Ios27PhoneMod.ISLAND.subtitle = Ios27PhoneMod.IDENTITY != null ? Ios27PhoneMod.IDENTITY.phoneNumber10 : "";
        }
    }

    private static boolean hasOpenScreen(Minecraft client) {
        try {
            Field f = client.getClass().getField("screen");
            return f.get(client) != null;
        } catch (ReflectiveOperationException ignored) {}
        try {
            Field f = client.getClass().getDeclaredField("screen");
            f.setAccessible(true);
            return f.get(client) != null;
        } catch (ReflectiveOperationException ignored) {}
        return false;
    }

    private static boolean isKeyPressed(long window, int keyCode) {
        try {
            Class<?> glfwClass = Class.forName("org.lwjgl.glfw.GLFW");
            Method m = glfwClass.getMethod("glfwGetKey", long.class, int.class);
            Object res = m.invoke(null, window, keyCode);
            return res instanceof Integer i && i == 1;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static long resolveWindowHandle(Minecraft client) {
        try {
            Object win = client.getClass().getMethod("getWindow").invoke(client);
            if (win != null) {
                Object handle = win.getClass().getMethod("getWindow").invoke(win);
                if (handle instanceof Long l) return l;
            }
        } catch (ReflectiveOperationException ignored) {}
        return 0L;
    }
}
