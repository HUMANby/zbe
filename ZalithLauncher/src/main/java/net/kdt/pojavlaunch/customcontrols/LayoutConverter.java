package net.kdt.pojavlaunch.customcontrols;

import android.content.Context;

import com.google.gson.JsonSyntaxException;
import com.movtery.zalithlauncher.R;

import net.kdt.pojavlaunch.LwjglGlfwKeycode;
import net.kdt.pojavlaunch.Tools;

import org.apache.commons.io.IOUtils;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.lwjgl.glfw.CallbackBridge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

public class LayoutConverter {

    /** أول إصدار يُقرأ مباشرة عبر Gson بدون تحويل (الصيغة الحديثة) */
    public static final int FIRST_MODERN_VERSION = 8;

    /** أحدث إصدار يدعمه المحوّل. عند إضافة إصدار جديد: ارفع هذا الرقم وأضف case في upgradeStep */
    public static final int LATEST_VERSION = 12;

    public static CustomControls loadAndConvertIfNecessary(Context ctx, String jsonPath) throws IOException, JsonSyntaxException {

        String jsonLayoutData = cleanJson(Tools.read(jsonPath));
        try {
            JSONObject layoutJobj = new JSONObject(jsonLayoutData);
            CustomControls layout = loadAndConvertIfNecessary(ctx, layoutJobj, jsonLayoutData, jsonPath, true);
            return layout == null ? null : layout.normalize();
        } catch (Exception e) {
            Tools.showError(ctx, ctx.getString(R.string.controls_load_failed), e);
            return null;
        }
    }

    /** Removes a UTF-8 BOM and surrounding whitespace, both of which make org.json reject a valid file. */
    public static String cleanJson(String raw) {
        if (raw == null) return "";
        String result = raw;
        if (!result.isEmpty() && result.charAt(0) == '\uFEFF') result = result.substring(1);
        return result.trim();
    }

    private static boolean looksLikeModernLayout(JSONObject obj) {
        if (obj.has("mJoystickDataList") || obj.has("mDrawerDataList") || obj.has("mControlInfoDataList")) return true;
        JSONArray buttons = obj.optJSONArray("mControlDataList");
        if (buttons == null || buttons.length() == 0) return false;
        JSONObject first = buttons.optJSONObject(0);
        return first != null && first.has("dynamicX");
    }

    public static CustomControls loadFromAssets(Context context, String jsonName) {
        try (InputStream is = context.getAssets().open(jsonName)) {
            String string = IOUtils.toString(is, StandardCharsets.UTF_8);

            string = cleanJson(string);
            JSONObject layoutJobj = new JSONObject(string);
            CustomControls layout = loadAndConvertIfNecessary(context, layoutJobj, string, null, true);
            return layout == null ? null : layout.normalize();
        } catch (Exception e) {
            Tools.showError(context, context.getString(R.string.controls_load_failed), e);
            return null;
        }
    }

    public static CustomControls loadFromJsonObject(Context ctx, JSONObject layoutJobj, String jsonString, String jsonPath, boolean showError) {
        try {
            CustomControls layout = loadAndConvertIfNecessary(ctx, layoutJobj, jsonString, jsonPath, showError);
            return layout == null ? null : layout.normalize();
        } catch (Exception e) {
            if (showError) Tools.showError(ctx, ctx.getString(R.string.controls_load_failed), e);
            return null;
        }
    }

    private static CustomControls loadAndConvertIfNecessary(Context ctx, JSONObject layoutJobj, String jsonLayoutData, String jsonPath, boolean showError) throws Exception {
        if (!layoutJobj.has("version") && looksLikeModernLayout(layoutJobj)) {
            // A modern layout whose "version" key was lost (hand-edited / truncated by a share app).
            // Treating it as v1 would wipe every button, so treat it as the current version instead.
            layoutJobj.put("version", LATEST_VERSION);
        }
        if (!layoutJobj.has("version")) { //v1 layout
            CustomControls layout = LayoutConverter.convertV1Layout(layoutJobj);
            if (jsonPath != null) layout.save(jsonPath);
            return layout;
        } else {
            int version = layoutJobj.optInt("version", LATEST_VERSION);
            if (version == 2) {
                CustomControls layout = LayoutConverter.convertV2Layout(layoutJobj);
                if (jsonPath != null) layout.save(jsonPath);
                return layout;
            }
            if (version == 3 || version == 4 || version == 5) {
                return LayoutConverter.convertV3_4Layout(layoutJobj);
            }
            if (version == 6 || version == 7) {
                // v6/7 -> v8 ثم الترقية حتى آخر إصدار
                return upgradeToLatest(convertV6_7Layout(layoutJobj));
            }
            if (version >= FIRST_MODERN_VERSION && version <= LATEST_VERSION) {
                // v8, v9, v10, v11, v12 ... كلها تُقرأ عبر Gson ثم تُرقّى للإصدار الأحدث
                CustomControls layout = Tools.GLOBAL_GSON.fromJson(jsonLayoutData, CustomControls.class);
                return upgradeToLatest(layout);
            }
            if (showError) {
                IOException ioException = new IOException("Unsupported layout version: " + version
                        + " (max supported: " + LATEST_VERSION + ")");
                Tools.showError(ctx, ctx.getString(R.string.controls_unsupported_layout_version), ioException);
            }
            return null;
        }
    }

    /**
     * Upgrades a modern layout (v8+) step by step until it reaches {@link #LATEST_VERSION}.
     */
    private static CustomControls upgradeToLatest(CustomControls layout) {
        if (layout == null) return null;
        if (layout.version < FIRST_MODERN_VERSION) layout.version = FIRST_MODERN_VERSION;
        while (layout.version < LATEST_VERSION) {
            upgradeStep(layout, layout.version);
            layout.version++;
        }
        return layout;
    }

    /**
     * Applies the migration from {@code fromVersion} to {@code fromVersion + 1}.
     * The version number itself is bumped by the caller.
     * Add any real data migration for a new version inside its case.
     */
    private static void upgradeStep(CustomControls layout, int fromVersion) {
        switch (fromVersion) {
            case 8:  // v8 -> v9
                convertV8_9Layout(layout);
                break;
            case 9:  // v9 -> v10
                convertV9_10Layout(layout);
                break;
            case 10: // v10 -> v11
                convertV10_11Layout(layout);
                break;
            case 11: // v11 -> v12
                convertV11_12Layout(layout);
                break;
            default:
                break;
        }
    }

    // الصيغة لم تتغير هيكلياً، لذلك لا يوجد تحويل بيانات فعلي. ضع منطق التحويل هنا إذا تغيّرت الحقول.
    private static void convertV8_9Layout(CustomControls layout) { /* no data changes */ }

    private static void convertV9_10Layout(CustomControls layout) { /* no data changes */ }

    private static void convertV10_11Layout(CustomControls layout) { /* no data changes */ }

    private static void convertV11_12Layout(CustomControls layout) { /* no data changes */ }

    /**
     * Normalize the layout to v8 from v6/7. An issue from the joystick height and position has to be fixed.
     * @param oldLayoutJson The old layout
     * @return The new layout with the fixed joystick height
     */
    public static CustomControls convertV6_7Layout(JSONObject oldLayoutJson) {
        CustomControls layout = Tools.GLOBAL_GSON.fromJson(oldLayoutJson.toString(), CustomControls.class);
        for (ControlJoystickData data : layout.mJoystickDataList) {
            if (data.getHeight() > data.getWidth()) {
                // Make the size square, adjust the dynamic position related to height
                float ratio = data.getHeight() / data.getWidth();
                data.dynamicX = data.dynamicX.replace("${height}", "(" + ratio + " * ${height})");
                data.dynamicY = data.dynamicY.replace("${height}", "(" + ratio + " * ${height})") +  " + (" + (ratio-1) + " * ${height})";
                data.setHeight(data.getWidth());
            }
        }
        layout.version = 8;
        return layout;
    }

    /**
     * Normalize the layout to v6 from v3/4: The stroke width is no longer dependant on the button size
     */
    private static CustomControls convertV3_4Layout(JSONObject oldLayoutJson) {
        CustomControls layout = Tools.GLOBAL_GSON.fromJson(oldLayoutJson.toString(), CustomControls.class);
        convertStrokeWidth(layout);
        layout.version = 6;
        return layout;
    }


    private static CustomControls convertV2Layout(JSONObject oldLayoutJson) throws JSONException {
        CustomControls layout = Tools.GLOBAL_GSON.fromJson(oldLayoutJson.toString(), CustomControls.class);
        JSONArray layoutMainArray = oldLayoutJson.getJSONArray("mControlDataList");
        layout.mControlDataList = new ArrayList<>(layoutMainArray.length());
        for (int i = 0; i < layoutMainArray.length(); i++) {
            JSONObject button = layoutMainArray.getJSONObject(i);
            ControlData n_button = Tools.GLOBAL_GSON.fromJson(button.toString(), ControlData.class);
            if (!Tools.isValidString(n_button.dynamicX) && button.has("x")) {
                double buttonC = button.getDouble("x");
                double ratio = buttonC / CallbackBridge.physicalWidth;
                n_button.dynamicX = ratio + " * ${screen_width}";
            }
            if (!Tools.isValidString(n_button.dynamicY) && button.has("y")) {
                double buttonC = button.getDouble("y");
                double ratio = buttonC / CallbackBridge.physicalHeight;
                n_button.dynamicY = ratio + " * ${screen_height}";
            }
            layout.mControlDataList.add(n_button);
        }
        JSONArray layoutDrawerArray = oldLayoutJson.getJSONArray("mDrawerDataList");
        layout.mDrawerDataList = new ArrayList<>();
        for (int i = 0; i < layoutDrawerArray.length(); i++) {
            JSONObject button = layoutDrawerArray.getJSONObject(i);
            JSONObject buttonProperties = button.getJSONObject("properties");
            ControlDrawerData n_button = Tools.GLOBAL_GSON.fromJson(button.toString(), ControlDrawerData.class);
            if (!Tools.isValidString(n_button.properties.dynamicX) && buttonProperties.has("x")) {
                double buttonC = buttonProperties.getDouble("x");
                double ratio = buttonC / CallbackBridge.physicalWidth;
                n_button.properties.dynamicX = ratio + " * ${screen_width}";
            }
            if (!Tools.isValidString(n_button.properties.dynamicY) && buttonProperties.has("y")) {
                double buttonC = buttonProperties.getDouble("y");
                double ratio = buttonC / CallbackBridge.physicalHeight;
                n_button.properties.dynamicY = ratio + " * ${screen_height}";
            }
            layout.mDrawerDataList.add(n_button);
        }
        convertStrokeWidth(layout);

        layout.version = 3;
        return layout;
    }

    private static CustomControls convertV1Layout(JSONObject oldLayoutJson) throws JSONException {
        CustomControls empty = new CustomControls();
        JSONArray layoutMainArray = oldLayoutJson.getJSONArray("mControlDataList");
        for (int i = 0; i < layoutMainArray.length(); i++) {
            JSONObject button = layoutMainArray.getJSONObject(i);
            ControlData n_button = new ControlData();
            int[] keycodes = new int[]{LwjglGlfwKeycode.GLFW_KEY_UNKNOWN,
                    LwjglGlfwKeycode.GLFW_KEY_UNKNOWN,
                    LwjglGlfwKeycode.GLFW_KEY_UNKNOWN,
                    LwjglGlfwKeycode.GLFW_KEY_UNKNOWN};
            n_button.dynamicX = button.getString("dynamicX");
            n_button.dynamicY = button.getString("dynamicY");
            if (!Tools.isValidString(n_button.dynamicX) && button.has("x")) {
                double buttonC = button.getDouble("x");
                double ratio = buttonC / CallbackBridge.physicalWidth;
                n_button.dynamicX = ratio + " * ${screen_width}";
            }
            if (!Tools.isValidString(n_button.dynamicY) && button.has("y")) {
                double buttonC = button.getDouble("y");
                double ratio = buttonC / CallbackBridge.physicalHeight;
                n_button.dynamicY = ratio + " * ${screen_height}";
            }
            n_button.name = button.getString("name");
            n_button.opacity = ((float) ((button.getInt("transparency") - 100) * -1)) / 100f;
            n_button.passThruEnabled = button.getBoolean("passThruEnabled");
            n_button.isToggle = button.getBoolean("isToggle");
            n_button.setHeight(button.getInt("height"));
            n_button.setWidth(button.getInt("width"));
            n_button.bgColor = 0x4d000000;
            n_button.strokeWidth = 0;
            if (button.getBoolean("isRound")) {
                n_button.cornerRadius = 35f;
            }
            int next_idx = 0;
            if (button.getBoolean("holdShift")) {
                keycodes[next_idx] = LwjglGlfwKeycode.GLFW_KEY_LEFT_SHIFT;
                next_idx++;
            }
            if (button.getBoolean("holdCtrl")) {
                keycodes[next_idx] = LwjglGlfwKeycode.GLFW_KEY_LEFT_CONTROL;
                next_idx++;
            }
            if (button.getBoolean("holdAlt")) {
                keycodes[next_idx] = LwjglGlfwKeycode.GLFW_KEY_LEFT_ALT;
                next_idx++;
            }
            keycodes[next_idx] = button.getInt("keycode");
            n_button.keycodes = keycodes;
            empty.mControlDataList.add(n_button);
        }
        empty.scaledAt = (float) oldLayoutJson.getDouble("scaledAt");
        empty.version = 3;
        return empty;
    }


    /**
     * Convert the layout stroke width to the V5 form
     */
    private static void convertStrokeWidth(CustomControls layout) {
        for (ControlData data : layout.mControlDataList) {
            data.strokeWidth = Tools.pxToDp(computeStrokeWidth(data.strokeWidth, data.getWidth(), data.getHeight()));
        }

        for (ControlDrawerData data : layout.mDrawerDataList) {
            data.properties.strokeWidth = Tools.pxToDp(computeStrokeWidth(data.properties.strokeWidth, data.properties.getWidth(), data.properties.getHeight()));
            for (ControlData subButtonData : data.buttonProperties) {
                subButtonData.strokeWidth = Tools.pxToDp(computeStrokeWidth(subButtonData.strokeWidth, data.properties.getWidth(), data.properties.getWidth()));
            }
        }
    }

    /**
     * Convert a size percentage into a px size, used by older layout versions
     */
    static int computeStrokeWidth(float widthInPercent, float width, float height) {
        float maxSize = Math.max(width, height);
        return (int) ((maxSize / 2) * (widthInPercent / 100));
    }
}
